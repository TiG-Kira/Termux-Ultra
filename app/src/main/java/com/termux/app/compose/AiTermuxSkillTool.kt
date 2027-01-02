package com.termux.app.compose

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * 一条已解析的 skill 工具调用。
 *
 * 解析失败（未知工具 / 非法 JSON / 未知技能名）时 [error] 非空，调用方应把错误
 * 作为该 tool_call 对应的工具结果回传给模型，而不是静默丢弃。
 */
data class SkillToolCall(
    val toolCallId: String,
    val skillType: String = "",
    val params: JsonObject = JsonObject(),
    val error: String? = null
) {
    val isValid: Boolean get() = error == null && skillType.isNotEmpty()

    /** 去重键：参数对象按键排序后归一化，避免 JSON 字段顺序不同导致重复判断失效。 */
    val dedupeKey: String
        get() {
            if (!isValid) return "invalid:${toolCallId}:${error.orEmpty()}"
            return buildString {
                append(skillType)
                params.entrySet().sortedBy { it.key }.forEach { (key, value) ->
                    append('|').append(key).append('=')
                    append(if (value.isJsonPrimitive) value.asString else value.toString())
                }
            }
        }
}

/**
 * Termux Agent 的原生 function calling 技能入口。
 *
 * 调用方式与 DeepSeek Harness 的 skill 工具一致：模型在 API 返回的 `tool_calls`
 * 里调用名为 [NAME] 的函数，用 `name` 指定技能名、`arguments` 传入该技能的参数对象。
 * 正文文本、XML 标签、Markdown 代码块里的旧式调用全部废弃，系统不再解析。
 */
object AiTermuxSkillTool {
    const val NAME = "skill"

    /**
     * 已合并到其它技能的旧别名：仍接受调用并自动归一化，避免旧对话/旧自定义提示失效，
     * 但不再作为独立技能下发给模型。
     */
    private val legacyAliases: Map<String, String> = mapOf(
        "FILE_GENERATE" to "FILE_WRITE",
        "GET_CURRENT_SESSION" to "GET_SESSION_INFO",
        "CAPTURE_OUTPUT" to "RUN_COMMAND"
    )

    /** 模型可调用的技能名。CONFIRM_* 是系统内部确认卡片，旧别名已合并，均不主动下发。 */
    val callableNames: List<String> = SkillType.entries.map { it.name }
        .filterNot {
            it == "CONFIRM_DANGEROUS" ||
                it == "CONFIRM_DUPLICATE" ||
                legacyAliases.containsKey(it)
        }

    const val DESCRIPTION =
        "调用一个 Termux Agent 技能，执行结果会在下一条 tool 消息中以 [技能结果] 返回。" +
            "name 必须取自系统提示「技能清单」中的技能名；arguments 是该技能的参数对象，没有参数传 {}。"

    val definition: OpenAiToolDefinition by lazy {
        val schema = """
            {
              "type": "object",
              "properties": {
                "name": {
                  "type": "string",
                  "description": "技能名，必须与系统提示「技能清单」中的名称一致（如 RUN_COMMAND、FILE_READ）",
                  "enum": ${Gson().toJson(callableNames)}
                },
                "arguments": {
                  "type": "object",
                  "description": "该技能的参数对象（字段见系统提示「技能清单」里对应技能的说明）；没有参数传 {}"
                }
              },
              "required": ["name", "arguments"]
            }
        """.trimIndent()
        OpenAiToolDefinition(
            function = OpenAiFunctionDefinition(
                name = NAME,
                description = DESCRIPTION,
                parameters = JsonParser.parseString(schema).asJsonObject
            )
        )
    }

    /** 每轮请求随 tools 下发的唯一函数定义。 */
    fun definitions(): List<OpenAiToolDefinition> = listOf(definition)

    /** 解析一条原生 tool_call；失败时把原因放进 [SkillToolCall.error]。 */
    fun parse(toolCall: OpenAiToolCall): SkillToolCall {
        val id = toolCall.id.orEmpty()
        val fn = toolCall.function
        if (fn?.name != NAME) {
            return SkillToolCall(
                toolCallId = id,
                error = "未知工具「${fn?.name.orEmpty()}」：Termux Agent 只提供 $NAME 工具"
            )
        }
        val argsObj = runCatching {
            JsonParser.parseString(fn.arguments.orEmpty()).asJsonObject
        }.getOrNull() ?: return SkillToolCall(
            toolCallId = id,
            error = "skill 工具的 arguments 不是合法的 JSON 对象"
        )
        val nameValue = argsObj.get("name")
        val rawSkillType = if (nameValue != null && nameValue.isJsonPrimitive) {
            nameValue.asString.trim().uppercase()
        } else ""
        if (rawSkillType.isEmpty()) {
            return SkillToolCall(toolCallId = id, error = "skill 调用缺少 name 参数")
        }
        val skillType = legacyAliases[rawSkillType] ?: rawSkillType
        if (skillType !in callableNames) {
            return SkillToolCall(toolCallId = id, error = "未知技能「$rawSkillType」（必须取自系统提示的技能清单）")
        }
        return SkillToolCall(
            toolCallId = id,
            skillType = skillType,
            params = parseParams(argsObj)
        )
    }

    private fun parseParams(argsObj: JsonObject): JsonObject {
        val nested = argsObj.get("arguments")
        if (nested != null && !nested.isJsonNull) {
            if (nested.isJsonObject) return nested.asJsonObject
            if (nested.isJsonPrimitive && nested.asJsonPrimitive.isString) {
                val text = nested.asString.trim()
                if (text.startsWith("{")) {
                    runCatching { return JsonParser.parseString(text).asJsonObject }
                }
            }
            return JsonObject()
        }
        val alias = argsObj.get("params")
        if (alias != null && alias.isJsonObject) return alias.asJsonObject
        // 容错：模型把技能参数直接平铺在 name 的同级。
        val flat = argsObj.deepCopy()
        flat.remove("name")
        return flat
    }
}

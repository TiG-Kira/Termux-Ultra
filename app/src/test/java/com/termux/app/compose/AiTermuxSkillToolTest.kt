package com.termux.app.compose

import com.google.gson.Gson
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 原生 function calling 技能入口（AiTermuxSkillTool）的纯 JVM 单元测试。
 * 覆盖：tool 定义形状、tool_call 解析（含容错）、去重键、请求/响应 JSON 序列化。
 */
class AiTermuxSkillToolTest {

    private fun call(name: String?, arguments: String?): OpenAiToolCall = OpenAiToolCall(
        id = "call_1",
        type = "function",
        function = OpenAiToolFunction(name = name, arguments = arguments)
    )

    @Test
    fun definition_isSkillFunctionWithNameAndArguments() {
        val def = AiTermuxSkillTool.definition
        assertEquals("function", def.type)
        assertEquals("skill", def.function.name)
        val schema = def.function.parameters!!
        val props = schema.getAsJsonObject("properties")
        assertEquals("string", props.getAsJsonObject("name").get("type").asString)
        assertEquals("object", props.getAsJsonObject("arguments").get("type").asString)
        val required = schema.getAsJsonArray("required").map { it.asString }
        assertTrue(required.containsAll(listOf("name", "arguments")))
        val enumNames = props.getAsJsonObject("name").getAsJsonArray("enum").map { it.asString }
        assertEquals(AiTermuxSkillTool.callableNames, enumNames)
        assertFalse(enumNames.contains("CONFIRM_DANGEROUS"))
        assertFalse(enumNames.contains("CONFIRM_DUPLICATE"))
        assertFalse(enumNames.contains("CAPTURE_OUTPUT"))
        assertTrue(enumNames.contains("RUN_COMMAND"))
        // 已合并的旧别名不再下发给模型
        assertFalse(enumNames.contains("FILE_GENERATE"))
        assertFalse(enumNames.contains("GET_CURRENT_SESSION"))
    }

    @Test
    fun parse_legacyCaptureOutputAlias_normalizesToRunCommand() {
        val parsed = AiTermuxSkillTool.parse(
            call("skill", """{"name":"CAPTURE_OUTPUT","arguments":{"command":"ls -la","timeout":20}}""")
        )
        assertTrue(parsed.isValid)
        assertNull(parsed.error)
        assertEquals("RUN_COMMAND", parsed.skillType)
        assertEquals("ls -la", parsed.params.get("command").asString)
        assertEquals(20, parsed.params.get("timeout").asInt)
    }

    @Test
    fun parse_legacyAliases_areNormalized() {
        val generate = AiTermuxSkillTool.parse(
            call("skill", """{"name":"FILE_GENERATE","arguments":{"path":"~/a.txt","content":"hi"}}""")
        )
        assertTrue(generate.isValid)
        assertEquals("FILE_WRITE", generate.skillType)
        val write = AiTermuxSkillTool.parse(
            call("skill", """{"name":"FILE_WRITE","arguments":{"path":"~/a.txt","content":"hi"}}""")
        )
        assertEquals(write.dedupeKey, generate.dedupeKey)

        val current = AiTermuxSkillTool.parse(call("skill", """{"name":"GET_CURRENT_SESSION","arguments":{}}"""))
        assertTrue(current.isValid)
        assertEquals("GET_SESSION_INFO", current.skillType)
    }

    @Test
    fun systemPrompt_hasUnifiedRunCommandAndLegacyNote() {
        val prompt = DEFAULT_SYSTEM_PROMPT
        assertTrue(prompt.contains("RUN_COMMAND"))
        assertTrue(prompt.contains("CAPTURE_OUTPUT"))
        assertFalse(prompt.contains("**CAPTURE_OUTPUT"))
        assertFalse(prompt.contains("能用它就别用 RUN_COMMAND"))
    }

    @Test
    fun defaultSystemPrompt_describesImmediateExecutionAndWebSearch() {
        assertTrue(DEFAULT_SYSTEM_PROMPT.contains("WEB_SEARCH"))
        assertTrue(DEFAULT_SYSTEM_PROMPT.contains("立即执行"))
        assertFalse(DEFAULT_SYSTEM_PROMPT.contains("类别 A"))
        assertFalse(DEFAULT_SYSTEM_PROMPT.contains("FILE_GENERATE ["))
        assertFalse(DEFAULT_SYSTEM_PROMPT.contains("GET_CURRENT_SESSION ["))
    }

    @Test
    fun parse_valid_NestedArguments() {
        val parsed = AiTermuxSkillTool.parse(
            call("skill", """{"name":"RUN_COMMAND","arguments":{"command":"ls -la","sessionId":"1"}}""")
        )
        assertTrue(parsed.isValid)
        assertNull(parsed.error)
        assertEquals("call_1", parsed.toolCallId)
        assertEquals("RUN_COMMAND", parsed.skillType)
        assertEquals("ls -la", parsed.params.get("command").asString)
        assertEquals("1", parsed.params.get("sessionId").asString)
    }

    @Test
    fun parse_skillNameIsCaseInsensitive() {
        val parsed = AiTermuxSkillTool.parse(call("skill", """{"name":"file_list","arguments":{}}"""))
        assertTrue(parsed.isValid)
        assertEquals("FILE_LIST", parsed.skillType)
    }

    @Test
    fun parse_argumentsAsJsonString_isAccepted() {
        val parsed = AiTermuxSkillTool.parse(
            call("skill", """{"name":"FILE_READ","arguments":"{\"path\":\"~/a.txt\"}"}""")
        )
        assertTrue(parsed.isValid)
        assertEquals("~/a.txt", parsed.params.get("path").asString)
    }

    @Test
    fun parse_paramsAlias_isAccepted() {
        val parsed = AiTermuxSkillTool.parse(call("skill", """{"name":"FILE_READ","params":{"path":"~/b.txt"}}"""))
        assertTrue(parsed.isValid)
        assertEquals("~/b.txt", parsed.params.get("path").asString)
    }

    @Test
    fun parse_flatArguments_isAcceptedAsFallback() {
        val parsed = AiTermuxSkillTool.parse(call("skill", """{"name":"FILE_READ","path":"~/c.txt"}"""))
        assertTrue(parsed.isValid)
        assertEquals("~/c.txt", parsed.params.get("path").asString)
        assertFalse(parsed.params.has("name"))
    }

    @Test
    fun parse_missingArguments_isEmptyObject() {
        val parsed = AiTermuxSkillTool.parse(call("skill", """{"name":"TASK_LIST"}"""))
        assertTrue(parsed.isValid)
        assertEquals(0, parsed.params.size())
    }

    @Test
    fun parse_unknownTool_isError() {
        val parsed = AiTermuxSkillTool.parse(call("RUN_COMMAND", """{"command":"ls"}"""))
        assertFalse(parsed.isValid)
        assertTrue(parsed.error!!.contains("未知工具"))
        assertTrue(parsed.error!!.contains("RUN_COMMAND"))
    }

    @Test
    fun parse_invalidJson_isError() {
        val parsed = AiTermuxSkillTool.parse(call("skill", "{not json"))
        assertFalse(parsed.isValid)
        assertTrue(parsed.error!!.contains("JSON"))
    }

    @Test
    fun parse_missingName_isError() {
        val parsed = AiTermuxSkillTool.parse(call("skill", """{"arguments":{}}"""))
        assertFalse(parsed.isValid)
        assertTrue(parsed.error!!.contains("name"))
    }

    @Test
    fun parse_unknownSkillName_isError() {
        val parsed = AiTermuxSkillTool.parse(call("skill", """{"name":"NOT_A_SKILL","arguments":{}}"""))
        assertFalse(parsed.isValid)
        assertTrue(parsed.error!!.contains("NOT_A_SKILL"))
    }

    @Test
    fun parse_internalConfirmSkill_isRejected() {
        val parsed = AiTermuxSkillTool.parse(call("skill", """{"name":"CONFIRM_DANGEROUS","arguments":{}}"""))
        assertFalse(parsed.isValid)
    }

    @Test
    fun dedupeKey_paramOrderIndependent() {
        val a = AiTermuxSkillTool.parse(
            call("skill", """{"name":"RUN_COMMAND","arguments":{"command":"ls","sessionId":"1"}}""")
        )
        val b = AiTermuxSkillTool.parse(
            call("skill", """{"name":"RUN_COMMAND","arguments":{"sessionId":"1","command":"ls"}}""")
        )
        assertEquals(a.dedupeKey, b.dedupeKey)
    }

    @Test
    fun dedupeKey_differentParamsDiffer() {
        val a = AiTermuxSkillTool.parse(call("skill", """{"name":"RUN_COMMAND","arguments":{"command":"ls"}}"""))
        val b = AiTermuxSkillTool.parse(call("skill", """{"name":"RUN_COMMAND","arguments":{"command":"pwd"}}"""))
        assertNotEquals(a.dedupeKey, b.dedupeKey)
    }

    @Test
    fun requestJson_containsToolsAndToolMessages() {
        val gson = Gson()
        val toolCall = OpenAiToolCall(
            id = "call_1",
            type = "function",
            function = OpenAiToolFunction(name = "skill", arguments = """{"name":"FILE_LIST","arguments":{}}""")
        )
        val req = ChatCompletionRequest(
            model = "test-model",
            messages = listOf(
                OpenAiMessage("system", "sys"),
                OpenAiMessage("user", "hi"),
                OpenAiMessage("assistant", "", tool_calls = listOf(toolCall)),
                OpenAiMessage("tool", "[技能结果] FILE_LIST 成功", tool_call_id = "call_1")
            ),
            stream = true,
            tools = AiTermuxSkillTool.definitions()
        )
        val root = JsonParser.parseString(gson.toJson(req)).asJsonObject
        val tools = root.getAsJsonArray("tools")
        assertEquals(1, tools.size())
        assertEquals("skill", tools[0].asJsonObject.getAsJsonObject("function").get("name").asString)
        val messages = root.getAsJsonArray("messages")
        val assistant = messages[2].asJsonObject
        val sentCalls = assistant.getAsJsonArray("tool_calls")
        assertEquals("call_1", sentCalls[0].asJsonObject.get("id").asString)
        assertEquals("function", sentCalls[0].asJsonObject.get("type").asString)
        assertFalse(sentCalls[0].asJsonObject.has("index"))
        val toolMsg = messages[3].asJsonObject
        assertEquals("tool", toolMsg.get("role").asString)
        assertEquals("call_1", toolMsg.get("tool_call_id").asString)
    }

    @Test
    fun responseJson_toolCallsAreParsed() {
        val response = """
            {"id":"x","choices":[{"index":0,"message":{"role":"assistant","content":"","tool_calls":[
              {"id":"call_1","type":"function","function":{"name":"skill","arguments":"{\"name\":\"FILE_LIST\",\"arguments\":{}}"}}
            ]}}]}
        """.trimIndent()
        val parsed = Gson().fromJson(response, ChatCompletionResponse::class.java)
        val calls = parsed.choices.first().message?.tool_calls
        assertNotNull(calls)
        assertEquals(1, calls!!.size)
        val skillCall = AiTermuxSkillTool.parse(calls[0])
        assertTrue(skillCall.isValid)
        assertEquals("FILE_LIST", skillCall.skillType)
    }

    @Test
    fun requestJson_withoutTools_omitsToolsField() {
        val req = ChatCompletionRequest(model = "m", messages = listOf(OpenAiMessage("user", "hi")))
        val root = JsonParser.parseString(Gson().toJson(req)).asJsonObject
        assertFalse(root.has("tools"))
    }

    @Test
    fun requestJson_reasoningContentRoundTripsOnlyWhenPresent() {
        val gson = Gson()
        val withReasoning = OpenAiMessage(
            role = "assistant",
            content = "answer",
            reasoning_content = "thinking"
        )
        val root = JsonParser.parseString(gson.toJson(withReasoning)).asJsonObject
        assertEquals("thinking", root.get("reasoning_content").asString)
        val without = OpenAiMessage("assistant", "answer")
        assertFalse(JsonParser.parseString(gson.toJson(without)).asJsonObject.has("reasoning_content"))
    }

    @Test
    fun paramsNestedObjectIsPreserved() {
        val json = JsonParser.parseString(
            """{"name":"FILE_WRITE","arguments":{"path":"~/a","content":"x","append":true}}"""
        ).asJsonObject
        val nested = JsonParser.parseString(
            """{"name":"FILE_WRITE","arguments":${json.getAsJsonObject("arguments")}}"""
        ).asJsonObject
        val parsed = AiTermuxSkillTool.parse(call("skill", Gson().toJson(nested)))
        assertTrue(parsed.isValid)
        assertTrue(parsed.params.get("append").asBoolean)
        assertTrue(parsed.params.get("content").isJsonPrimitive)
    }
}

package com.termux.app.terminal.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.awkoo.libterminal.engine.TerminalSession

/**
 * 解析终端会话最终显示的标题。
 *
 * 优先级：
 * 1. 用户手动重命名过（[titleCustomized]）→ 始终显示用户设置的标题，
 *    忽略终端内部软件通过 OSC 0/2 发起的标题修改；
 * 2. 未重命名 → 优先显示终端内部软件设置的 OSC 标题；
 * 3. 都没有 → 回退到建会话时的默认名 / 会话序号。
 */
fun resolveSessionTitle(
    sessionName: String,
    oscTitle: String?,
    titleCustomized: Boolean,
    defaultName: String,
    fallbackTitle: String,
): String = when {
    titleCustomized -> sessionName.ifEmpty { defaultName.ifEmpty { fallbackTitle } }
    !oscTitle.isNullOrBlank() -> oscTitle
    sessionName.isNotEmpty() -> sessionName
    defaultName.isNotEmpty() -> defaultName
    else -> fallbackTitle
}

/** 组合内订阅会话标题流并按 [resolveSessionTitle] 规则解析显示标题。 */
@Composable
fun rememberSessionDisplayTitle(
    session: TerminalSession,
    defaultName: String,
    fallbackTitle: String,
    titleCustomized: Boolean,
): String {
    val sessionName by session.sessionName.collectAsState(initial = "")
    val oscTitle by session.titleState.collectAsState(initial = null)
    return resolveSessionTitle(
        sessionName = sessionName,
        oscTitle = oscTitle,
        titleCustomized = titleCustomized,
        defaultName = defaultName,
        fallbackTitle = fallbackTitle,
    )
}

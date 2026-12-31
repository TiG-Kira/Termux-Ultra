package com.termux.app.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.termux.R
import com.termux.app.RuntimeEnvironmentResetter
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton

/**
 * 「重置运行环境 / 撤回同意」共用的确认 → 进度 → 结果弹窗流程。
 *
 * 实际清理始终交给 [RuntimeEnvironmentResetter.reset]（系统「清除应用数据」），
 * 这里只负责展示二次确认与各阶段结果，调用方通过 [showConfirm] 触发确认弹窗。
 */
@Composable
fun RuntimeEnvironmentResetFlow(
    showConfirm: Boolean,
    onDismissConfirm: () -> Unit,
    confirmTitle: String,
    confirmSummary: String,
    confirmText: String,
    cancelText: String,
) {
    val context = LocalContext.current
    var showProgress by remember { mutableStateOf(false) }
    var currentStep by remember { mutableStateOf(RuntimeEnvironmentResetter.Step.PREPARING) }
    var currentMessage by remember { mutableStateOf("") }
    var failMode by remember { mutableStateOf<Int?>(null) }
    var errorMessage by remember { mutableStateOf("") }

    fun startReset() {
        failMode = null
        errorMessage = ""
        RuntimeEnvironmentResetter.reset(
            context,
            object : RuntimeEnvironmentResetter.Listener {
                override fun onStepUpdate(step: RuntimeEnvironmentResetter.Step, message: String) {
                    currentStep = step
                    currentMessage = message
                }

                override fun onSuccess() {
                    failMode = null
                    showProgress = true
                }

                override fun onFailBeforePurge(message: String) {
                    failMode = 0
                    errorMessage = message
                    showProgress = true
                }

                override fun onFallbackToSettings(message: String) {
                    failMode = 1
                    errorMessage = message
                    showProgress = true
                }
            }
        )
        showProgress = true
    }

    OverlayDialog(
        title = confirmTitle,
        summary = confirmSummary,
        show = showConfirm,
        onDismissRequest = onDismissConfirm,
        content = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    text = cancelText,
                    onClick = onDismissConfirm,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = confirmText,
                    onClick = {
                        onDismissConfirm()
                        startReset()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    )

    OverlayDialog(
        title = when (failMode) {
            null -> if (currentStep == RuntimeEnvironmentResetter.Step.DONE)
                context.getString(R.string.reset_runtime_env_success_title)
                else context.getString(R.string.reset_runtime_env_title)
            0 -> context.getString(R.string.reset_runtime_env_title_aborted)
            1 -> context.getString(R.string.reset_runtime_env_title_manual)
            else -> context.getString(R.string.reset_runtime_env_title)
        },
        summary = when (failMode) {
            null -> if (currentStep == RuntimeEnvironmentResetter.Step.DONE)
                context.getString(R.string.reset_runtime_env_success_summary)
                else currentMessage
            0 -> context.getString(R.string.reset_runtime_env_fail_before_purge, errorMessage)
            1 -> context.getString(R.string.reset_runtime_env_fail_fallback, errorMessage)
            else -> currentMessage
        },
        show = showProgress,
        onDismissRequest = { if (failMode != 0) showProgress = false },
        content = {
            when {
                failMode == null && currentStep == RuntimeEnvironmentResetter.Step.DONE -> {
                    TextButton(
                        text = context.getString(R.string.reset_runtime_env_done_button),
                        onClick = { showProgress = false },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                failMode == 0 -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TextButton(
                            text = context.getString(R.string.reset_runtime_env_cancel),
                            onClick = { showProgress = false },
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            text = context.getString(R.string.reset_runtime_env_retry),
                            onClick = {
                                showProgress = false
                                startReset()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                failMode == 1 -> {
                    TextButton(
                        text = context.getString(R.string.ok),
                        onClick = { showProgress = false },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(end = 16.dp)
                        )
                        Text(text = currentMessage)
                    }
                }
            }
        }
    )
}

package com.termux.app.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon as MaterialIcon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.termux.R
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.ChevronBackward
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 关于页 →「使用条款」浏览页。
 *
 * 复用 OOBE 的 [EulaContent] / [OpenSourceLicenseSummary] 条款正文，并在末尾提供
 * 「撤回同意许可条款」入口：二次确认后走 [RuntimeEnvironmentResetFlow] 执行已有的
 * 重置运行环境流程（系统清除应用数据）。
 */
@Composable
fun TermsScreen(
    eulaLastModified: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val glassPage = rememberGlassPageBackdrop()
    val scrollBehavior = MiuixScrollBehavior()
    val density = LocalDensity.current
    val systemNavBarsHeight = with(density) {
        WindowInsets.navigationBars.getBottom(density).toDp()
    }
    var showWithdrawConfirm by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    Box(modifier = Modifier.fillMaxSize()) {
        // 与关于页一致：取景层只录不透明底色，顶栏单独在外层采样。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(glassPage.contentModifier)
        ) {
            Box(modifier = Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface))
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                GlassTopAppBar(
                    title = context.getString(R.string.license_agreement),
                    backdrop = glassPage.backdrop,
                    progressiveBlur = LocalGlassProgressiveBlur.current,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        GlassIconButton(onClick = onBack) {
                            Icon(
                                imageVector = MiuixIcons.Glass.ChevronBackward,
                                contentDescription = stringResource(R.string.back),
                                tint = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    },
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = standaloneContentPadding(padding, bottom = systemNavBarsHeight + KiContentBottomGap),
                verticalArrangement = Arrangement.Top
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = KiSpace.screen),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(R.drawable.oobe_terms),
                            contentDescription = null,
                            modifier = Modifier.size(70.dp)
                        )
                        Spacer(modifier = Modifier.height(KiSpace.md))
                        Text(
                            text = context.getString(R.string.termux_ultra_eula),
                            fontSize = KiType.metric,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(KiSpace.sm))
                        Text(
                            text = context.getString(R.string.terms_page_subtitle),
                            fontSize = KiType.body,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(KiSpace.xxl))
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(KiSpace.xl)) {
                                Row(verticalAlignment = Alignment.Top) {
                                    MaterialIcon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(KiSpace.lg))
                                    Text(
                                        text = context.getString(R.string.terms_page_intro),
                                        fontSize = KiType.body,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(KiSpace.xxl))
                    }
                }

                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = KiSpace.screen)
                    ) {
                        Text(
                            text = context.getString(R.string.termux_ultra_eula),
                            fontSize = KiType.heading,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KiSpace.xs))
                        Text(
                            text = stringResource(R.string.terms_page_last_modified, eulaLastModified),
                            fontSize = KiType.label,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                        )
                        Spacer(modifier = Modifier.height(KiSpace.xl))
                        EulaContent()

                        Spacer(modifier = Modifier.height(KiSpace.section))
                        Text(
                            text = context.getString(R.string.terms_page_opensource_title),
                            fontSize = KiType.heading,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KiSpace.lg))
                        OpenSourceLicenseSummary()
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(KiSpace.section))
                }

                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = KiSpace.screen)
                    ) {
                        Column(
                            modifier = Modifier.padding(KiSpace.xl),
                            verticalArrangement = Arrangement.spacedBy(KiSpace.md)
                        ) {
                            Text(
                                text = context.getString(R.string.terms_withdraw_title),
                                fontSize = KiType.title,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface
                            )
                            Text(
                                text = context.getString(R.string.terms_withdraw_summary),
                                fontSize = KiType.label,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary
                            )
                            Button(
                                onClick = { showWithdrawConfirm = true },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    color = MiuixTheme.colorScheme.error
                                )
                            ) {
                                Text(
                                    text = context.getString(R.string.terms_withdraw_button),
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(KiSpace.section))
                }
            }

            // 弹窗必须挂在 Scaffold 内容内，OverlayDialog(renderInRootScaffold) 才能拿到根
            // Scaffold 并正确分发点击；放在外层 Box 与 Scaffold 同级会导致按钮失效。
            RuntimeEnvironmentResetFlow(
                showConfirm = showWithdrawConfirm,
                onDismissConfirm = { showWithdrawConfirm = false },
                confirmTitle = context.getString(R.string.terms_withdraw_confirm_title),
                confirmSummary = context.getString(R.string.terms_withdraw_confirm_body),
                confirmText = context.getString(R.string.terms_withdraw_confirm_ok),
                cancelText = context.getString(R.string.terms_withdraw_confirm_cancel),
            )
        }
    }
}

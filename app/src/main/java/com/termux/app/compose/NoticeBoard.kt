package com.termux.app.compose

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.termux.R
import com.termux.app.activities.NoticeBoardActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.suspendCancellableCoroutine
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 公告板内容状态。 */
sealed interface NoticeBoardState {
    data object Loading : NoticeBoardState
    data class Ready(val content: String) : NoticeBoardState
    data object Failed : NoticeBoardState
}

/**
 * 仓库根目录 NOTICE.md 公告板内容仓库。
 *
 * 从 GitHub raw 拉取全文；考虑到部分网络环境直连 GitHub 不通，所有候选源
 * （直连 + gh-proxy 系加速器 + jsDelivr CDN）并发竞速，任一先返回有效正文
 * 即采用并取消其余请求——连不上 GitHub 的网络下由加速器兜底，可连时直连
 * 通常最先返回，不增加额外等待。进程级缓存 10 分钟：总览页卡片与 GitHub
 * 账户页预览卡共用同一条 [state]，进页面时 [refreshIfNeeded] 按需刷新，
 * 公告页 [refresh] 强制拉最新。
 */
object NoticeBoardRepository {
    private const val NOTICE_RAW_URL =
        "https://raw.githubusercontent.com/TiG-Kira/Termux-Ultra/main/NOTICE.md"

    /** gh-proxy 系加速器前缀（拼接原始 raw URL 即为代理 URL）。 */
    private val PROXY_PREFIXES = listOf(
        "https://ghfast.top/",
        "https://gh-proxy.com/",
        "https://ghproxy.net/",
        "https://gh.llkk.cc/",
        "https://mirror.ghproxy.com/",
    )

    /** 候选源：直连 GitHub raw、jsDelivr CDN、各 gh-proxy 系加速器。 */
    private val candidateUrls: List<String> = buildList {
        add(NOTICE_RAW_URL)
        add("https://cdn.jsdelivr.net/gh/TiG-Kira/Termux-Ultra@main/NOTICE.md")
        PROXY_PREFIXES.forEach { add(it + NOTICE_RAW_URL) }
    }
    private const val CACHE_TTL_MS = 10 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client = okhttp3.OkHttpClient.Builder()
        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow<NoticeBoardState>(NoticeBoardState.Loading)
    val state: StateFlow<NoticeBoardState> = _state.asStateFlow()

    @Volatile private var fetchedAt = 0L
    @Volatile private var inFlight = false

    /** 进页面时调用：缓存未过期则直接复用，否则后台刷新一次。 */
    fun refreshIfNeeded() {
        if (inFlight) return
        val current = _state.value
        if (current is NoticeBoardState.Ready &&
            System.currentTimeMillis() - fetchedAt < CACHE_TTL_MS
        ) return
        inFlight = true
        scope.launch { fetchInternal() }
    }

    /** 强制重新拉取（公告页进入 / 重试）。 */
    fun refresh() {
        if (inFlight) return
        inFlight = true
        scope.launch { fetchInternal() }
    }

    /** 单源异步抓取：成功且正文非空返回正文，否则 null；取消协程会同步取消底层 HTTP 调用。 */
    private suspend fun fetchOne(url: String): String? {
        val call = try {
            val request = okhttp3.Request.Builder().url(url).build()
            client.newCall(request)
        } catch (_: Exception) {
            return null
        }
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    if (continuation.isActive) continuation.resume(null, null)
                }

                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    val body = try {
                        response.use { res ->
                            if (res.isSuccessful) res.body?.string()?.takeIf { content -> content.isNotBlank() } else null
                        }
                    } catch (_: Exception) {
                        null
                    }
                    if (continuation.isActive) continuation.resume(body, null)
                }
            })
        }
    }

    private suspend fun fetchInternal() {
        try {
            // 所有候选源并发竞速：谁先返回有效正文就用谁，其余请求取消。
            // select 在已完成的 Deferred 上立即返回，逐轮淘汰失败者直到出现首个成功。
            val winner = coroutineScope {
                val pending = candidateUrls.map { url ->
                    async { fetchOne(url) }
                }.toMutableList()
                var body: String? = null
                while (pending.isNotEmpty() && body == null) {
                    val (d, v) = select {
                        pending.forEach { it.onAwait { value -> it to value } }
                    }
                    pending.remove(d)
                    if (!v.isNullOrBlank()) body = v
                }
                pending.forEach { it.cancel() }
                body
            }
            if (winner != null) {
                _state.value = NoticeBoardState.Ready(winner)
                fetchedAt = System.currentTimeMillis()
                return
            }
            // 全部源失败时保留已有的缓存内容，只在确实无内容时才置为 Failed
            if (_state.value !is NoticeBoardState.Ready) _state.value = NoticeBoardState.Failed
        } catch (_: Exception) {
            if (_state.value !is NoticeBoardState.Ready) _state.value = NoticeBoardState.Failed
        } finally {
            inFlight = false
        }
    }

    /** 取公告的纯文本简述：剥掉 Markdown 标记、压缩空白，供卡片预览。 */
    fun brief(markdown: String, maxChars: Int = 90): String {
        val plain = markdown
            .replace(Regex("```[\\s\\S]*?```"), " ")
            .replace(Regex("!\\[.*?]\\(.*?\\)"), " ")
            .replace(Regex("\\[([^]]*)]\\([^)]*\\)"), "$1")
            .replace(Regex("(?m)^#{1,6}\\s*"), "")
            .replace(Regex("[*_`~>]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (plain.length <= maxChars) plain else plain.take(maxChars) + "…"
    }
}

/**
 * 公告板预览卡（GitHub 账户页用户卡片下方）。
 *
 * 显示 NOTICE.md 的简略内容，点击进入公告页看全文。
 */
@Composable
fun NoticeBoardPreviewCard() {
    val context = LocalContext.current
    val state by NoticeBoardRepository.state.collectAsState()
    LaunchedEffect(Unit) { NoticeBoardRepository.refreshIfNeeded() }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                context.startActivity(Intent(context, NoticeBoardActivity::class.java))
            }
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                text = stringResource(R.string.notice_board_title),
                fontSize = KiType.title,
                fontWeight = FontWeight.Bold,
                color = MiuixTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            val cachedBrief = remember(state) {
                (state as? NoticeBoardState.Ready)?.let { NoticeBoardRepository.brief(it.content) }
            }
            val summaryText = cachedBrief ?: when (state) {
                NoticeBoardState.Loading -> stringResource(R.string.notice_board_loading)
                else -> stringResource(R.string.notice_board_empty)
            }
            Text(
                text = summaryText,
                fontSize = KiType.label,
                lineHeight = 18.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.notice_board_hint),
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.primary
            )
        }
    }
}

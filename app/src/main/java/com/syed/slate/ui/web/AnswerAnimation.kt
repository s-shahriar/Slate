package com.syed.slate.ui.web

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.syed.slate.SlateApp
import com.syed.slate.backend.ModuleId
import com.syed.slate.content.Item
import com.syed.slate.ui.theme.LocalPalette
import com.syed.slate.ui.theme.Palette
import com.syed.slate.ui.theme.isDark
import org.json.JSONObject

/** One question's animation: its header, and the page (shared player + this animation) from the database. */
class AnswerAnimation(val title: String, val steps: Int, private val playerCss: String, private val playerJs: String, private val js: String) {
    /** The same page the web app builds (ict-quiz shared/AnswerAnimation.jsx): tokens, player, animation. */
    fun page(p: Palette): String = buildString(playerCss.length + playerJs.length + js.length + 4096) {
        append("""<!doctype html><html data-theme="${if (p.isDark) "dark" else "light"}"><head><meta charset="utf-8">""")
        append("""<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">""")
        append("""<link rel="stylesheet" href="base.css"><style>${themeVariables(p, p.isDark)}:root{--c:var(--accent);--bad-tint:color-mix(in srgb,var(--bad) 13%,transparent);--info-tint:color-mix(in srgb,var(--info) 13%,transparent)}</style>""")
        append("<style>").append(playerCss).append("</style></head><body><script>window.hostHeight=h=>Slate.height(h)</script>")
        append("<script>").append(playerJs).append("</script><script>").append(js).append("</script></body></html>")
    }

    companion object {
        /** `content_blobs` rows of kind `anim`: `_player` {css, js} and `<module>/<question id>` {title, steps, js}. */
        fun of(item: Item, payload: (key: String) -> JSONObject?): AnswerAnimation? {
            val id = item.data.optString("id").ifEmpty { return null }
            val module = item.uid?.substringBefore(':', "")?.ifEmpty { null } ?: return null
            val a = payload("$module/$id") ?: return null
            val player = payload("_player") ?: return null
            return AnswerAnimation(a.optString("title"), a.optInt("steps"), player.optString("css"), player.optString("js"), a.optString("js"))
        }
    }
}

/** The animation published for [item], or null. Follows the blob cache, so a new one appears after a refresh. */
@Composable
fun rememberAnimation(item: Item): AnswerAnimation? {
    val blobs = (LocalContext.current.applicationContext as SlateApp).module(ModuleId.ICT).blobs
    val version by blobs.version.collectAsState()
    return remember(item, version) { AnswerAnimation.of(item) { blobs.payload("anim", it) } }
}

/** The small mark under a question that has an animation. */
@Composable
fun AnimationChip() {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        Modifier.clip(CircleShape).background(primary.copy(alpha = .11f)).padding(start = 7.dp, end = 10.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(Icons.Filled.PlayArrow, null, Modifier.size(14.dp), tint = primary)
        Text("Animation", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = primary)
    }
}

private fun bn(n: Int) = n.toString().map { '০' + (it - '0') }.joinToString("")

/** The animation block under সংক্ষেপ: folded until tapped, tapped again it folds; it scrolls with the answer. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnimationBlock(anim: AnswerAnimation, key: String?) {
    val p = LocalPalette.current
    val primary = MaterialTheme.colorScheme.primary
    val shape = MaterialTheme.shapes.medium
    var open by rememberSaveable(key) { mutableStateOf(false) }
    // Kept across scrolling away and back, so the list does not jump while the page loads again.
    var height by rememberSaveable(key) { mutableIntStateOf(0) }
    val turn by animateFloatAsState(if (open) 180f else 0f, com.syed.slate.ui.component.Motion.fast(), label = "chevron")
    val bring = remember { BringIntoViewRequester() }
    var fresh by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val clear = with(LocalDensity.current) { 58.dp.toPx() } // room above for the floating "প্রশ্ন" tab
    // Just opened and measured: wait for the block to be laid out at its full height, then bring all of it on screen.
    LaunchedEffect(open, height > 0) {
        if (fresh && height > 0) { fresh = false; repeat(2) { withFrameNanos {} }; bring.bringIntoView(Rect(0f, -clear, size.width.toFloat(), size.height.toFloat())) }
    }
    Column(Modifier.fillMaxWidth().onSizeChanged { size = it }.bringIntoViewRequester(bring).clip(shape).background(p.surface).border(1.dp, primary.copy(alpha = .28f), shape)) {
        Row(
            Modifier.fillMaxWidth().background(primary.copy(alpha = .07f).compositeOver(p.elevated))
                .clickable { open = !open; fresh = open; if (!open) height = 0 }.padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(primary), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(20.dp), tint = p.surface)
            }
            Column(Modifier.weight(1f)) {
                Text("Animation: ${anim.title}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 21.sp))
                Text("${bn(anim.steps)} ধাপ", style = MaterialTheme.typography.labelMedium, color = p.text3)
            }
            Icon(Icons.Filled.ExpandMore, if (open) "Close animation" else "Open animation", Modifier.rotate(turn), tint = p.text3)
        }
        if (open) AnimationPage(anim, p, Modifier.fillMaxWidth().height(height.coerceAtLeast(1).dp)) { height = it }
    }
}

private class HeightBridge(private val onHeight: (Int) -> Unit) {
    private val ui = Handler(Looper.getMainLooper())
    @JavascriptInterface fun height(px: Int) { if (px in 1..4000) ui.post { onHeight(px) } }
}

/** The page itself: local only, no network or files beyond the app's own assets, like [FormulaPage]. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun AnimationPage(anim: AnswerAnimation, palette: Palette, modifier: Modifier, onHeight: (Int) -> Unit) {
    val page = remember(anim, palette) { anim.page(palette) }
    AndroidView(
        modifier = modifier,
        factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false; settings.allowContentAccess = false
                settings.blockNetworkLoads = true; settings.domStorageEnabled = false
                settings.setSupportZoom(false); settings.textZoom = 100
                isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false
                overScrollMode = WebView.OVER_SCROLL_NEVER
                isLongClickable = false; setOnLongClickListener { true }
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                addJavascriptInterface(HeightBridge(onHeight), "Slate")
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                }
            }
        },
        update = { w -> if (w.tag != page) { w.tag = page; w.loadDataWithBaseURL("file:///android_asset/web/", page, "text/html", "utf-8", null) } },
        onRelease = { it.destroy() },
    )
}

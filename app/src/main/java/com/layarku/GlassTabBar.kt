package com.layarku

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val LENS = """
uniform shader img;
uniform float2 size;
uniform float band;
half4 main(float2 p) {
    float r = size.y * 0.5;
    float2 c = p - size * 0.5;
    float2 q = float2(max(abs(c.x) - (size.x * 0.5 - r), 0.0) * sign(c.x), c.y);
    float len = length(q);
    float t = clamp((len - (r - band)) / band, 0.0, 1.0);
    float2 d = q / max(len, 0.001) * t * t * band;
    half4 col = img.eval(p - d);
    col.r = img.eval(p - d * 1.1).r;
    col.b = img.eval(p - d * 0.9).b;
    return col;
}
"""

@Composable
fun GlassTabBar(tabs: List<Pair<String, String>>, pager: PagerState, behind: GraphicsLayer) {
    val c = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val glass = rememberGraphicsLayer()
    var origin by remember { mutableStateOf(Offset.Zero) }
    var held by remember { mutableStateOf(false) }
    val press = animateFloatAsState(if (held) 1f else 0f, spring(0.5f, 400f), label = "press")
    val head = remember { Animatable(pager.currentPage.toFloat()) }
    val tail = remember { Animatable(pager.currentPage.toFloat()) }
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) RuntimeShader(LENS) else null }
    val rim = remember {
        Brush.verticalGradient(listOf(Color.White.copy(0.5f), Color.White.copy(0.05f), Color.White.copy(0.25f)))
    }

    // Dua pegas beda kecepatan = efek tetesan cair
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage + pager.currentPageOffsetFraction }.collect { v ->
            launch { head.animateTo(v, spring(0.8f, 900f)) }
            launch { tail.animateTo(v, spring(0.75f, 220f)) }
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth().height(68.dp)
        .onGloballyPositioned { origin = it.positionInRoot() }
        .clip(CircleShape)
        .drawWithCache {
            val blur = RenderEffect.createBlurEffect(8.dp.toPx(), 8.dp.toPx(), Shader.TileMode.CLAMP)
            glass.renderEffect = if (Build.VERSION.SDK_INT >= 33 && shader != null) {
                shader.setFloatUniform("size", size.width, size.height)
                shader.setFloatUniform("band", 24.dp.toPx())
                RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "img"), blur)
                    .asComposeRenderEffect()
            } else blur.asComposeRenderEffect()
            onDrawBehind {
                glass.record(IntSize(size.width.toInt(), size.height.toInt())) {
                    translate(-origin.x, -origin.y) { drawLayer(behind) }
                }
                drawLayer(glass)
                drawRect(c.surface.copy(alpha = 0.55f))
            }
        }
        .border(1.dp, rim, CircleShape)) {
        val item = constraints.maxWidth.toFloat() / tabs.size

        Row(Modifier.fillMaxSize()
            .drawBehind {
                val pad = 5.dp.toPx() - press.value * 3.dp.toPx()
                val left = min(head.value, tail.value) * item + pad
                val right = max(head.value, tail.value) * item + item - pad
                val squash = min(abs(head.value - tail.value), 1f) * 5.dp.toPx()
                val h = size.height - 2 * (pad + squash)
                drawRoundRect(Blue.copy(alpha = 0.18f), Offset(left, pad + squash),
                    Size(right - left, h), CornerRadius(h / 2))
            }
            .pointerInput(item) {
                val settle = { held = false; scope.launch { pager.animateScrollToPage(pager.currentPage) }; Unit }
                detectHorizontalDragGestures(
                    onDragStart = { held = true }, onDragEnd = settle, onDragCancel = settle
                ) { change, amount ->
                    change.consume()
                    pager.dispatchRawDelta(amount / item * pager.layoutInfo.pageSize)
                }
            }) {
            tabs.forEachIndexed { i, (_, name) ->
                Box(Modifier.weight(1f).fillMaxHeight()
                    .clickable(interactionSource = null, indication = null) {
                        scope.launch { pager.animateScrollToPage(i, animationSpec = spring(0.85f, 300f)) }
                    }, contentAlignment = Alignment.Center) {
                    Text(name, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        color = if (pager.currentPage == i) Blue else c.onSurface)
                }
            }
        }
    }
}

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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

// Lensa di tepi, dengan sedikit pecahan warna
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
    col.r = img.eval(p - d * 1.15).r;
    col.b = img.eval(p - d * 0.85).b;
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
    val press by animateFloatAsState(if (held) 1f else 0f, spring(0.55f, 300f), label = "press")
    val shader = remember { if (Build.VERSION.SDK_INT >= 33) RuntimeShader(LENS) else null }
    val rim = remember {
        Brush.verticalGradient(listOf(Color.White.copy(0.85f), Color.White.copy(0.1f), Color.White.copy(0.45f)))
    }

    BoxWithConstraints(Modifier.fillMaxWidth().height(72.dp)
        .graphicsLayer { scaleX = 1f + press * 0.02f; scaleY = 1f + press * 0.02f }
        .onGloballyPositioned { origin = it.positionInRoot() }
        .clip(CircleShape)
        .drawWithCache {
            // Efek hanya dibuat saat ukuran berubah, bukan tiap frame
            val blur = RenderEffect.createBlurEffect(2.dp.toPx(), 2.dp.toPx(), Shader.TileMode.CLAMP)
            glass.renderEffect = if (Build.VERSION.SDK_INT >= 33 && shader != null) {
                shader.setFloatUniform("size", size.width, size.height)
                shader.setFloatUniform("band", 28.dp.toPx())
                RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader, "img"), blur)
                    .asComposeRenderEffect()
            } else blur.asComposeRenderEffect()
            onDrawBehind {
                glass.record(IntSize(size.width.toInt(), size.height.toInt())) {
                    translate(-origin.x, -origin.y) { drawLayer(behind) }
                }
                drawLayer(glass)
                drawRect(c.surface.copy(alpha = 0.22f))
            }
        }
        .border(1.2.dp, rim, CircleShape)) {
        val item = constraints.maxWidth.toFloat() / tabs.size

        // Gelembung mengikuti posisi halaman
        Box(Modifier.fillMaxHeight().width(maxWidth / tabs.size)
            .graphicsLayer {
                val move = pager.currentPageOffsetFraction
                val stretch = kotlin.math.abs(move) * 0.5f
                translationX = (pager.currentPage + move) * item
                scaleX = 1f + stretch + press * 0.12f
                scaleY = 1f - stretch * 0.3f + press * 0.12f
            }
            .padding(5.dp).clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Color.White.copy(0.35f), Blue.copy(0.28f))))
            .border(1.dp, rim, CircleShape))

        Row(Modifier.fillMaxSize().pointerInput(item) {
            val settle = { held = false; scope.launch { pager.animateScrollToPage(pager.currentPage) }; Unit }
            detectHorizontalDragGestures(
                onDragStart = { held = true }, onDragEnd = settle, onDragCancel = settle
            ) { change, amount ->
                change.consume()
                pager.dispatchRawDelta(amount / item * pager.layoutInfo.pageSize)
            }
        }) {
            tabs.forEachIndexed { i, (emoji, name) ->
                Column(Modifier.weight(1f).fillMaxHeight()
                    .clickable(interactionSource = null, indication = null) {
                        scope.launch { pager.animateScrollToPage(i, animationSpec = spring(0.8f, 260f)) }
                    },
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(emoji, fontSize = 20.sp)
                    Text(name, fontSize = 12.sp, color = c.onSurface)
                }
            }
        }
    }
}
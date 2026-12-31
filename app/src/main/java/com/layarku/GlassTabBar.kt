package com.layarku

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.*
import kotlin.math.abs
import kotlin.math.roundToInt

private fun rim(top: Float) = Brush.verticalGradient(
    listOf(Color.White.copy(alpha = top), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = top / 2))
)

@Composable
fun GlassTabBar(tabs: List<String>, selected: Int, haze: HazeState, onSelect: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val select by rememberUpdatedState(onSelect)
    val glass = HazeStyle(backgroundColor = c.background, tint = HazeTint(c.surface.copy(alpha = 0.35f)), blurRadius = 30.dp)

    BoxWithConstraints(Modifier.fillMaxWidth().height(64.dp).clip(CircleShape).hazeEffect(haze, glass)
        .border(1.dp, rim(0.6f), CircleShape).padding(4.dp)) {
        val tabWidth = maxWidth / tabs.size
        val px = with(LocalDensity.current) { tabWidth.toPx() }
        val last = tabs.lastIndex.toFloat()
        var drag by remember { mutableStateOf<Float?>(null) }
        val target = drag ?: selected.toFloat()
        val pos by animateFloatAsState(target, spring(0.65f, Spring.StiffnessMediumLow), label = "pos")
        val press by animateFloatAsState(if (drag != null) 1f else 0f, label = "press")

        // Gelembung kaca: melar saat bergerak, membesar saat ditahan
        Box(Modifier.offset { IntOffset((pos * px).roundToInt(), 0) }.width(tabWidth).fillMaxHeight()
            .graphicsLayer {
                val stretch = (abs(target - pos) * 0.2f).coerceAtMost(0.2f)
                scaleX = 1f + stretch + press * 0.04f
                scaleY = 1f - stretch / 2 + press * 0.04f
            }
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(Blue.copy(alpha = 0.38f), Blue.copy(alpha = 0.14f))))
            .border(1.dp, rim(0.8f), CircleShape))

        Row(Modifier.fillMaxSize().pointerInput(px, tabs.size) {
            detectHorizontalDragGestures(
                onDragStart = { drag = (it.x / px - 0.5f).coerceIn(0f, last) },
                onDragEnd = { drag?.let { select(it.roundToInt()) }; drag = null },
                onDragCancel = { drag = null }
            ) { change, amount ->
                change.consume()
                drag = ((drag ?: 0f) + amount / px).coerceIn(0f, last)
            }
        }) {
            tabs.forEachIndexed { i, name ->
                Box(Modifier.weight(1f).fillMaxHeight()
                    .clickable(interactionSource = null, indication = null) { select(i) },
                    contentAlignment = Alignment.Center) {
                    Text(name, color = c.onSurface,
                        fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}
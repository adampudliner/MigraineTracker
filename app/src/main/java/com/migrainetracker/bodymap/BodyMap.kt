package com.migrainetracker.bodymap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.min

private class ViewTransform(size: Size) {
    val scale = min(size.width / BodyRegions.WIDTH, size.height / BodyRegions.HEIGHT)
    val ox = (size.width - BodyRegions.WIDTH * scale) / 2
    val oy = (size.height - BodyRegions.HEIGHT * scale) / 2
    fun toScreen(p: Pt) = Offset(ox + p.x * scale, oy + p.y * scale)
    fun toView(o: Offset) = Pt((o.x - ox) / scale, (o.y - oy) / scale)
}

private fun List<Pt>.toPath(t: ViewTransform, close: Boolean = true) = Path().apply {
    forEachIndexed { i, p ->
        val s = t.toScreen(p)
        if (i == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
    }
    if (close) close()
}

/**
 * Draws one view of the head/neck/back sketch.
 * [regionColor] returns a fill colour for a region, or null to leave it unpainted.
 * When [onRegionTap] is non-null the sketch is interactive.
 */
@Composable
fun BodyMap(
    kind: ViewKind,
    regionColor: (String) -> Color?,
    modifier: Modifier = Modifier,
    onRegionTap: ((String) -> Unit)? = null,
) {
    val view = BodyRegions.view(kind)
    val skin = MaterialTheme.colorScheme.surfaceVariant
    val outline = MaterialTheme.colorScheme.onSurfaceVariant
    val tapHandler = rememberUpdatedState(onRegionTap)

    var mod = modifier.semantics { contentDescription = "${kind.label} view of head, neck and back" }
    if (onRegionTap != null) {
        mod = mod.pointerInput(kind) {
            detectTapGestures { offset ->
                val t = ViewTransform(Size(size.width.toFloat(), size.height.toFloat()))
                view.hitTest(t.toView(offset))?.let { tapHandler.value?.invoke(it) }
            }
        }
    }

    Canvas(mod) {
        val t = ViewTransform(size)
        val thin = 1f * density
        for (layer in view.layers) {
            val path = layer.outline.toPath(t)
            drawPath(path, skin)
            clipPath(path) {
                for (area in layer.areas) {
                    val tl = t.toScreen(Pt(area.box.l.coerceAtLeast(-5f), area.box.t.coerceAtLeast(-5f)))
                    val br = t.toScreen(Pt(area.box.r.coerceAtMost(BodyRegions.WIDTH + 5), area.box.b.coerceAtMost(BodyRegions.HEIGHT + 5)))
                    val sz = Size(br.x - tl.x, br.y - tl.y)
                    regionColor(area.regionId)?.let { drawRect(it, tl, sz) }
                    drawRect(
                        outline.copy(alpha = 0.25f), tl, sz,
                        style = Stroke(thin, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * density, 3 * density))),
                    )
                }
            }
            drawPath(path, outline, style = Stroke(2f * density, join = StrokeJoin.Round))
        }
        for (d in view.details) {
            drawPath(d.toPath(t, close = false), outline.copy(alpha = 0.7f), style = Stroke(1.5f * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** Heat-map colour from skin tone (0) to deep red (1). */
fun heatColor(base: Color, intensity: Float): Color =
    if (intensity <= 0f) base
    else lerp(Color(0xFFFFD54F), Color(0xFFC62828), intensity.coerceIn(0f, 1f))

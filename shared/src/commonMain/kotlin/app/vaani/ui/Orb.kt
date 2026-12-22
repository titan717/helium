package app.vaani.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * GPU shader for the Helium orb: a lit glass sphere with slow liquid light flowing inside and a halo
 * that swells with your voice. Same source runs as AGSL (Android 13+) and SkSL (desktop Skia).
 */
const val ORB_SHADER = """
uniform float2 iRes;
uniform float iTime;
uniform float iLevel;
uniform float iActive;

half4 main(float2 fc) {
    float2 uv = (fc - iRes * 0.5) / (min(iRes.x, iRes.y) * 0.5);
    float r = length(uv);
    float R = 0.66 + iLevel * 0.05;
    float3 deep = float3(0.043, 0.196, 0.851);
    float3 acc = float3(0.184, 0.420, 1.0);
    float3 soft = float3(0.561, 0.706, 1.0);
    float3 col = float3(0.0);
    float a = 0.0;
    if (r < R) {
        float2 p = uv / R;
        float z = sqrt(max(0.0, 1.0 - dot(p, p)));
        float3 n = float3(p, z);
        float3 L = normalize(float3(-0.45, -0.6, 0.75));
        float diff = clamp(dot(n, L), 0.0, 1.0);
        float t = iTime * (0.35 + iActive * 0.5);
        float flow = sin(p.x * 3.1 + t + sin(p.y * 4.3 - t * 0.8) * 1.4) * 0.5 + 0.5;
        float flow2 = sin(p.y * 2.3 - t * 1.3 + sin(p.x * 3.7 + t * 0.6)) * 0.5 + 0.5;
        col = mix(deep, acc, 0.35 + 0.65 * diff);
        col = mix(col, soft, flow * flow2 * (0.28 + iLevel * 0.35));
        float fres = pow(1.0 - z, 2.6);
        col += soft * fres * 0.55;
        float3 H = normalize(L + float3(0.0, 0.0, 1.0));
        float spec = pow(clamp(dot(n, H), 0.0, 1.0), 48.0);
        col += float3(1.0) * spec * 0.85;
        float edge = smoothstep(R, R - 0.012, r);
        a = edge;
        col *= a;
    }
    float g = exp(-max(r - R, 0.0) * (5.2 - iLevel * 2.2)) * (0.22 + iLevel * 0.55 + iActive * 0.12);
    float3 glow = acc * g * (1.0 - a);
    col += glow;
    a = max(a, g * (1.0 - a));
    return half4(half3(col), half(a));
}
"""

/** Platform hook for the runtime shader. Returns null when shaders are unavailable (older Android). */
expect class OrbShader() {
    fun brush(width: Float, height: Float, time: Float, level: Float, active: Float): Brush?
}

/**
 * The Helium mark, alive. [level] 0..1 drives the halo and the bars; [active] says we're listening.
 * Falls back to layered gradients wherever runtime shaders aren't supported.
 */
@Composable
fun HeliumOrb(
    modifier: Modifier = Modifier,
    level: Float = 0f,
    active: Boolean = false,
    working: Boolean = false,
    bars: Boolean = true,
) {
    val reduce = LocalExtra.current.reduceMotion
    val shader = remember { OrbShader() }
    val inf = rememberInfiniteTransition()
    val time by inf.animateFloat(0f, 1000f, infiniteRepeatable(tween(1_000_000, easing = LinearEasing)))
    val breath by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2600), RepeatMode.Reverse))
    val lvl by animateFloatAsState(if (active) level.coerceIn(0f, 1f) else 0f, spring(dampingRatio = 0.55f, stiffness = 260f))
    val act by animateFloatAsState(if (active || working) 1f else 0f, tween(400))
    val barHistory = remember { mutableStateListOf(0.3f, 0.55f, 0.8f, 0.5f) }
    LaunchedEffect(level, active) {
        if (active) { barHistory.removeAt(0); barHistory.add(level.coerceIn(0f, 1f)) }
    }
    val t = if (reduce) 0f else time
    val pulse = if (reduce) 0f else breath
    Box(modifier.graphicsLayer { val s = 1f + pulse * 0.025f + lvl * 0.06f; scaleX = s; scaleY = s }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val b = shader.brush(size.width, size.height, t, lvl, act)
            if (b != null) drawRect(b) else drawFallbackOrb(lvl, act, t)
            if (bars) drawBars(barHistory, active, working, t)
        }
    }
}

private fun DrawScope.drawFallbackOrb(level: Float, active: Float, t: Float) {
    val c = center
    val r = min(size.width, size.height) / 2f * (0.66f + level * 0.05f)
    drawCircle(Brush.radialGradient(listOf(He.Accent.copy(alpha = 0.28f + level * 0.4f + active * 0.1f), Color.Transparent), c, r * 1.9f), r * 1.9f, c)
    drawCircle(Brush.radialGradient(listOf(He.AccentSoft, He.Accent, He.AccentDeep), Offset(c.x - r * 0.35f, c.y - r * 0.45f), r * 1.5f), r, c)
    val swirl = (sin(t * 0.6f) * 0.5f + 0.5f)
    drawCircle(Brush.radialGradient(listOf(He.AccentSoft.copy(alpha = 0.35f), Color.Transparent), Offset(c.x + r * (0.3f * swirl - 0.15f), c.y + r * 0.3f), r * 0.8f), r, c)
    drawCircle(Brush.radialGradient(listOf(Color.Transparent, He.AccentSoft.copy(alpha = 0.45f)), c, r), r, c)
    drawOval(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.85f), Color.Transparent), Offset(c.x - r * 0.32f, c.y - r * 0.42f), r * 0.32f),
        Offset(c.x - r * 0.62f, c.y - r * 0.66f), Size(r * 0.6f, r * 0.45f))
}

/** Four rounded white bars, the Helium voice mark. Idle bars hold the logo silhouette. */
private fun DrawScope.drawBars(levels: List<Float>, active: Boolean, working: Boolean, t: Float) {
    val r = min(size.width, size.height) / 2f * 0.66f
    val w = r * 0.13f
    val gap = r * 0.11f
    val total = w * 4 + gap * 3
    val idle = floatArrayOf(0.42f, 0.78f, 1f, 0.6f)
    for (i in 0 until 4) {
        val h = when {
            active -> r * (0.22f + 0.85f * max(levels.getOrElse(i) { 0f }, 0.08f))
            working -> r * (0.3f + 0.35f * (sin(t * 6f + i * 0.9f) * 0.5f + 0.5f))
            else -> r * 0.8f * idle[i]
        }.coerceAtMost(r * 1.05f)
        val x = center.x - total / 2 + i * (w + gap)
        drawRoundRect(Color.White.copy(alpha = 0.96f), Offset(x, center.y - h / 2), Size(w, h), CornerRadius(w / 2, w / 2))
    }
}

internal fun orbWave(i: Int, t: Float): Float = (sin(t * 2f * PI.toFloat() + i) * 0.5f + 0.5f)

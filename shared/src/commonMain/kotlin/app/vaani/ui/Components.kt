package app.vaani.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.vaani.core.DictationState
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun Card(modifier: Modifier = Modifier, padding: Dp = 20.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, LocalExtra.current.line, shape)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(padding),
        content = content,
    )
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (subtitle != null) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
        }
    }
}

@Composable
fun PageHeader(title: String, subtitle: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = LocalExtra.current.muted)
        }
        trailing()
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun AccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.height(44.dp), shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 18.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, LocalExtra.current.line),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun LinkButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
}

/** Keycap chips used to show shortcuts, e.g. [Ctrl] [Shift] [Space]. */
@Composable
fun KeyCaps(label: String, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        label.split(" + ").forEach { k ->
            Box(
                Modifier.clip(RoundedCornerShape(7.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, LocalExtra.current.line, RoundedCornerShape(7.dp)).padding(horizontal = 9.dp, vertical = 4.dp),
            ) { Text(k, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)) }
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        Modifier.clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (selected) MaterialTheme.colorScheme.secondary else LocalExtra.current.line, shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    ) { Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface) }
}

/** Selectable option card used for modes and tones. */
@Composable
fun OptionCard(title: String, body: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, example: String? = null) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier.clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else LocalExtra.current.line, shape)
            .clickable(onClick = onClick).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = LocalExtra.current.muted)
        if (example != null) {
            Spacer(Modifier.height(10.dp))
            Text(example, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(10.dp).fillMaxWidth())
        }
    }
}

/** Animated waveform bars. Driven by live mic level while listening, gentle shimmer while working. */
@Composable
fun Waveform(level: Float, active: Boolean, color: Color, modifier: Modifier = Modifier, bars: Int = 18) {
    val history = remember { mutableStateListOf<Float>().apply { repeat(bars) { add(0f) } } }
    LaunchedEffect(level, active) {
        history.removeAt(0)
        history.add(if (active) level else 0f)
    }
    val t = rememberInfiniteTransition()
    val phase by t.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart))
    Canvas(modifier) {
        val gap = size.width / (bars * 2f)
        val w = gap
        for (i in 0 until bars) {
            val base = if (active) history[i] else (0.18f + 0.12f * sin((phase * 2 * PI + i * 0.5)).toFloat())
            val h = (size.height * (0.12f + 0.88f * base.coerceIn(0f, 1f))).coerceAtLeast(w)
            val x = i * gap * 2 + gap / 2
            drawRoundRect(color, Offset(x, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2, w / 2))
        }
    }
}

/** The floating pill that shows dictation state. Shared by the desktop overlay and the Android bubble. */
@Composable
fun DictationPill(state: DictationState, modifier: Modifier = Modifier, hint: String? = null) {
    val extra = LocalExtra.current
    val accent = MaterialTheme.colorScheme.primary
    Surface(modifier, shape = RoundedCornerShape(999.dp), color = extra.pill, shadowElevation = 10.dp) {
        AnimatedContent(targetState = pillKey(state), transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(120)) }) { _ ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                when (state) {
                    is DictationState.Listening -> {
                        val pulse = rememberInfiniteTransition()
                        val a by pulse.animateFloat(0.45f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse))
                        Box(Modifier.size(9.dp).clip(CircleShape).background(accent.copy(alpha = a)))
                        Spacer(Modifier.width(10.dp))
                        Waveform(state.level, true, extra.pillText, Modifier.width(92.dp).height(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(if (state.command) "Command" else if (state.handsFree) "Hands-free" else "Listening",
                            color = extra.pillText.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                    }
                    is DictationState.Working -> {
                        Waveform(0f, false, accent, Modifier.width(64.dp).height(18.dp), bars = 12)
                        Spacer(Modifier.width(10.dp))
                        Text(state.stage + "…", color = extra.pillText, style = MaterialTheme.typography.labelMedium)
                    }
                    is DictationState.Done -> {
                        Icon(Icons.Rounded.Check, null, tint = extra.success, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(state.note ?: "${app.vaani.core.countWords(state.text)} words", color = extra.pillText,
                            style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    is DictationState.Failed -> {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(state.message, color = extra.pillText, style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(260.dp))
                    }
                    DictationState.Empty -> Text("Didn't catch that", color = extra.pillText.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
                    DictationState.Idle -> {
                        Waveform(0f, false, extra.pillText.copy(alpha = 0.5f), Modifier.width(40.dp).height(12.dp), bars = 7)
                        if (hint != null) {
                            Spacer(Modifier.width(8.dp))
                            Text(hint, color = extra.pillText.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

private fun pillKey(s: DictationState): String = when (s) {
    is DictationState.Listening -> "l"; is DictationState.Working -> "w" + s.stage; is DictationState.Done -> "d"
    is DictationState.Failed -> "f"; DictationState.Empty -> "e"; DictationState.Idle -> "i"
}

@Composable
fun StatusDot(ok: Boolean) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(if (ok) LocalExtra.current.success else MaterialTheme.colorScheme.error))
}

@Composable
fun animatedProgress(target: Float): Float = animateFloatAsState(target, tween(400)).value

package app.vaani.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.vaani.core.DictationState
import app.vaani.core.VoiceIntent

val CardShape = RoundedCornerShape(28.dp)
val PillShape = RoundedCornerShape(999.dp)

// ------------------------------------------------------------------ depth & motion

/** Springy press: the element sinks a little under your finger, then bounces back. */
fun Modifier.pressSpring(source: MutableInteractionSource, amount: Float = 0.965f): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val reduce = LocalExtra.current.reduceMotion
    val s by animateFloatAsState(if (pressed && !reduce) amount else 1f, spring(dampingRatio = 0.5f, stiffness = 600f))
    graphicsLayer { scaleX = s; scaleY = s }
}

/**
 * Pointer-follow tilt: the card leans toward the cursor (desktop hover) or the finger (touch),
 * like a physical tile. Max [degrees] in each axis; springs back flat on exit.
 */
fun Modifier.tilt3d(degrees: Float = 5f): Modifier = composed {
    if (LocalExtra.current.reduceMotion) return@composed this
    var target by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val rx by animateFloatAsState(target.y, spring(dampingRatio = 0.7f, stiffness = 180f))
    val ry by animateFloatAsState(target.x, spring(dampingRatio = 0.7f, stiffness = 180f))
    this
        .pointerInput(Unit) {
            size = this.size
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val p = e.changes.firstOrNull() ?: continue
                    target = when (e.type) {
                        PointerEventType.Exit, PointerEventType.Release -> Offset.Zero
                        else -> {
                            val w = this.size.width.coerceAtLeast(1); val h = this.size.height.coerceAtLeast(1)
                            val nx = (p.position.x / w - 0.5f).coerceIn(-0.5f, 0.5f) * 2f
                            val ny = (p.position.y / h - 0.5f).coerceIn(-0.5f, 0.5f) * 2f
                            Offset(nx * degrees, -ny * degrees)
                        }
                    }
                }
            }
        }
        .graphicsLayer {
            rotationX = rx
            rotationY = ry
            cameraDistance = 14f * density
        }
}

/** Soft blue light bleeding out from behind a shape. */
fun Modifier.glow(color: Color = He.Accent, radius: Dp = 18.dp, alpha: Float = 0.45f, corner: Dp = 999.dp): Modifier = drawBehind {
    val r = radius.toPx()
    val steps = 6
    for (i in steps downTo 1) {
        val f = i / steps.toFloat()
        val grow = r * f
        val cr = (corner.toPx() + grow).coerceAtMost((size.minDimension / 2f) + grow)
        drawRoundRect(color.copy(alpha = alpha * (1f - f) * 0.35f), Offset(-grow, -grow + r * 0.25f), Size(size.width + grow * 2, size.height + grow * 2), CornerRadius(cr, cr))
    }
}

/** App backdrop: near-black with a faint blue aurora from the top. */
fun Modifier.heliumBackdrop(): Modifier = background(He.Bg).drawBehind {
    drawRect(Brush.radialGradient(listOf(He.Accent.copy(alpha = 0.16f), Color.Transparent), Offset(size.width * 0.5f, -size.height * 0.05f), size.maxDimension * 0.6f))
    drawRect(Brush.radialGradient(listOf(He.AccentDeep.copy(alpha = 0.10f), Color.Transparent), Offset(size.width * 1.05f, size.height * 0.95f), size.maxDimension * 0.5f))
}

// ------------------------------------------------------------------ surfaces

/** Glass card: 28dp corners, hairline border, a top sheen. Tappable cards tilt and spring. */
@Composable
fun Card(modifier: Modifier = Modifier, padding: Dp = 22.dp, onClick: (() -> Unit)? = null, selected: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    val base = modifier
        .then(if (onClick != null) Modifier.tilt3d(3f).pressSpring(src, 0.98f) else Modifier)
        .then(if (selected) Modifier.glow(He.Accent, 16.dp, 0.5f, 28.dp) else Modifier)
        .clip(CardShape)
        .background(Brush.verticalGradient(listOf(He.Raised, He.Surface)))
        .border(1.dp, if (selected) He.Accent.copy(alpha = 0.9f) else He.Line, CardShape)
        .then(if (onClick != null) Modifier.clickable(src, null, onClick = onClick) else Modifier)
    Column(base.drawBehind {
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.04f), Color.Transparent), 0f, size.height * 0.35f))
    }.padding(padding), content = content)
}

/** Headline where one word is lit in accent blue: AccentHeadline("How it *works*"). */
@Composable
fun AccentHeadline(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.headlineLarge, align: TextAlign = TextAlign.Start) {
    val parts = text.split('*')
    val annotated = buildAnnotatedString {
        parts.forEachIndexed { i, p ->
            if (i % 2 == 1) withStyle(SpanStyle(color = He.AccentHi)) { append(p) } else append(p)
        }
    }
    Text(annotated, modifier, style = style, color = He.Text, textAlign = align)
}

@Composable
fun SectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = He.Text)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = He.Muted)
        }
    }
}

@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color = He.AccentSoft) {
    Row(modifier.clip(PillShape).background(He.Accent.copy(alpha = 0.12f)).border(1.dp, He.Accent.copy(alpha = 0.25f), PillShape).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color)
    }
}

@Composable
fun PageHeader(title: String, subtitle: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            AccentHeadline(title, style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = He.Muted)
        }
        trailing()
    }
}

// ------------------------------------------------------------------ buttons

@Composable
private fun PillButton(
    text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, icon: ImageVector?,
    background: Brush, border: Color?, content: Color, glowColor: Color?, height: Dp = 48.dp,
) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val a = if (enabled) 1f else 0.4f
    Row(
        modifier
            .heightIn(min = height)
            .pressSpring(src)
            .then(if (glowColor != null && enabled) Modifier.glow(glowColor, if (hovered) 22.dp else 16.dp, if (hovered) 0.75f else 0.55f) else Modifier)
            .graphicsLayer { alpha = a }
            .clip(PillShape)
            .background(background)
            .then(if (border != null) Modifier.border(1.dp, border, PillShape) else Modifier)
            .drawBehind {
                // glossy top highlight
                drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (glowColor != null) 0.22f else 0.06f), Color.Transparent), 0f, size.height * 0.55f),
                    cornerRadius = CornerRadius(size.height / 2, size.height / 2))
            }
            .hoverable(src)
            .clickable(src, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = content); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = content, maxLines = 1)
    }
}

/** The main call to action: glossy electric-blue pill with a glow. */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) =
    PillButton(text, onClick, modifier, enabled, icon, Brush.verticalGradient(listOf(He.AccentHi, He.Accent, Color(0xFF2456E8))), He.AccentSoft.copy(alpha = 0.35f), Color.White, He.Accent, 52.dp)

/** Bright white pill for the secondary hero action. */
@Composable
fun AccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null) =
    PillButton(text, onClick, modifier, enabled, icon, Brush.verticalGradient(listOf(Color.White, Color(0xFFDCE3F0))), null, He.Bg, null)

@Composable
fun GhostButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true) =
    PillButton(text, onClick, modifier, enabled, icon, Brush.verticalGradient(listOf(He.Raised2, He.Raised)), He.LineStrong, He.Text, null, 44.dp)

@Composable
fun LinkButton(text: String, onClick: () -> Unit) {
    Text(text, Modifier.clip(PillShape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge, color = He.AccentHi)
}

@Composable
fun IconPill(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = He.Muted) {
    val src = remember { MutableInteractionSource() }
    Box(modifier.size(36.dp).pressSpring(src, 0.9f).clip(CircleShape).clickable(src, null, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(18.dp), tint = tint)
    }
}

// ------------------------------------------------------------------ inputs

@Composable
fun KeyCaps(label: String, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        label.split(" + ").forEach { k ->
            Text(k, Modifier
                .clip(RoundedCornerShape(9.dp))
                .background(Brush.verticalGradient(listOf(He.Raised2, He.Surface)))
                .border(1.dp, He.LineStrong, RoundedCornerShape(9.dp))
                .drawBehind { drawRect(He.Bg.copy(alpha = 0.6f), Offset(0f, size.height - 2.dp.toPx()), Size(size.width, 2.dp.toPx())) }
                .padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelLarge, color = He.Text)
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Text(text, Modifier
        .pressSpring(src, 0.94f)
        .clip(PillShape)
        .background(if (selected) He.Accent.copy(alpha = 0.18f) else He.Raised)
        .border(1.dp, if (selected) He.Accent else He.Line, PillShape)
        .clickable(src, null, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 8.dp),
        style = MaterialTheme.typography.labelLarge, color = if (selected) He.AccentSoft else He.Text)
}

@Composable
fun OptionCard(title: String, body: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, example: String? = null) {
    Card(modifier, padding = 18.dp, onClick = onClick, selected = selected) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = He.Text, modifier = Modifier.weight(1f))
            Box(Modifier.size(20.dp).clip(CircleShape).background(if (selected) He.Accent else Color.Transparent).border(1.5.dp, if (selected) He.Accent else He.LineStrong, CircleShape),
                contentAlignment = Alignment.Center) {
                if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(13.dp), tint = Color.White)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodySmall, color = He.Muted)
        if (example != null) {
            Spacer(Modifier.height(10.dp))
            Text(example, Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(He.Bg.copy(alpha = 0.6f)).padding(12.dp),
                style = MaterialTheme.typography.bodySmall, color = He.Text)
        }
    }
}

@Composable
fun HeTextField(
    value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, label: String? = null, placeholder: String? = null,
    singleLine: Boolean = true, minHeight: Dp = 0.dp, leading: ImageVector? = null, visual: VisualTransformation = VisualTransformation.None,
    supporting: String? = null, keyboard: KeyboardOptions = KeyboardOptions.Default,
) {
    OutlinedTextField(
        value, onChange, modifier.heightIn(min = minHeight), singleLine = singleLine, shape = RoundedCornerShape(18.dp),
        label = label?.let { { Text(it) } }, placeholder = placeholder?.let { { Text(it, color = He.Faint) } },
        leadingIcon = leading?.let { { Icon(it, null, tint = He.Muted) } }, visualTransformation = visual,
        supportingText = supporting?.let { { Text(it, color = He.Warn) } }, keyboardOptions = keyboard,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = He.Accent, unfocusedBorderColor = He.Line, focusedContainerColor = He.Bg.copy(alpha = 0.5f),
            unfocusedContainerColor = He.Bg.copy(alpha = 0.35f), cursorColor = He.AccentHi, focusedLabelColor = He.AccentSoft, unfocusedLabelColor = He.Muted,
            focusedTextColor = He.Text, unfocusedTextColor = He.Text,
        ),
    )
}

@Composable
fun HeSwitch(value: Boolean, onChange: (Boolean) -> Unit) {
    Switch(value, onChange, colors = SwitchDefaults.colors(
        checkedThumbColor = Color.White, checkedTrackColor = He.Accent, checkedBorderColor = He.Accent,
        uncheckedThumbColor = He.Muted, uncheckedTrackColor = He.Raised2, uncheckedBorderColor = He.LineStrong,
    ))
}

@Composable
fun ToggleRow(title: String, body: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onChange(!value) }.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = He.Text)
            Text(body, style = MaterialTheme.typography.bodySmall, color = He.Muted)
        }
        Spacer(Modifier.width(12.dp))
        HeSwitch(value, onChange)
    }
}

@Composable
fun SliderRow(title: String, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onDone: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row {
            Text(title, style = MaterialTheme.typography.titleSmall, color = He.Text, modifier = Modifier.weight(1f))
            Text(valueLabel, style = MaterialTheme.typography.labelLarge, color = He.AccentSoft)
        }
        Slider(value, onChange, valueRange = range, onValueChangeFinished = onDone, colors = SliderDefaults.colors(
            thumbColor = Color.White, activeTrackColor = He.Accent, inactiveTrackColor = He.Raised2,
        ))
    }
}

// ------------------------------------------------------------------ voice visuals

@Composable
fun Waveform(level: Float, active: Boolean, color: Color, modifier: Modifier = Modifier, bars: Int = 18) {
    val history = remember { mutableStateListOf<Float>().apply { repeat(bars) { add(0f) } } }
    LaunchedEffect(level, active) {
        if (active) { history.removeAt(0); history.add(level.coerceIn(0f, 1f)) }
    }
    Canvas(modifier) {
        val gap = size.width / (bars * 2f)
        val w = gap
        history.forEachIndexed { i, v ->
            val h = (if (active) 0.12f + v * 0.88f else 0.14f + 0.1f * ((i * 7) % 5) / 5f) * size.height
            drawRoundRect(color.copy(alpha = if (active) 0.55f + v * 0.45f else 0.45f), Offset(i * (w + gap) + gap / 2, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2, w / 2))
        }
    }
}

/** Desktop overlay pill: a mini orb, live waveform and a status line on dark glass. */
@Composable
fun DictationPill(state: DictationState, modifier: Modifier = Modifier, hint: String? = null) {
    val shape = PillShape
    Row(
        modifier
            .glow(He.Accent, 14.dp, if (state is DictationState.Listening) 0.6f else 0.3f)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xF01A1E27), Color(0xF00B0D12))))
            .border(1.dp, He.LineStrong, shape)
            .padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val listening = state as? DictationState.Listening
        HeliumOrb(Modifier.size(34.dp), level = listening?.level ?: 0f, active = listening != null, working = state is DictationState.Working, bars = true)
        Spacer(Modifier.width(10.dp))
        AnimatedContent(pillKey(state), transitionSpec = { (fadeIn(tween(160)) + scaleIn(initialScale = 0.96f)) togetherWith fadeOut(tween(120)) }) { _ ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                when (state) {
                    is DictationState.Listening -> {
                        Waveform(state.level, true, He.AccentSoft, Modifier.width(70.dp).height(20.dp), bars = 14)
                        Spacer(Modifier.width(10.dp))
                        Text(when (state.intent) {
                            VoiceIntent.Command -> "Say the edit"; VoiceIntent.Assistant -> "Ask Helium"; VoiceIntent.Translate -> "Translating"
                            else -> hint ?: if (state.handsFree) "Hands-free" else "Listening"
                        }, style = MaterialTheme.typography.labelLarge, color = He.Text)
                    }
                    is DictationState.Working -> Text(state.stage + "…", style = MaterialTheme.typography.labelLarge, color = He.Text)
                    is DictationState.Done -> {
                        Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = He.Success)
                        Spacer(Modifier.width(6.dp))
                        Text(state.note ?: "${app.vaani.core.countWords(state.text)} words", style = MaterialTheme.typography.labelLarge, color = He.Text,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 300.dp))
                    }
                    is DictationState.Failed -> {
                        Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(16.dp), tint = He.Danger)
                        Spacer(Modifier.width(6.dp))
                        Text(state.message, style = MaterialTheme.typography.labelLarge, color = He.Text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 320.dp))
                    }
                    DictationState.Empty -> Text("Didn't catch that", style = MaterialTheme.typography.labelLarge, color = He.Muted)
                    DictationState.Idle -> Text("Ready", style = MaterialTheme.typography.labelLarge, color = He.Muted)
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
fun StatusDot(ok: Boolean, color: Color? = null) {
    val c = color ?: if (ok) He.Success else He.Danger
    Box(Modifier.size(8.dp).glow(c, 6.dp, 0.8f).clip(CircleShape).background(c))
}

@Composable
fun animatedProgress(target: Float): Float = animateFloatAsState(target, tween(400)).value

@Composable
fun ProvideContent(color: Color, content: @Composable () -> Unit) = CompositionLocalProvider(LocalContentColor provides color, content = content)


package app.vaani.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ShaderBrush
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

private val effect: RuntimeEffect? by lazy { runCatching { RuntimeEffect.makeForShader(ORB_SHADER) }.getOrNull() }

actual class OrbShader actual constructor() {
    actual fun brush(width: Float, height: Float, time: Float, level: Float, active: Float): Brush? {
        val e = effect ?: return null
        val b = RuntimeShaderBuilder(e)
        b.uniform("iRes", width, height)
        b.uniform("iTime", time)
        b.uniform("iLevel", level)
        b.uniform("iActive", active)
        return ShaderBrush(b.makeShader())
    }
}

package app.vaani.ui

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ShaderBrush

actual class OrbShader actual constructor() {
    private val shader: Any? = if (Build.VERSION.SDK_INT >= 33) runCatching { RuntimeShader(ORB_SHADER) }.getOrNull() else null

    actual fun brush(width: Float, height: Float, time: Float, level: Float, active: Float): Brush? {
        if (Build.VERSION.SDK_INT < 33) return null
        val s = shader as? RuntimeShader ?: return null
        s.setFloatUniform("iRes", width, height)
        s.setFloatUniform("iTime", time)
        s.setFloatUniform("iLevel", level)
        s.setFloatUniform("iActive", active)
        return ShaderBrush(s)
    }
}

package app.vaani.android

import android.content.ClipData
import android.content.ClipDescription
import android.os.Build
import android.os.PersistableBundle

/** Plain-text clip flagged as sensitive so Android 13+ hides it from clipboard previews. */
internal fun sensitiveClip(text: String): ClipData = ClipData.newPlainText("Helium", text).apply {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
    }
}

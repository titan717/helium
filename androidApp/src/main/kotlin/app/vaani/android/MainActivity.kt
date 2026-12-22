package app.vaani.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import app.vaani.ui.HeliumApp
import app.vaani.ui.Tab

class MainActivity : ComponentActivity() {
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = (application as VaaniApplication)
        val startTab = intent.getStringExtra("tab")?.let { requested ->
            Tab.entries.firstOrNull { it.name.equals(requested, ignoreCase = true) }
        } ?: Tab.Home
        app.platform.attach(this) { perm -> permissionLauncher.launch(perm) }
        setContent { Box(Modifier.fillMaxSize().safeDrawingPadding()) { HeliumApp(app.controller, startTab) } }
    }

    override fun onResume() {
        super.onResume()
        // A microphone foreground service may only start while Helium is in the foreground.
        val app = application as VaaniApplication
        if (app.controller.repo.settings.value.onboarded) app.platform.ensureBubble()
    }

    override fun onDestroy() {
        (application as VaaniApplication).platform.detach(this)
        super.onDestroy()
    }
}

package app.vaani.android

import android.app.Application
import app.vaani.core.DictationEngine
import app.vaani.core.GroqClient
import app.vaani.core.Repository
import app.vaani.core.vaaniDefaults
import app.vaani.platform.AndroidCues
import app.vaani.platform.AndroidFileStore
import app.vaani.platform.AndroidRecorder
import app.vaani.platform.AndroidSecretStore
import app.vaani.ui.AppController
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class VaaniApplication : Application() {
    lateinit var controller: AppController
        private set
    lateinit var platform: AndroidPlatformUi
        private set
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        instance = this
        val repo = Repository(AndroidFileStore(this), AndroidSecretStore(this), System::currentTimeMillis)
        val http = HttpClient(OkHttp) { vaaniDefaults() }
        val groq = GroqClient(http, repo::apiKey)
        val engine = DictationEngine(repo, groq, { AndroidRecorder() }, scope, System::currentTimeMillis, AndroidCues::play)
        // Per-app styles: the app that owns the focused field, falling back to nothing.
        engine.appResolver = { VaaniAccessibilityService.focus.value?.packageName }
        platform = AndroidPlatformUi(this, repo)
        controller = AppController(repo, groq, engine, platform)
    }

    companion object {
        lateinit var instance: VaaniApplication
            private set
    }
}

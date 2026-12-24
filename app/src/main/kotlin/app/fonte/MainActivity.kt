package app.fonte

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.fonte.source.Links
import app.fonte.ui.DonatePrompt
import app.fonte.ui.nav.AppNav
import app.fonte.ui.nav.Navigator
import app.fonte.ui.nav.Route
import app.fonte.ui.theme.FonteTheme
import app.fonte.work.Notifier
import kotlinx.coroutines.launch

/** The only activity. Starts the system install prompts while it is visible. */
class MainActivity : ComponentActivity() {
    private val nav: Navigator by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        keepSplashUntilReady()
        if (savedInstanceState == null) take(intent)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.installer.confirmations.collect { runCatching { startActivity(it) } }
            }
        }
        setContent {
            // Other apps' floating windows stay visible unless the user turns the protection on (Settings.allowOverlays).
            // The loaded settings replace the default before the first frame: the splash screen is held until then.
            val data by app.store.state.collectAsStateWithLifecycle()
            val hideOverlays = !data.settings.allowOverlays
            LaunchedEffect(hideOverlays) { window.setHideOverlayWindows(hideOverlays) }
            FonteTheme {
                Surface(Modifier.fillMaxSize()) {
                    AppNav(nav)
                    DonatePrompt()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    override fun onStart() {
        super.onStart()
        app.onForeground()
    }

    override fun onStop() {
        super.onStop()
        app.onBackground()
    }

    /**
     * A link shared from another app (a browser) opens the add sheet. Only the text is read. A tap on an "Updated"
     * notification opens the page of that app: only through the alias, because this activity is exported.
     */
    private fun take(intent: Intent?) {
        if (intent?.component?.className == Notifier.OPEN_APP) {
            val id = intent.getStringExtra(Notifier.EXTRA_APP) ?: return
            nav.home()
            nav.go(Route.Detail(id))
            return
        }
        if (intent?.action != Intent.ACTION_SEND) return
        // A CharSequence: some apps share styled text, which is no String.
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.take(2048)?.toString() ?: return
        nav.home()
        nav.sharedLink = Links.firstUrl(text) ?: text.trim()
    }

    /** Holds the system splash screen until the list is read, so that no empty list flashes. */
    private fun keepSplashUntilReady() {
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!app.ready.value) return false
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }
}

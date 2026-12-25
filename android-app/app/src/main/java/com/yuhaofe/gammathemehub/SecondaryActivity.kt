package com.yuhaofe.gammathemehub

import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.yuhaofe.gammathemehub.ui.GammaThemeHubTheme
import com.yuhaofe.gammathemehub.ui.SecondaryScreenRouter
import java.lang.ref.WeakReference

/**
 * Full-featured interactive Jetpack Compose Activity hosted on the second physical Android Display.
 * Shares [GammaThemeHubApp.store] in-process with [MainActivity], so BOTH screens support full
 * touch input, scrolling, WebView, keyboard, and instantaneous zero-restart top/bottom screen swapping.
 */
class SecondaryActivity : ComponentActivity() {
    private val store by lazy { (application as GammaThemeHubApp).store }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        activeRef = WeakReference(this)
        activeDisplayId = currentDisplayId()

        setContent {
            GammaThemeHubTheme {
                val uiState by store.state.collectAsState()
                SecondaryScreenRouter(
                    store = store,
                    state = uiState,
                    activityDisplayId = currentDisplayId(),
                    onOpenStorageSettings = { store.openStoragePermissionSettings(this) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        activeRef = WeakReference(this)
        activeDisplayId = currentDisplayId()
        store.setSecondaryAttached(true)
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing) {
            store.setSecondaryAttached(false)
        }
    }

    override fun onDestroy() {
        if (activeRef.get() === this) {
            activeRef = WeakReference(null)
            activeDisplayId = -1
        }
        store.setSecondaryAttached(false)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun currentDisplayId(): Int {
        return if (Build.VERSION.SDK_INT >= 30) {
            display?.displayId ?: Display.DEFAULT_DISPLAY
        } else {
            windowManager.defaultDisplay?.displayId ?: Display.DEFAULT_DISPLAY
        }
    }

    companion object {
        @Volatile
        private var activeRef: WeakReference<SecondaryActivity> = WeakReference(null)

        @Volatile
        private var activeDisplayId: Int = -1

        fun isRunningOnDisplay(displayId: Int): Boolean {
            val act = activeRef.get() ?: return false
            return !act.isFinishing && !act.isDestroyed && activeDisplayId == displayId
        }

        fun finishIfRunning() {
            val act = activeRef.get() ?: return
            if (!act.isFinishing && !act.isDestroyed) {
                act.runOnUiThread { act.finish() }
            }
        }
    }
}

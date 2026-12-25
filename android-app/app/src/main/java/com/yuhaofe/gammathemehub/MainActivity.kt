package com.yuhaofe.gammathemehub

import android.app.ActivityOptions
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.yuhaofe.gammathemehub.model.LayoutModePreference
import com.yuhaofe.gammathemehub.ui.GammaThemeHubTheme
import com.yuhaofe.gammathemehub.ui.MainScreenRouter

class MainActivity : ComponentActivity() {
    private val store by lazy { (application as GammaThemeHubApp).store }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store.initIfNeeded()

        setContent {
            GammaThemeHubTheme {
                val uiState by store.state.collectAsState()

                // Launch or dismiss SecondaryActivity automatically when a 2nd physical display is present.
                LaunchedEffect(
                    uiState.displayTopology.hasSecondaryDisplay,
                    uiState.displayTopology.secondaryDisplayId,
                    uiState.settings.layoutMode,
                ) {
                    syncSecondaryActivity(
                        hasSecondary = uiState.displayTopology.hasSecondaryDisplay,
                        secondaryDisplayId = uiState.displayTopology.secondaryDisplayId,
                        layoutMode = uiState.settings.layoutMode,
                    )
                }

                MainScreenRouter(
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
        store.refreshStorageInfo()
        store.refreshDisplayTopology(currentDisplayId())
        val s = store.state.value
        syncSecondaryActivity(
            hasSecondary = s.displayTopology.hasSecondaryDisplay,
            secondaryDisplayId = s.displayTopology.secondaryDisplayId,
            layoutMode = s.settings.layoutMode,
        )
    }

    override fun onDestroy() {
        if (isFinishing) {
            SecondaryActivity.finishIfRunning()
        }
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

    private fun syncSecondaryActivity(
        hasSecondary: Boolean,
        secondaryDisplayId: Int,
        layoutMode: LayoutModePreference,
    ) {
        val wantSecondary = hasSecondary && secondaryDisplayId >= 0 && layoutMode == LayoutModePreference.AUTO
        if (!wantSecondary) {
            SecondaryActivity.finishIfRunning()
            return
        }
        if (SecondaryActivity.isRunningOnDisplay(secondaryDisplayId)) {
            return
        }
        runCatching {
            val intent = Intent(this, SecondaryActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            }
            val opts = ActivityOptions.makeBasic().setLaunchDisplayId(secondaryDisplayId)
            startActivity(intent, opts.toBundle())
        }
    }
}

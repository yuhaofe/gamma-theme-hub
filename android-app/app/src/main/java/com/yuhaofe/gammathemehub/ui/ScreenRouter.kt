package com.yuhaofe.gammathemehub.ui

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuhaofe.gammathemehub.model.AppTab
import com.yuhaofe.gammathemehub.model.ResolvedDisplayMode
import com.yuhaofe.gammathemehub.state.ThemeHubStore
import com.yuhaofe.gammathemehub.state.ThemeHubUiState

private fun handleHandheldKeyEvent(
    nativeKeyCode: Int,
    state: ThemeHubUiState,
    store: ThemeHubStore,
    isDualScreen: Boolean,
): Boolean {
    return when (nativeKeyCode) {
        AndroidKeyEvent.KEYCODE_BUTTON_X -> {
            store.toggleSwapScreens()
            true
        }
        AndroidKeyEvent.KEYCODE_BUTTON_L1 -> {
            if (state.activeTab == AppTab.BROWSE) {
                store.cycleRegion(-1)
                true
            } else {
                false
            }
        }
        AndroidKeyEvent.KEYCODE_BUTTON_R1 -> {
            if (state.activeTab == AppTab.BROWSE) {
                store.cycleRegion(1)
                true
            } else {
                false
            }
        }
        AndroidKeyEvent.KEYCODE_DPAD_UP -> {
            if (isDualScreen && state.webViewTarget == null && state.conflictPrompt == null && state.activeTab != AppTab.SETTINGS) {
                store.moveFocus(-1)
                true
            } else {
                false
            }
        }
        AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
            if (isDualScreen && state.webViewTarget == null && state.conflictPrompt == null && state.activeTab != AppTab.SETTINGS) {
                store.moveFocus(1)
                true
            } else {
                false
            }
        }
        AndroidKeyEvent.KEYCODE_BUTTON_A -> {
            if (isDualScreen && state.webViewTarget == null && state.conflictPrompt == null && state.activeTab == AppTab.BROWSE) {
                state.focusedBrowseTheme?.let {
                    store.openWebViewDownload(it)
                    return true
                }
            }
            false
        }
        AndroidKeyEvent.KEYCODE_BUTTON_B, AndroidKeyEvent.KEYCODE_BACK -> {
            when {
                state.conflictPrompt != null -> {
                    store.confirmConflictResolution("cancel")
                    true
                }
                state.webViewTarget != null -> {
                    store.closeWebViewDownload()
                    true
                }
                state.selectedSingleTheme != null -> {
                    store.closeSingleDetail()
                    true
                }
                else -> false
            }
        }
        else -> false
    }
}

@Composable
fun MainScreenRouter(
    store: ThemeHubStore,
    state: ThemeHubUiState,
    activityDisplayId: Int,
    onOpenStorageSettings: () -> Unit,
) {
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(HubColors.Zinc950)
            .systemBarsPadding()
    ) {
        val winW = with(density) { maxWidth.roundToPx() }
        val winH = with(density) { maxHeight.roundToPx() }
        val mode = state.resolveDisplayMode(winW, winH)
        val swapped = state.settings.swapScreens
        val isDual = mode != ResolvedDisplayMode.SINGLE

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        handleHandheldKeyEvent(
                            keyEvent.nativeKeyEvent.keyCode,
                            state,
                            store,
                            isDual,
                        )
                    } else {
                        false
                    }
                }
        ) {
            when (mode) {
                ResolvedDisplayMode.DUAL_HARDWARE -> {
                    // Two physical displays active (MainActivity + SecondaryActivity):
                    // Default (!swapped): MainActivity (typically top Display 0) shows PreviewPane;
                    // Swapped: MainActivity shows ControlPane. Instant zero-restart swap!
                    if (swapped) {
                        ControlPane(
                            store = store,
                            state = state,
                            isDualScreen = true,
                            roleLabel = "主物理屏 #$activityDisplayId · 触控操作",
                            onOpenStorageSettings = onOpenStorageSettings,
                        )
                    } else {
                        PreviewPane(
                            store = store,
                            state = state,
                            roleLabel = "主物理屏 #$activityDisplayId · 预览展示",
                            oppositeSideName = "另一块屏幕",
                            showToastOverlay = false,
                        )
                    }
                }

                ResolvedDisplayMode.DUAL_STACK -> {
                    // Single tall DualStack window split 50/50 with configurable hinge gap
                    val gapDp = state.settings.screenGapDp.coerceAtLeast(0)
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (swapped) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                ControlPane(
                                    store = store,
                                    state = state,
                                    isDualScreen = true,
                                    roleLabel = "上屏 · 触控操作",
                                    onOpenStorageSettings = onOpenStorageSettings,
                                )
                            }
                            HingeDivider(gapDp)
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                PreviewPane(
                                    store = store,
                                    state = state,
                                    roleLabel = "下屏 · 预览展示",
                                    oppositeSideName = "上屏",
                                    showToastOverlay = false,
                                )
                            }
                        } else {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                PreviewPane(
                                    store = store,
                                    state = state,
                                    roleLabel = "上屏 · 预览展示",
                                    oppositeSideName = "下屏",
                                    showToastOverlay = false,
                                )
                            }
                            HingeDivider(gapDp)
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                ControlPane(
                                    store = store,
                                    state = state,
                                    isDualScreen = true,
                                    roleLabel = "下屏 · 触控操作",
                                    onOpenStorageSettings = onOpenStorageSettings,
                                )
                            }
                        }
                    }
                }

                ResolvedDisplayMode.SINGLE -> {
                    if (state.selectedSingleTheme != null) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            DetailContent(
                                store = store,
                                state = state,
                                modifier = Modifier.fillMaxSize(),
                            )
                            WebViewDownloadOverlay(store = store, state = state)
                            ConflictDialogOverlay(store = store, state = state)
                        }
                    } else {
                        ControlPane(
                            store = store,
                            state = state,
                            isDualScreen = false,
                            roleLabel = "单屏模式",
                            onOpenStorageSettings = onOpenStorageSettings,
                        )
                    }
                }
            }

            ToastOverlay(
                message = state.toastMessage,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 68.dp),
            )
        }
    }
}

@Composable
fun SecondaryScreenRouter(
    store: ThemeHubStore,
    state: ThemeHubUiState,
    activityDisplayId: Int,
    onOpenStorageSettings: () -> Unit,
) {
    val swapped = state.settings.swapScreens

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HubColors.Zinc950)
            .systemBarsPadding()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown) {
                    handleHandheldKeyEvent(
                        keyEvent.nativeKeyEvent.keyCode,
                        state,
                        store,
                        isDualScreen = true,
                    )
                } else {
                    false
                }
            }
    ) {
        // Opposite role of MainActivity in DUAL_HARDWARE mode:
        // Default (!swapped): SecondaryActivity (typically bottom touch screen) shows ControlPane;
        // Swapped: SecondaryActivity shows PreviewPane. Both screens are 100% touchable!
        if (swapped) {
            PreviewPane(
                store = store,
                state = state,
                roleLabel = "副物理屏 #$activityDisplayId · 预览展示",
                oppositeSideName = "主屏",
                showToastOverlay = true,
            )
        } else {
            ControlPane(
                store = store,
                state = state,
                isDualScreen = true,
                roleLabel = "副物理屏 #$activityDisplayId · 触控操作",
                onOpenStorageSettings = onOpenStorageSettings,
            )
        }
    }
}

@Composable
private fun HingeDivider(gapDp: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height((gapDp.coerceAtLeast(2)).dp)
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .align(Alignment.TopCenter)
                .background(HubColors.Zinc800)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .align(Alignment.BottomCenter)
                .background(HubColors.Zinc800)
        )
    }
}

@Composable
fun ToastOverlay(message: String?, modifier: Modifier = Modifier) {
    if (message == null) return
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = HubColors.Zinc900.copy(alpha = 0.96f),
        border = androidx.compose.foundation.BorderStroke(1.dp, HubColors.Zinc700),
        shadowElevation = 6.dp,
    ) {
        Text(
            text = message,
            color = HubColors.Zinc100,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}

package com.example.videocompare.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.example.videocompare.feature.compare.ComparisonDisplayMode
import com.example.videocompare.feature.compare.WorkspaceToolbar
import com.example.videocompare.feature.compare.FreezeBar
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class UiLayoutTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun toolbarSmoke() {
        composeRule.setContent {
            MaterialTheme {
                Column {
                    WorkspaceToolbar(
                        vertical = false,
                        displayMode = ComparisonDisplayMode.SPLIT,
                        onDisplayModeChange = {},
                        isPlaying = false,
                        onPlayPause = {},
                        allSourcesAsync = false,
                        onScopeChange = {},
                        onSyncRestore = {},
                        audioVolumePercent = 80,
                        onAudioVolumeChange = {},
                        isMuted = false,
                        onMuteChange = {},
                        brightness = 0.5f,
                        onBrightnessChange = {},
                        onToggleScreenOrientation = {},
                        hScroll = rememberScrollState(),
                        vScroll = rememberScrollState(),
                        onOpenControl = {},
                        onOpenInspect = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h640dp")
    fun toolbarNarrowSmoke() {
        composeRule.setContent {
            MaterialTheme {
                Column {
                    WorkspaceToolbar(
                        vertical = false,
                        displayMode = ComparisonDisplayMode.SPLIT,
                        onDisplayModeChange = {},
                        isPlaying = false,
                        onPlayPause = {},
                        allSourcesAsync = false,
                        onScopeChange = {},
                        onSyncRestore = {},
                        audioVolumePercent = 80,
                        onAudioVolumeChange = {},
                        isMuted = false,
                        onMuteChange = {},
                        brightness = 0.5f,
                        onBrightnessChange = {},
                        onToggleScreenOrientation = {},
                        hScroll = rememberScrollState(),
                        vScroll = rememberScrollState(),
                        onOpenControl = {},
                        onOpenInspect = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/toolbar-narrow.png")
    }

    @Test
    fun freezeBarSmoke() {
        composeRule.setContent {
            MaterialTheme {
                Spacer(Modifier.height(8.dp))
                FreezeBar(positionMs = 12345678, routeCount = 4)
            }
        }
        composeRule.onRoot().captureRoboImage("build/roborazzi/freezebar.png")
    }
}

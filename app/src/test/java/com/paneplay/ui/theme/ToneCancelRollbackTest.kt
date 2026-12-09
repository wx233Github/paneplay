package com.paneplay.ui.theme

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.paneplay.settings.SettingsPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 「色调」弹窗的**取消 / 完成语义**行为门（A 档：涉时序，且界面态与 prefs 两处必须同步）。
 *
 * 判据直接来自需求（2026-12-09 定案）：
 *  · 取消 = **撤销本次调整**：回到进入弹窗时的色，界面与 prefs 都要回去（不是只回界面）。
 *  · 完成 = **保留当前色**：把编辑结果写进 prefs。
 *  · 拖动期间会节流落盘，所以「取消」不能只改内存态 —— 那条路径只有真跑一遍才看得见。
 *
 * 为什么必须在行为层测：源码扫描只能看到 `onCommit(entryCustomSeed)` 这行存在，
 * 证不了「点了取消之后 prefs 真的回到旧值」；反过来，只断言回调收到什么，
 * 又证不了宿主把值写进了 prefs。这里用**真实 `SettingsPreferences`** 当宿主，
 * 断言落在「prefs 里存的是什么」与「重新打开弹窗时色值框显示什么」上。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ToneCancelRollbackTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var prefs: SettingsPreferences

    /** 宿主持有的自定义色（= 界面当前生效的色），与 prefs 同步。 */
    private var customSeed by mutableStateOf<Int?>(null)
    private var showEditor by mutableStateOf(false)

    /** 进入弹窗时的色：取消必须回到它。 */
    private val entryArgb = 0x336699

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val raw = ctx.getSharedPreferences("tone_cancel_rollback", Context.MODE_PRIVATE)
        raw.edit().clear().commit()
        prefs = SettingsPreferences(raw)
        prefs.setCustomSeed(entryArgb)
        customSeed = entryArgb
        showEditor = false
    }

    private fun renderHost() {
        composeRule.setContent {
            PanePlayTheme(toneSeed = ToneSeed.PURPLE) {
                Column {
                    Text("打开色调", Modifier.clickable { showEditor = true })
                    if (showEditor) {
                        ToneEditorDialog(
                            toneSeed = ToneSeed.PURPLE,
                            customSeed = customSeed,
                            // 生产接线：预览只改内存态，落盘才写 prefs
                            onCustomSeedPreview = { customSeed = it },
                            onCustomSeedChange = {
                                customSeed = it
                                prefs.setCustomSeed(it)
                            },
                            tonePalette = emptyList(),
                            onTonePaletteChange = {},
                            isDark = false,
                            colorStyle = ColorStyle.DEFAULT,
                            colorSpecVersion = ColorSpecVersion.DEFAULT,
                            onDismiss = { showEditor = false },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun openEditor() {
        composeRule.onNodeWithText("打开色调").performClick()
        composeRule.waitForIdle()
    }

    /** 色值框里的原文（`#RRGGBB`）。 */
    private fun hexFieldText(): String {
        val node = composeRule.onNodeWithContentDescription("预览色").fetchSemanticsNode()
        return node.config.getOrNull(SemanticsProperties.EditableText)?.text
            ?: node.config[SemanticsProperties.Text].joinToString("")
    }

    /** 手改色值：一次改动同时改掉 hue/sat/val 三个分量（需求里「改动 hue/sat/val」的最短等价路径）。 */
    private fun typeHex(value: String) {
        composeRule.onNodeWithContentDescription("预览色").performTextReplacement(value)
        composeRule.waitForIdle()
    }

    @Test
    fun cancelRestoresBothPrefsAndUiToTheEntryColour() {
        renderHost()
        openEditor()
        assertEquals("进入弹窗时应显示进入时的色值", "#336699", hexFieldText())

        typeHex("00FF00")
        // 输入框保留用户原文（补 "#" 只在失焦/回车时发生），生效看宿主拿到的色值
        assertEquals("手改合法色值应立即生效到界面", 0x00FF00, customSeed ?: -1)

        composeRule.onNodeWithText("取消").performClick()
        composeRule.waitForIdle()

        assertFalse("点取消后弹窗必须关闭", showEditor)
        assertEquals("取消必须把 prefs 写回进入弹窗时的色", entryArgb, prefs.customSeed() ?: -1)
        assertEquals("取消必须把界面（宿主态）也回滚到进入弹窗时的色", entryArgb, customSeed ?: -1)

        // 界面态不只看宿主变量：重新打开，色值框必须显示进入时的色
        openEditor()
        assertEquals("重新打开弹窗后色值框必须回到进入时的色", "#336699", hexFieldText())
    }

    @Test
    fun confirmKeepsTheEditedColour() {
        renderHost()
        openEditor()
        assertEquals("#336699", hexFieldText())

        typeHex("00FF00")
        composeRule.onNodeWithText("完成").performClick()
        composeRule.waitForIdle()

        assertFalse("点完成后弹窗必须关闭", showEditor)
        assertEquals("完成必须把新色写进 prefs", 0x00FF00, prefs.customSeed() ?: -1)
        assertEquals("完成必须保留新色到宿主态", 0x00FF00, customSeed ?: -1)

        openEditor()
        assertEquals("重新打开弹窗后色值框必须显示新色", "#00FF00", hexFieldText())
    }
}

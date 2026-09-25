package com.guanlan.compare.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

/**
 * 莫奈取色（跟随系统壁纸）。
 *
 * **为什么是「取壁纸主色当种子」而不是直接用 material3 的 `dynamicLightColorScheme`**：
 * 直接把原生 `ColorScheme` 拿来用，「色彩风格」与「色彩空间」两项参数会**全部失效**
 * （那两项是 material-kolor 生成函数的入参），用户点了没反应——本项目明令控件必须有真实效果。
 * 取壁纸主色当**种子**后仍走 [colorSchemeFor] 生成，于是职责清晰：
 * 莫奈定**种子**、色彩风格定**算法**、色彩空间定**规范**，三者**同时生效**。
 * ⚠ 参考实现里两种用法都有：NeriPlayer 直接端上 `dynamicLightColorScheme`（风格/空间随之失效），
 * FolkPatch 与本项目一样只借一个种子色再自行生成（三项共存）。🚫 不要改成前者。
 * ⚠ 「莫奈开启时色彩风格置灰」是**已被取消**的旧限制（用户实测报「开启莫奈取色时色彩风格用不了」）。
 */

/** 系统壁纸取色是否可用：Monet 由 Android 12（API 31）引入，本项目 `minSdk = 29`。 */
fun monetSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * 系统壁纸的主色 → 种子色。**API < 31 返回 null**（Monet 由 Android 12 引入），
 * 调用方据此把「动态取色」开关置为不可用，🚫 不要让它抛异常。
 */
fun monetSeedColor(context: Context, dark: Boolean): Color? =
    if (!monetSupported()) {
        null
    } else {
        // 取的是**系统生成后的主色**（已是 Color），🚫 不要再包一层 Color(...)——那会走 Int 构造。
        if (dark) dynamicDarkColorScheme(context).primary else dynamicLightColorScheme(context).primary
    }

/**
 * 组合期缓存：壁纸取色要读系统资源，🚫 不要每帧重组都重取。
 * key 是 `context` + `dark`（明暗切换时系统壁纸的主色本身也不同）。
 */
@Composable
fun rememberMonetSeedColor(context: Context, dark: Boolean): Color? =
    remember(context, dark) { monetSeedColor(context, dark) }

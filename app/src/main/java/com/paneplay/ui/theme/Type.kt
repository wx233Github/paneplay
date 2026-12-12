package com.paneplay.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * M3 类型角色（对齐静态原型 md3-prototype 的 type 层级）。
 *
 * **本文件是字重的唯一真源**：页面里不要写 `fontWeight = ...`，也不要 `style.copy(fontWeight=...)`。
 * 需要强调就换角色（`titleSmall` = 14sp/Medium，专给「行内强调文本与等宽数值」用）。
 * 就地覆盖会绕过这里、并让同一语义在不同页面各成一个字重——本项目实测出现过
 * 「卡片标题」5 种组合、「顶栏标题」2 种、「弹窗标题」2 种。
 */
val AppTypography = Typography(
    // 2026-12-07：字重体系改为 Next Player 的 M3 中性观感——标题不再 Bold、正文常规、
    // 各角色补 letterSpacing。层级靠字号/字距而非粗体（用户要求「字体/字重参考 Next Player」）。
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Normal),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Normal),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.15.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.5.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.25.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.4.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.5.sp),
)

/**
 * 列表行标题：16sp / Medium —— 对齐 Only Player（miuix `BasicComponent` 标题 = headline1
 * 16sp + Medium）。全项目「列表行标题」只用这一处定义，禁止就地 copy(fontWeight)。
 */
val ListRowTitleTextStyle = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)

/** 列表行副标题：14sp / Normal —— 对齐 Only Player（miuix summary = body2 14sp 常规）。 */
val ListRowSubtitleTextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal)

/**
 * 副标题「紧凑」档（[com.paneplay.feature.home.LibrarySubtitleStyle.COMPACT]）：13sp / Normal。
 *
 * 与标题（16sp Medium）拉开一档靠**字号 + 颜色**同时生效（颜色见调用点的 `outline`）。
 * **临时定义**：两版 A/B 定稿后，没被选中的那一档连同本样式一起删。
 */
val ListRowSubtitleCompactTextStyle = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal)

/** 副标题「分组」档第一行（技术参数：分辨率 / 帧率）：14sp / Medium，比第二行更实。 */
val ListRowSubtitleTechTextStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)

/** 副标题「分组」档第二行（文件信息：大小 / 日期 / 路径）：13sp / Normal，更浅。 */
val ListRowSubtitleFileTextStyle = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal)

/**
 * 面板玻璃档下、卡上文字的**光晕（halo）**。见 [withTextHalo]。
 *
 * ## 为什么用光晕而不是加实卡面
 * WCAG 官方正是这条机制（Technique **G17**）：「if the background or the letters vary in
 * relative luminance … **provide a halo around the text** that provides the necessary
 * contrast ratio」。本项目卡下是**任意视频帧 + 半透明卡面**，正是这条技术描述的情形。
 *
 * ## 为什么必须配 `surfaceContainerLowest` 这个色
 * 光晕是**画在文字背后的一层实色**，它自己就成了文字的底色 ⇒ 可读性由「前景色 × 光晕色」
 * 决定，**与卡面透明度、视频内容完全无关**。于是玻璃感（卡面可以很透）与可读性（由光晕保证）
 * 不再是同一个旋钮，原先「两者在纯叠色方案下无解」的矛盾就此解开。
 *
 * 取 `surfaceContainerLowest` 而非硬编码黑/白：它由主题生成器给出，浅色主题近白、深色主题近黑，
 * **自动跟随色调与明暗**；而 `onSurface` 对它的对比度本就是主题的既有硬约束
 * （`ThemeContrastTest` 已守）。
 *
 * 光晕不是描边：`TextStyle.shadow` 画的是**偏移模糊副本**，故 radius 给足才盖得住文字边缘。
 * 门 `PanelGlassHaloTest` 用真实合成像素断言「文字像素与光晕色的对比度达标」。
 */
internal const val PanelTextHaloAlpha = 0.75f

/**
 * 给整套 typography 的每个角色挂上 [halo] 光晕。
 *
 * ## 为什么在 typography 这一层做（而不是包一层自己的 Text）
 * 面板里的文字**全部显式传了 `color`**（`onSurfaceVariant` / `primary` / `onPrimaryContainer` …），
 * 且显式传了 `style = MaterialTheme.typography.X`。两条更省的路径都因此不通：
 * - `LocalContentColor` / `LocalTextStyle`：只影响**没显式传**的情形，本项目一个都不占；
 * - 包一层 `HaloText`：要改遍面板里每一处 Text，漏一处就漏一处（且以后新增还会漏）。
 *
 * `MaterialTheme.typography` 是**唯一被所有文字读取的公共入口**，在它上面挂一次即可全覆盖；
 * `ProvideTextStyle` 对「显式传 style」无效，但改 `LocalTypography` 是——这是两者的关键差别。
 *
 * 只覆盖**面板子树**，不改全局 `AppTypography`：其余页面的文字不该带光晕。
 */
internal fun Typography.withTextHalo(
    halo: Color,
    radius: TextUnit = PanelTextHaloRadius,
): Typography = with(this) {
    copy(
        titleLarge = titleLarge.haloed(halo, radius),
        headlineSmall = headlineSmall.haloed(halo, radius),
        titleMedium = titleMedium.haloed(halo, radius),
        titleSmall = titleSmall.haloed(halo, radius),
        bodyLarge = bodyLarge.haloed(halo, radius),
        bodyMedium = bodyMedium.haloed(halo, radius),
        bodySmall = bodySmall.haloed(halo, radius),
        labelLarge = labelLarge.haloed(halo, radius),
        labelMedium = labelMedium.haloed(halo, radius),
        labelSmall = labelSmall.haloed(halo, radius),
    )
}

/** 光晕的模糊半径。见 [withTextHalo]。取 3sp：足以盖住字缘，又不糊成描边。 */
internal val PanelTextHaloRadius = 3.sp

private fun TextStyle.haloed(halo: Color, radius: TextUnit): TextStyle =
    copy(shadow = Shadow(color = halo, offset = Offset.Zero, blurRadius = radius.value))

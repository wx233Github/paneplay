package com.example.videocompare.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * M3 类型角色（对齐静态原型 md3-prototype 的 type 层级）。
 *
 * ⚠ **本文件是字重的唯一真源**：页面里不要写 `fontWeight = ...`，也不要 `style.copy(fontWeight=...)`。
 * 需要强调就换角色（`titleSmall` = 14sp/Medium，专给「行内强调文本与等宽数值」用）。
 * 就地覆盖会绕过这里、并让同一语义在不同页面各成一个字重——本项目实测出现过
 * 「卡片标题」5 种组合、「顶栏标题」2 种、「弹窗标题」2 种。
 */
val AppTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    // 弹窗标题：M3 的 `DialogTokens.HeadlineFont` 指向 headlineSmall，不定义的话 8 个
    // AlertDialog 全部落到 M3 默认的 24sp/**Regular**，与全项目 Bold 标题体系脱节
    // （曾有人因此在某一处就地补 Bold，造出「24/Bold 孤例」）。这里与 titleLarge 同族字重。
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
    // 14sp 的强调位（M3 原生角色，此前全项目一次没用）：行内强调文本、等宽数值用
    // titleSmall 而不是给 bodyMedium 打 Bold —— 后者会把整段正文语义抬高
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

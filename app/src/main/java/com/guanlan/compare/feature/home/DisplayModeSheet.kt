package com.guanlan.compare.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.guanlan.compare.media.library.VideoSort
import com.guanlan.compare.media.library.VideoSortField
import com.guanlan.compare.ui.glass.BottomPanel
import com.guanlan.compare.ui.theme.ChoiceBlockGroup
import com.guanlan.compare.ui.theme.ScrollFadeBox

/**
 * 「显示方式」面板：浏览模式 / 两套布局 / 排序（字段 × 方向）/ 行内显示项。
 *
 * ## 为什么是**即时生效**（没有「确定/取消」）
 * 参考实现是草稿式（改了要点确定），我们这里每个选项点下去就落盘并重排。取向与本页其它开关一致
 * （顶栏溢出里的两个开关也是点了即生效），少一个「取消后状态回滚」的坑。
 *
 * ## 为什么用 `ChoiceBlock` 而不是 `ChoicePill`
 * 选项直接坐在**弹出窗体面**上（`ModalBottomSheet` = `surfaceContainerLowest`），
 * `ChoicePill` 的未选中底片 `surfaceContainerHighest` 与窗体只差几个百分点亮度，成排看像灰印子。
 * `ChoiceBlock` 的底片与窗体同色，靠选中填色区分 —— 这正是它存在的理由。
 *
 * ## 为什么每组都套 `ScrollFadeBox`
 * 「显示内容」8 项在 320dp 上必然放不下。横向滚动必须配左右边缘渐隐（本仓 `ScrollFadeBox`
 * 是唯一实现），且组内必须 `distribute = false` —— 无限宽约束下 `weight` 恒为 0，选项会缩成细条。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DisplayModeSheet(
    state: LibraryUiState,
    callbacks: LibraryCallbacks,
    onDismiss: () -> Unit,
) {
        BottomPanel(
        title = "显示方式",
        onDismiss = onDismiss,
        // ⚠ 不再写死高度：写死时"内容全显示完了、下面那截空白还能滚"（用户报障）。
        // 改成自适应 + 上限（屏高 72%）：装得下贴着内容收、装不下才滚。
        maxHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.72f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {

            DisplayChoiceSection("浏览模式") {
                LibraryContentMode.entries.forEach { mode ->
                    ChoiceBlock(
                        label = mode.label,
                        selected = state.contentMode == mode,
                        onClick = { callbacks.onContentModeChange(mode) },
                    )
                }
            }

            // 布局**两套**（参考实现的快捷设置就是分开的）：文件夹与视频各存各的键，
            // 合成一个就没法表达「文件夹用列表、视频用网格」。
            DisplayChoiceSection("布局") {
                // 树形目录带缩进与展开箭头，网格铺不下这一层级 → 树形下**禁用**网格（只置灰不隐藏），
                // 实际渲染一律走列表（`resolvedViewMode`）。切回平铺/文件夹后用户原来的网格选择还在。
                val treeMode = state.contentMode == LibraryContentMode.FOLDER_TREE
                LibraryViewMode.entries.forEach { mode ->
                    ChoiceBlock(
                        label = mode.label,
                        selected = state.viewMode == mode,
                        // 合并成一条「布局」（照 only_player）：视频与文件夹**共用同一个设置**，
                        // 点一次两处一起变（用户要求：不要拆成两行各管一处）。
                        onClick = {
                            callbacks.onViewModeChange(mode)
                            callbacks.onFolderViewModeChange(mode)
                        },
                        enabled = !(treeMode && mode == LibraryViewMode.GRID),
                    )
                }
            }

            

            DisplayChoiceSection("排序") {
                VideoSortField.entries.forEach { field ->
                    ChoiceBlock(
                        label = field.label,
                        selected = state.sort.field == field,
                        onClick = { callbacks.onSortChange(state.sort.copy(field = field)) },
                    )
                }
            }

            // 方向标签**跟着字段变**（「时长」写 A-Z/Z-A 读不通），故这里动态取。
            DisplayChoiceSection("方向") {
                listOf(true, false).forEach { ascending ->
                    ChoiceBlock(
                        label = state.sort.field.directionLabel(ascending),
                        selected = state.sort.ascending == ascending,
                        onClick = { callbacks.onSortChange(VideoSort(state.sort.field, ascending)) },
                    )
                }
            }

            // 「显示内容」照参考改成**标签块**：每行最多 3 个、自动换行，**不做横向滚动**
            //（用户要求；原来的横滚在 320dp 上要滑才能看全 8 项）。
            DisplayChipSection("显示内容") {
                LibraryDisplayField.entries.forEach { field ->
                    DisplayFieldChip(
                        label = field.label,
                        selected = field in state.displayFields,
                        onClick = { callbacks.onDisplayFieldsChange(toggleDisplayField(state, field)) },
                        // ⚠ 不给 weight：均分会让「视频标题」这类长标签被省略号截掉（用户报「标签不能缩略」）。
                        // 标签按内容宽排，每行最多 3 个，排不下就换行。
                    )
                }
            }
        }
    
    }
}

/** 勾/去勾一项。空集合是**合法状态**（全关），不要悄悄补回默认。 */
private fun toggleDisplayField(
    state: LibraryUiState,
    field: LibraryDisplayField,
): Set<LibraryDisplayField> =
    if (field in state.displayFields) state.displayFields - field else state.displayFields + field

/**
 * 一组「标题 + 一行选项」，选项**均分铺满**整行。
 *
 * ⚠ 两个口径（都是用户 2026-10 报障后的定论）：
 * 1. **不许左对齐、右边留空**：两项就该各占一半 —— 所以 `distribute = true`；
 * 2. `distribute = true` 要求容器**不是横向无限约束**，因此这里**不能**再套 `ScrollFadeBox`
 *    （无限宽下 `weight` 恒为 0，选项会缩成细条）。
 * 需要换行而不是均分的组（现在的「显示内容」）走 [DisplayChipSection]。
 */
@Composable
private fun DisplayChoiceSection(
    title: String,
    content: @Composable com.guanlan.compare.ui.theme.ChoiceBlockGroupScope.() -> Unit,
) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(
            title,
            // 14sp：照参考的 `subtitle` 字号（原来是 bodyLarge 16sp，观感偏大、显得松）
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChoiceBlockGroup(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            distribute = true,
            itemMinWidth = 72.dp,
            // 只有这个面板用 40dp：更紧凑（照参考的观感），其它页面保持默认 44dp
            itemMinHeight = 40.dp,
            content = content,
        )
    }
}

/**
 * 「显示内容」的标签块：**实心块，没有描边**。
 *
 * 为什么不用 M3 `FilterChip`：它未选中态默认画一圈描边 ✗（用户报「未选择态不要线条边框」），
 * 而且选中态只是淡填充、不显眼 ✗（用户报「选择态看着不明显」）。这里照参考的字段区做法：
 * 未选中 = 纯底色块（无描边）、选中 = primary 实心 + onPrimary 文字。
 */
@Composable
private fun DisplayFieldChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(MaterialTheme.shapes.small)
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 「显示内容」那类**标签块**：每行最多 3 个、自动换行，**不滚动**（照参考的字段区）。 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DisplayChipSection(
    title: String,
    content: @Composable androidx.compose.foundation.layout.FlowRowScope.() -> Unit,
) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(
            title,
            // 14sp：照参考的 `subtitle` 字号（原来是 bodyLarge 16sp，观感偏大、显得松）
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            // 不写死每行几个（用户要求自适应）：按标签实际宽度能放几个放几个
            content = content,
        )
    }
}

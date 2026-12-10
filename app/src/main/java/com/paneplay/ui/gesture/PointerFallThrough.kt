package com.paneplay.ui.gesture

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * 让**这块区域成为指针事件的命中点**，挡住同一父容器里位于下层的兄弟节点。
 *
 * 为什么需要它：文件夹模式与收藏页下钻都刻意让**两层同时在场**（总览在底、内容叠在上面按进度
 * 位移）—— 写成 if/else 互斥的话，退场那一发里被清掉的那层会立刻消失，观感是「内容先没了、
 * 总览才回来」。但两层同时在场意味着：上层没有可点子节点的地方（标题行右侧、列表下方的空白），
 * 点子会**穿到下层**，命中那里恰好存在的文件夹行，于是「点标题却进了别的文件夹」
 * （2026-10 真机图一 → 图二；下层是 `LibraryFolderRow` 的 onClick）。
 *
 * **做法：只挂一个 pointerInput，一个事件都不消费。** Compose 的指针分发对同一父容器里的
 * 兄弟节点只交给其中一个（命中上层就不会再交给下层），所以「挂上观察者」本身就拦住了穿透；
 * 而不消费任何事件，上层自己的行、胶囊、列表滚动全部照常。
 *
 * **不要改回「吃掉未消费的事件」**：Compose 1.13 起 `clickable` 的点击确认晚于 Main 遍，
 * 祖先在这条链上把 DOWN 或 UP 消费掉，都会让子节点的点击整体失效（升级 ui 1.13 时实测：
 * 设置页所有行点不动，`SettingsDialogLayoutTest` 成片红）。行为门见 `PointerFallThroughTest`。
 */
internal fun Modifier.blockPointerFallThrough(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent()
        }
    }
}

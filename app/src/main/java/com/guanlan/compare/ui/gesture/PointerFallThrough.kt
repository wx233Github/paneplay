package com.guanlan.compare.ui.gesture

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * 吃掉**子节点没有消费**的指针事件，阻止它穿给同一父容器里位于下层的兄弟节点。
 *
 * 为什么需要它：文件夹模式与收藏页下钻都刻意让**两层同时在场**（总览在底、内容叠在上面按进度
 * 位移）—— 写成 if/else 互斥的话，退场那一发里被清掉的那层会立刻消失，观感是「内容先没了、
 * 总览才回来」。但两层同时在场意味着：上层没有可点子节点的地方（标题行右侧、列表下方的空白），
 * 点子会**穿到下层**，命中那里恰好存在的文件夹行，于是「点标题却进了别的文件夹」
 * （2026-10 真机图一 → 图二；下层是 `LibraryFolderRow` 的 onClick）。
 *
 * 为什么不用「把下层交互关掉」：那样要记住下一次开关，且下层的滚动、长按等入口会各自漏一处；
 * 在这一个位置拦住，覆盖该层**所有**未被消费的指针事件，是一处收口。
 *
 * 为什么不用 `Modifier.clickable {}`：那只能吃掉点击，拖拽与长按仍会穿下去。
 *
 * 事件次序：Compose 的 `Main` 遍是**子节点先于父节点**，所以这里读到 `isConsumed` 时，
 * 子节点该处理的已经处理完了 —— 只吃「没人要的」，不会影响列表滚动、行点击与返回键。
 */
internal fun Modifier.blockPointerFallThrough(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent().changes.forEach { change ->
                if (!change.isConsumed) change.consume()
            }
        }
    }
}

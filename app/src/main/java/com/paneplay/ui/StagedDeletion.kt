package com.paneplay.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * 「删除 → 窗口 → 撤销/落地」的唯一实现。
 *
 * 原先五处（循环/标记/视频/会话/整卡清空）各写一套：暂存集合 + 计时协程 + 撤销 + 计数，
 * 键的选择还分 `identityHashCode`、序号、id 三套。本类只持有**状态与语义**，
 * 「怎么真删、删完通知谁」由调用方在窗口到点时自己做（adapter）。
 *
 * 不变式：`pending` 只是暂存，**窗口内绝不改数据**；`drain()` 取出即清空，
 * 因此「撤销」只需 `drop`/`clear`，不需要回滚任何已落盘的东西。
 */
class StagedDeletion<K : Any>(
    /**
     * 按**对象身份**（`===`）判等，而不是 `equals`。
     *
     * 循环与标记都是 data class：同参数的两条值相等但确实是两条，用 `equals` 做键会把它们
     * 合成一条（删一条、另一条跟着消失）。视频走序号、会话走 id，本身就是唯一值，用默认的 `equals`。
     */
    val byIdentity: Boolean = false,
) {
    internal class IdentityKey<T : Any>(
        val value: T
    ) {
        override fun equals(other: Any?): Boolean = other is IdentityKey<*> && other.value === value

        override fun hashCode(): Int = System.identityHashCode(value)
    }

    private var raw by mutableStateOf<Set<Any>>(emptySet())

    internal fun keyOf(item: K): Any = if (byIdentity) IdentityKey(item) else item

    @Suppress("UNCHECKED_CAST")
    private fun itemOf(key: Any): K = if (key is IdentityKey<*>) key.value as K else key as K

    val pending: Set<K> get() = raw.mapTo(LinkedHashSet()) { itemOf(it) }

    /** 每次 stage 自增：给「已删除 N 个」这类提示做换场动画用。 */
    var token by mutableStateOf(0L)
        private set

    val count: Int get() = raw.size

    operator fun contains(item: K): Boolean = keyOf(item) in raw

    /** 入暂存；已在暂存则返回 false（重复点击不该重置窗口）。 */
    fun stage(item: K): Boolean {
        val key = keyOf(item)
        if (key in raw) return false
        raw = raw + key
        token++
        return true
    }

    /** 撤销单条：离开 pending → 对应协程的键变化 → 不再落地。 */
    fun drop(item: K) {
        raw = raw - keyOf(item)
    }

    /** 撤销整批。 */
    fun clear() {
        raw = emptySet()
    }

    /** 窗口走满时取走全部待删项（并清空），调用方据此真删。 */
    fun drain(): Set<K> = pending.also { raw = emptySet() }
}

/**
 * 每条各自计一个窗口（视频删除、循环删除、标记删除）。
 *
 * 用 `key(item)` 而不是 `key(identityHashCode(item))`：Compose 的 `key` 接受任意对象，
 * 内部按 `equals` 比较，与原先手写 `identityHashCode` 的意图一致（同内容两条不撞键，
 * 因为调用方传的就是**对象实例**）。撤销一条 → 它离开 `pending` → 该 `key` 消失 → 协程取消。
 */
@Composable
fun <K : Any> StagedDeletionPerItemEffect(
    staged: StagedDeletion<K>,
    windowMs: Long,
    onItemElapsed: (K) -> Unit,
) {
    staged.pending.forEach { item ->
        key(staged.keyOf(item)) {
            LaunchedEffect(item) {
                delay(windowMs)
                // 双保险：即便某次重组没来得及摘掉协程，也不重复落地（commit 本身也幂等）
                if (item in staged.pending) onItemElapsed(item)
            }
        }
    }
}

/**
 * 整批一个窗口（会话删除、整卡清空）。
 *
 * 键取「有无暂存」的布尔量：窗口从第一次 stage 开始算，连删多个只倒一次计时；
 * 撤销整批后键变 false，协程取消。
 */
@Composable
fun <K : Any> StagedDeletionBatchEffect(
    staged: StagedDeletion<K>,
    windowMs: Long,
    onBatchElapsed: () -> Unit,
) {
    LaunchedEffect(staged.pending.isNotEmpty()) {
        if (staged.pending.isEmpty()) return@LaunchedEffect
        delay(windowMs)
        onBatchElapsed()
    }
}

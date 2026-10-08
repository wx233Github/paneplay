package com.guanlan.compare.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页面目的地判据门（纯函数）。
 *
 * 为什么这个两行属性值得单独锁：它替代的是原先散在 6 处的 `appDestination != PROJECTS`，
 * 而新增 [AppDestination.PLAYER] 之后那个写法会**把播放页也算进比较工作台** ——
 * 于是「该不该组合 `CompareScreen`」判真，两套视频表面去绑同一个窗口。
 * 编译不会报错（都是 `if` 比较、没有穷尽 `when`），所以只能靠门。
 */
class AppDestinationTest {

    @Test
    fun onlyCompareAndInspectAreTheCompareWorkbench() {
        assertTrue("工作区属于比较工作台", AppDestination.COMPARE.isCompareWorkbench)
        assertTrue("检查页用的是工作区那批播放器与表面，必须同判据", AppDestination.INSPECT.isCompareWorkbench)
        assertFalse(
            "常驻首页不是工作台（它就是底层那一页）",
            AppDestination.PROJECTS.isCompareWorkbench,
        )
        assertFalse(
            "单视频播放页**不是**工作台：它自己建播放器与表面，与工作区互斥。" +
                "把它算进来会让 CompareScreen 与播放页同时组合、两套表面绑同一个窗口",
            AppDestination.PLAYER.isCompareWorkbench,
        )
    }

    @Test
    fun onlyProjectsIsNotAnOverlayPage() {
        assertFalse("首页本身就是底层页", AppDestination.PROJECTS.isOverlayPage)
        assertTrue("工作区覆盖在首页之上", AppDestination.COMPARE.isOverlayPage)
        assertTrue("检查页覆盖在首页之上", AppDestination.INSPECT.isOverlayPage)
        assertTrue("播放页覆盖在首页之上", AppDestination.PLAYER.isOverlayPage)
    }
}

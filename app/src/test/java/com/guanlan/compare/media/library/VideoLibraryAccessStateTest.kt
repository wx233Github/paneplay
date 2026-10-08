package com.guanlan.compare.media.library

import android.Manifest
import android.os.Build
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读视频权限的**三态**判定门（纯函数，注入 `isGranted` 与 `sdkInt`）。
 *
 * 为什么单独锁：Android 14+ 的「部分授权」是一条**只在真机上才会出现**的路径 ——
 * 用户在弹窗里选「选择照片和视频…」后 `READ_MEDIA_VIDEO` 不算已授权，但 MediaStore
 * 照常返回被选中的那些视频。只按两态判的后果是首页误报「需要授予权限」，
 * 用户看到「明明给了权限却什么都没有」。
 */
class VideoLibraryAccessStateTest {

    private val full34 = VideoLibraryQuery.fullPermission(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private val full33 = VideoLibraryQuery.fullPermission(Build.VERSION_CODES.TIRAMISU)
    private val full29 = VideoLibraryQuery.fullPermission(Build.VERSION_CODES.Q)

    @Test
    fun fullPermissionSplitsByApiLevel() {
        assertEquals(
            "33+（TIRAMISU）起是细分的 READ_MEDIA_VIDEO",
            Manifest.permission.READ_MEDIA_VIDEO,
            full33,
        )
        assertEquals("34 上同样是细分权限", Manifest.permission.READ_MEDIA_VIDEO, full34)
        assertEquals(
            "29~32 只有旧的 READ_EXTERNAL_STORAGE（manifest 里带 maxSdkVersion=32）",
            Manifest.permission.READ_EXTERNAL_STORAGE,
            full29,
        )
    }

    @Test
    fun grantedFullPermissionIsFullRegardlessOfApiLevel() {
        for (sdk in listOf(29, 33, 34, 36)) {
            assertEquals(
                "全量权限已授就是 FULL（sdk=$sdk）",
                VideoLibraryQuery.MediaAccess.FULL,
                VideoLibraryQuery.accessState({ it == VideoLibraryQuery.fullPermission(sdk) }, sdk),
            )
        }
    }

    @Test
    fun onlyPartialPermissionOn34IsPartialNotNone() {
        val partialOnly = { p: String -> p == Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED }
        assertEquals(
            "34+ 只授了「选中的那些」→ PARTIAL。判成 NONE 就是「给了权限却只看到授权引导」",
            VideoLibraryQuery.MediaAccess.PARTIAL,
            VideoLibraryQuery.accessState(partialOnly, Build.VERSION_CODES.UPSIDE_DOWN_CAKE),
        )
        assertEquals(
            "33 及以下没有部分授权这回事：只授了那条权限仍然是 NONE（该权限在那些版本上无意义）",
            VideoLibraryQuery.MediaAccess.NONE,
            VideoLibraryQuery.accessState(partialOnly, Build.VERSION_CODES.TIRAMISU),
        )
    }

    @Test
    fun nothingGrantedIsNone() {
        assertEquals(
            "一条都没授就是 NONE（列表位置显示授权引导）",
            VideoLibraryQuery.MediaAccess.NONE,
            VideoLibraryQuery.accessState({ false }, Build.VERSION_CODES.UPSIDE_DOWN_CAKE),
        )
    }

    @Test
    fun requestedPermissionsIncludePartialAccessOnlyOn34Plus() {
        assertArrayEquals(
            "34+ 必须**同时**申请部分授权那条：只申请全量时系统弹窗不会给出「选择照片和视频…」，" +
                "这条路径压根不会出现",
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED),
            VideoLibraryQuery.readPermissions(Build.VERSION_CODES.UPSIDE_DOWN_CAKE),
        )
        assertArrayEquals(
            "33 上只申请细分全量权限",
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO),
            VideoLibraryQuery.readPermissions(Build.VERSION_CODES.TIRAMISU),
        )
        val legacy = VideoLibraryQuery.readPermissions(Build.VERSION_CODES.Q)
        assertArrayEquals(
            "29~32 只申请旧的 READ_EXTERNAL_STORAGE",
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
            legacy,
        )
        assertTrue("申请列表不得为空", legacy.isNotEmpty())
    }
}

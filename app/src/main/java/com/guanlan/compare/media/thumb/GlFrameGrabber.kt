package com.guanlan.compare.media.thumb

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.view.Surface
import com.guanlan.compare.diagnostics.CrashBreadcrumb
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicReference

/** GPU 抓帧任一环节不可用。由调用方收成「无缩略图」，**绝不允许上抛崩 app**。 */
internal class GlUnavailableException(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * 用**图形通路**抓一帧视频：`SurfaceTexture` → 外部纹理 → 离屏 FBO → `glReadPixels`。
 *
 * ## 为什么不再用 `ImageReader`（五轮真机实证后的结论）
 *
 * CPU 读平面这条路对本机的杜比视界流是死的，且**两条分支都崩在 CPU 侧**：
 * - 配 `YCBCR_P010`：`getPlanes()` 能过（`isPossiblyYUV(P010) == false`，绕开了厂商的
 *   `lockAsyncYCbCr`），但读平面数据时 SIGSEGV；
 * - 配 `YUV_420_888`：`isPossiblyYUV(0x7fa30c09)` 落 `default: return true`，于是**去调厂商
 *   对私有 10bit 格式的 `lockAsyncYCbCr`** → `getPlanes()` 当场 SIGSEGV（2026-09-23 13:52
 *   真机面包屑：`thumb:cvt step=6` 之后再无 `thumb:cvt planes`）。
 *
 * 即：这条流的厂商 10bit 缓冲，**CPU 侧映射不可访问**。但同一块内存在 **GPU 侧是好的** ——
 * 证据是这些流在播放器里能正常出画（`media/ts/` 三个类的 KDoc 也记着同一对照）。所以抓帧
 * 改走 GPU：解码器照常投帧，我们在 GPU 上读回 RGBA，全程不碰 `Image` 的 CPU 平面。
 *
 * ## 为什么用 pbuffer 提供 current context（这里有互相咬住的环）
 *
 * 四个约束咬在一起：① `glGenTextures`/`glCreateShader` 要求当前线程**已有 current context**；
 * ② `SurfaceTexture(int texName)` 要求纹理已存在于当前 context；③ 建 window surface 又要求
 * 先有 `SurfaceTexture`；④ 窗口表面是 `BufferQueue` 生产端缓冲，**不允许 `glReadPixels`**。
 *
 * 破解点：最终只从**离屏 FBO** 读像素，**根本不需要 window surface 作为 current**。
 * 用一个 1×1 的 **pbuffer** 提供 current context 即可全部解开。
 *
 * ## 为什么用回调而不是等待（死锁教训）
 *
 * `SurfaceTexture` 的帧回调投递到**创建它的线程的 Looper**（AOSP 已核：`mCreatorLooper`，
 * 无 handler 时回落主 Looper）。因此若调用方在**同一线程上阻塞等待**帧到达，回调永远排不进来
 * —— 必然死锁到超时。所以本类的接口是回调式：**帧到达时当场完成读取**，不阻塞、不等待。
 *
 * ## 线程约束
 *
 * EGL 上下文与 `SurfaceTexture` 都绑在创建它的线程上，**所有 GL 调用必须在同一线程**
 * （也是回调所在线程）。本类不自己起线程。
 */
internal class GlFrameGrabber(
    private val maxWidth: Int = ThumbnailProtocol.TARGET_WIDTH,
) : AutoCloseable {

    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var config: EGLConfig? = null
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    /** 提供 current context 的 1×1 pbuffer；不是渲染目标，只用来「占住」上下文。 */
    private var pbuffer: EGLSurface = EGL14.EGL_NO_SURFACE
    private var surfaceTexture: SurfaceTexture? = null
    private var surface: Surface? = null

    private var program = 0
    private var aPosition = 0
    private var aTexCoord = 0
    private var uTexMatrix = 0
    private var uTexture = 0

    private var sourceTexture = 0
    private var fbo = 0
    private var fboTexture = 0
    private var fboWidth = 0
    private var fboHeight = 0

    private val failure = AtomicReference<String?>(null)

    /** 视频显示尺寸；由 `onTracksChanged` 或帧回调时查 `Player.getVideoSize()` 给出。 */
    private var sourceWidth = 0
    private var sourceHeight = 0

    private val texMatrix = FloatArray(16)

    /**
     * **每一帧**就绪都会回调。在创建本对象的线程上调用（即 `SurfaceTexture` 的 creator looper）。
     *
     * ⚠ **每帧都必须回调、且回调内必须消费帧**（`updateTexImage`，见 [create]）：
     * 调用方按间隔节流的是**读回**（`glReadPixels`，很贵），不是消费。若因为「不需要这一帧」
     * 就跳过 `updateTexImage`，BufferQueue 会堆满 → 解码器阻塞 → 后续帧不再到达
     * → 采样循环永远等不到新帧，表现为「等到超时也没画面」。
     *
     * 回调里抛出的异常会逃到 Looper —— 调用方必须自行兜住（`ThumbnailService` 已整体 `runCatching`）。
     */
    var onFrameAvailable: (() -> Unit)? = null

    val hasSourceSize: Boolean get() = sourceWidth > 0 && sourceHeight > 0

    /**
     * 建 EGL(pbuffer) 上下文、外部纹理与 [SurfaceTexture]，返回可交给 `ExoPlayer.setVideoSurface`
     * 的**解码器输入表面**（不是渲染目标）。
     *
     * 尺寸此时未知（要等解复用出 SPS），故先不建 FBO —— 目标尺寸在抓帧时按 [setSourceSize] 决定。
     */
    fun create(): Surface {
        try {
            initEgl()
            initPbufferAndMakeCurrent()
            // 到这里才有 current context，终于可以建 GL 对象与 SurfaceTexture
            initSourceTexture()
            val st = SurfaceTexture(sourceTexture)
            st.setOnFrameAvailableListener {
                // ⚠ 本回调在 SurfaceTexture 的 creator looper 上，而 GL 调用要求 current context
                // 恰在此线程 —— 所以消费与抓帧都只能在这里做。
                // ⚠ **每帧都要 updateTexImage**：它是「把最新帧交给外部纹理」的消费动作。跳过它
                // BufferQueue 会堆满、解码器阻塞、后续帧不再到达（详见 onFrameAvailable 的说明）。
                // 抓帧（FBO 渲染 + glReadPixels）很贵，由调用方在需要时调 captureFrame。
                runCatching {
                    st.updateTexImage()
                    st.getTransformMatrix(texMatrix)
                }
                onFrameAvailable?.invoke()
            }
            surfaceTexture = st
            surface = Surface(st)
            initShader()
            CrashBreadcrumb.mark("thumb:gl surface ready")
            return surface!!
        } catch (t: Throwable) {
            close()
            throw if (t is GlUnavailableException) t
            else GlUnavailableException("GL 初始化失败：${t.javaClass.simpleName}: ${t.message}", t)
        }
    }

    /** 拿到视频尺寸后调用（同一线程）。仅用于决定输出比例，不参与缓冲分配。 */
    fun setSourceSize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        sourceWidth = width
        sourceHeight = height
        CrashBreadcrumb.mark("thumb:gl source ${width}x$height")
    }

    fun lastFailure(): String? = failure.get()

    /**
     * 把**当前**那帧渲染到离屏 FBO 并读回 `Bitmap`；失败返回 null（原因见 [lastFailure]）。
     *
     * 必须由 [onFrameAvailable] 回调驱动（同一线程），且**只在确实需要这一帧时**调用 ——
     * `glReadPixels` 很贵，调用方按 [ThumbnailProtocol.SAMPLE_INTERVAL_MS] 节流。
     *
     * ⚠ 这里**不调 `updateTexImage`**：消费已在回调里做过（每帧一次）。若这里再调一次，
     * 会消费掉**下一帧**，导致「取到的帧」与「刚通知的帧」错位。
     */
    fun captureFrame(): Bitmap? = try {
        renderAndCapture()
    } catch (t: Throwable) {
        failure.set("${t.javaClass.simpleName}: ${t.message}")
        CrashBreadcrumb.mark("thumb:gl capture failed ${t.javaClass.simpleName}")
        null
    }

    /** 渲染并读回像素。必须在创建上下文的线程上调用，且调用前该帧已被消费。 */
    private fun renderAndCapture(): Bitmap {
        if (surfaceTexture == null) throw GlUnavailableException("SurfaceTexture 已释放")
        val (targetW, targetH) = resolveTargetSize()
        ensureFbo(targetW, targetH)
        CrashBreadcrumb.mark("thumb:gl fbo ${targetW}x$targetH")

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glViewport(0, 0, targetW, targetH)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

        GLES20.glUseProgram(program)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, sourceTexture)
        GLES20.glUniform1i(uTexture, 0)
        GLES20.glUniformMatrix4fv(uTexMatrix, 1, false, texMatrix, 0)

        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glVertexAttribPointer(aPosition, 2, GLES20.GL_FLOAT, false, 0, QUAD_POSITIONS)
        GLES20.glEnableVertexAttribArray(aTexCoord)
        GLES20.glVertexAttribPointer(aTexCoord, 2, GLES20.GL_FLOAT, false, 0, QUAD_TEX_COORDS)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glFinish()

        val err = GLES20.glGetError()
        if (err != GLES20.GL_NO_ERROR) {
            throw GlUnavailableException("绘制出错 0x${Integer.toHexString(err)}")
        }

        val need = targetW * targetH * 4
        val pixels = ByteBuffer.allocateDirect(need).order(ByteOrder.nativeOrder())
        GLES20.glReadPixels(0, 0, targetW, targetH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixels)
        val err2 = GLES20.glGetError()
        if (err2 != GLES20.GL_NO_ERROR) {
            throw GlUnavailableException("glReadPixels 出错 0x${Integer.toHexString(err2)}")
        }

        val bytes = ByteArray(need)
        pixels.position(0)
        pixels.get(bytes)
        // GL 原点在左下、Bitmap 在左上：需翻行（否则缩略图上下颠倒）。
        val argb = rgbaBytesToArgb(bytes, targetW, targetH, flipVertically = true)
        val bitmap = Bitmap.createBitmap(argb, targetW, targetH, Bitmap.Config.ARGB_8888)
        CrashBreadcrumb.mark("thumb:gl bitmap ${bitmap.width}x${bitmap.height}")
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        return bitmap
    }

    /**
     * 目标尺寸：用视频显示尺寸；拿不到就按 16:9 给一个安全值。
     *
     * 比例可能不对，但**不该失败** —— 抓帧失败比缩略图比例不完美更糟。
     */
    private fun resolveTargetSize(): Pair<Int, Int> {
        if (sourceWidth > 0 && sourceHeight > 0) {
            return thumbnailTargetSize(sourceWidth, sourceHeight, maxWidth)
        }
        return thumbnailTargetSize(16, 9, maxWidth)
    }

    private fun ensureFbo(width: Int, height: Int) {
        if (fbo != 0 && fboWidth == width && fboHeight == height) return
        releaseFbo()
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
        )
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        val framebuffers = IntArray(1)
        GLES20.glGenFramebuffers(1, framebuffers, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, framebuffers[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, tex[0], 0,
        )
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            throw GlUnavailableException("FBO 不完整 0x${Integer.toHexString(status)}")
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        fboTexture = tex[0]
        fbo = framebuffers[0]
        fboWidth = width
        fboHeight = height
    }

    private fun initEgl() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) throw GlUnavailableException("eglGetDisplay 失败")
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            throw GlUnavailableException("eglInitialize 失败 0x${Integer.toHexString(EGL14.eglGetError())}")
        }
        // ⚠ 只申请 PBUFFER：本类不建 window surface（离屏 FBO 才是渲染目标），
        // 申请 WINDOW_BIT 反而可能选到不支持 pbuffer 的配置。
        val attribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
            throw GlUnavailableException("eglChooseConfig 无可用配置")
        }
        config = configs[0] ?: throw GlUnavailableException("eglChooseConfig 返回空")
        context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
        )
        if (context == EGL14.EGL_NO_CONTEXT) {
            throw GlUnavailableException("eglCreateContext 失败 0x${Integer.toHexString(EGL14.eglGetError())}")
        }
    }

    /** 建 1×1 pbuffer 并设为 current —— 解开「先有 context 才能建纹理」的环。 */
    private fun initPbufferAndMakeCurrent() {
        pbuffer = EGL14.eglCreatePbufferSurface(
            display, config,
            intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE), 0,
        )
        if (pbuffer == EGL14.EGL_NO_SURFACE) {
            throw GlUnavailableException("eglCreatePbufferSurface 失败 0x${Integer.toHexString(EGL14.eglGetError())}")
        }
        if (!EGL14.eglMakeCurrent(display, pbuffer, pbuffer, context)) {
            throw GlUnavailableException("eglMakeCurrent(pbuffer) 失败 0x${Integer.toHexString(EGL14.eglGetError())}")
        }
    }

    private fun initShader() {
        val vs = compile(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
        if (linked[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            program = 0
            throw GlUnavailableException("着色器链接失败：$log")
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        aPosition = GLES20.glGetAttribLocation(program, "aPosition")
        aTexCoord = GLES20.glGetAttribLocation(program, "aTexCoord")
        uTexMatrix = GLES20.glGetUniformLocation(program, "uTexMatrix")
        uTexture = GLES20.glGetUniformLocation(program, "uTexture")
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw GlUnavailableException("着色器编译失败：$log")
        }
        return shader
    }

    private fun initSourceTexture() {
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        if (tex[0] == 0) throw GlUnavailableException("glGenTextures 返回 0（无 current context？）")
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex[0])
        // ⚠ 外部纹理必须用 CLAMP_TO_EDGE 且**不能有 mipmap**：其他组合会让采样返回黑图。
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        sourceTexture = tex[0]
    }

    private fun releaseFbo() {
        if (fbo != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
            fbo = 0
        }
        if (fboTexture != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(fboTexture), 0)
            fboTexture = 0
        }
        fboWidth = 0
        fboHeight = 0
    }

    /**
     * 逐级释放。**顺序不可颠倒**：先卸 GL 对象与 pbuffer、再放 `SurfaceTexture`，最后销毁 context。
     *
     * `SurfaceTexture` 一旦释放，其 `Surface` 立即失效；若此时解码器还持有它并投帧，
     * 就是 use-after-free → native 崩溃（旧 `ImageReader` 路径踩过同一类坑）。
     * 调用方须**先** `player.setVideoSurface(null)`。
     */
    override fun close() {
        runCatching { if (program != 0) GLES20.glDeleteProgram(program) }
        program = 0
        runCatching { releaseFbo() }
        runCatching { if (sourceTexture != 0) GLES20.glDeleteTextures(1, intArrayOf(sourceTexture), 0) }
        sourceTexture = 0
        runCatching { surface?.release() }
        surface = null
        runCatching { surfaceTexture?.release() }
        surfaceTexture = null
        runCatching {
            if (display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(
                    display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT,
                )
                if (pbuffer != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, pbuffer)
            }
        }
        pbuffer = EGL14.EGL_NO_SURFACE
        runCatching {
            if (display != EGL14.EGL_NO_DISPLAY && context != EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(display, context)
            }
        }
        context = EGL14.EGL_NO_CONTEXT
        runCatching { if (display != EGL14.EGL_NO_DISPLAY) EGL14.eglTerminate(display) }
        display = EGL14.EGL_NO_DISPLAY
    }

    private companion object {
        val QUAD_POSITIONS: FloatBuffer = floatBufferOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f,
        )

        val QUAD_TEX_COORDS: FloatBuffer = floatBufferOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f,
        )

        fun floatBufferOf(vararg values: Float): FloatBuffer =
            ByteBuffer.allocateDirect(values.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .apply {
                    put(values)
                    position(0)
                }

        /**
         * 顶点着色器：直通位置，纹理坐标经 `SurfaceTexture` 的变换矩阵。
         *
         * 何以必须用变换矩阵：解码器给的缓冲常带行填充、且可能不是「左上原点」，
         * SurfaceTexture 用这个矩阵把这些差异折算进采样坐标。不用它 → 画面错位或拉伸。
         */
        const val VERTEX_SHADER = """
            attribute vec4 aPosition;
            attribute vec4 aTexCoord;
            uniform mat4 uTexMatrix;
            varying vec2 vTexCoord;
            void main() {
                gl_Position = aPosition;
                vTexCoord = (uTexMatrix * aTexCoord).xy;
            }
        """

        /** 片段着色器：采外部纹理。`GL_OES_EGL_image_external` 是 `SurfaceTexture` 的硬要求。 */
        const val FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vTexCoord;
            uniform samplerExternalOES uTexture;
            void main() {
                gl_FragColor = texture2D(uTexture, vTexCoord);
            }
        """
    }
}

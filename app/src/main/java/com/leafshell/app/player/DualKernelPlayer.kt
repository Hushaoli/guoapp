package com.leafshell.app.player

import android.content.Context
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import com.leafshell.app.data.DecodeMode
import com.leafshell.app.data.PlayerKernel
import com.leafshell.app.data.ResolvedPlaySource
import com.leafshell.app.data.VideoScaleMode
import okhttp3.OkHttpClient
import java.lang.reflect.Method
import java.util.concurrent.TimeUnit

/**
 * Reflection bridge for libmpv Android libraries (supports static MPVLib and instance MPV APIs)
 * so builds stay compatible across mpv-android-lib variants and gracefully fall back if absent.
 */
private class MpvBridge {
    private var targetClass: Class<*>? = null
    private var instance: Any? = null

    fun create(context: Context): Boolean {
        val candidates = listOf(
            "is.xyz.mpv.MPVLib",
            "dev.jdtech.mpv.MPVLib",
            "is.xyz.mpv.MPV"
        )
        for (name in candidates) {
            val cls = runCatching { Class.forName(name) }.getOrNull() ?: continue
            val inst = runCatching {
                if (name.endsWith(".MPV")) cls.getDeclaredConstructor().newInstance() else null
            }.getOrNull()
            val createMethod = findMethod(cls, "create", Context::class.java) ?: continue
            val ok = runCatching {
                createMethod.invoke(inst, context)
                true
            }.getOrDefault(false)
            if (ok) {
                targetClass = cls
                instance = inst
                return true
            }
        }
        return false
    }

    fun setOptionString(name: String, value: String) {
        invoke("setOptionString", arrayOf(String::class.java, String::class.java), name, value)
    }

    fun init() {
        invoke("init", emptyArray())
    }

    fun attachSurface(surface: Surface) {
        invoke("attachSurface", arrayOf(Surface::class.java), surface)
    }

    fun detachSurface() {
        invoke("detachSurface", emptyArray())
    }

    fun command(args: Array<String>) {
        val cls = targetClass ?: return
        val m = findMethod(cls, "command", Array<String>::class.java)
        if (m != null) {
            runCatching { m.invoke(instance, args) }
        }
    }

    fun setPropertyString(name: String, value: String) {
        invoke("setPropertyString", arrayOf(String::class.java, String::class.java), name, value)
    }

    fun setPropertyDouble(name: String, value: Double) {
        val cls = targetClass ?: return
        val m = findMethod(cls, "setPropertyDouble", String::class.java, java.lang.Double::class.java)
            ?: findMethod(cls, "setPropertyDouble", String::class.java, Double::class.javaPrimitiveType!!)
        if (m != null) {
            runCatching { m.invoke(instance, name, value) }
        }
    }

    fun setPropertyBoolean(name: String, value: Boolean) {
        val cls = targetClass ?: return
        val m = findMethod(cls, "setPropertyBoolean", String::class.java, java.lang.Boolean::class.java)
            ?: findMethod(cls, "setPropertyBoolean", String::class.java, Boolean::class.javaPrimitiveType!!)
        if (m != null) {
            runCatching { m.invoke(instance, name, value) }
        }
    }

    fun getPropertyDouble(name: String): Double? {
        val res = invoke("getPropertyDouble", arrayOf(String::class.java), name)
        return (res as? Number)?.toDouble()
    }

    fun getPropertyBoolean(name: String): Boolean? {
        val res = invoke("getPropertyBoolean", arrayOf(String::class.java), name)
        return res as? Boolean
    }

    fun destroy() {
        invoke("destroy", emptyArray())
        targetClass = null
        instance = null
    }

    private fun invoke(name: String, paramTypes: Array<Class<*>>, vararg args: Any?): Any? {
        val cls = targetClass ?: return null
        val m = findMethod(cls, name, *paramTypes) ?: return null
        return runCatching { m.invoke(instance, *args) }.getOrNull()
    }

    private fun findMethod(cls: Class<*>, name: String, vararg paramTypes: Class<*>): Method? {
        return runCatching { cls.getMethod(name, *paramTypes) }.getOrNull()
    }
}

/**
 * Unified Media3 ExoPlayer + libmpv dual-kernel controller.
 * - Direct OkHttpDataSource without disk cache wrapper for 127.0.0.1 loopback streams (fast Quark startup).
 * - Live hw/sw decode toggle for both ExoPlayer and MPV (no stuck buffering spinner).
 */
@OptIn(UnstableApi::class)
class DualKernelPlayer(private val context: Context) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    var kernel: PlayerKernel = PlayerKernel.EXO
        private set
    var decodeMode: DecodeMode = DecodeMode.HARDWARE
        private set
    var scaleMode: VideoScaleMode = VideoScaleMode.FIT
        private set
    var speed: Float = 1.0f
        private set

    var exoPlayer: ExoPlayer? = null
        private set
    private val mpv = MpvBridge()
    private var mpvInitialized = false
    private var mpvSurface: Surface? = null
    private var currentSource: ResolvedPlaySource? = null

    fun createExo(decode: DecodeMode): ExoPlayer {
        exoPlayer?.release()
        val renderers = DefaultRenderersFactory(context).apply {
            setExtensionRendererMode(
                if (decode == DecodeMode.SOFTWARE)
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
                else
                    DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            )
            setEnableDecoderFallback(true)
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(50_000, 50_000, 1_000, 2_000)
            .build()
        return ExoPlayer.Builder(context, renderers)
            .setLoadControl(loadControl)
            .build().also { exoPlayer = it }
    }

    fun play(
        source: ResolvedPlaySource,
        targetKernel: PlayerKernel,
        targetDecode: DecodeMode,
        resumeMs: Long = 0L
    ) {
        currentSource = source
        kernel = targetKernel
        decodeMode = targetDecode
        if (targetKernel == PlayerKernel.MPV) {
            exoPlayer?.pause()
            startMpv(source, targetDecode, resumeMs)
        } else {
            stopMpv()
            val player = exoPlayer ?: createExo(targetDecode)
            val dsFactory = OkHttpDataSource.Factory(httpClient).apply {
                if (source.headers.isNotEmpty()) setDefaultRequestProperties(source.headers)
            }
            val mediaSource = DefaultMediaSourceFactory(dsFactory)
                .createMediaSource(MediaItem.fromUri(source.url))
            player.setMediaSource(mediaSource)
            player.playbackParameters = PlaybackParameters(speed)
            player.prepare()
            if (resumeMs > 0L) player.seekTo(resumeMs)
            player.playWhenReady = true
        }
    }

    private fun startMpv(source: ResolvedPlaySource, decode: DecodeMode, resumeMs: Long) {
        val ok = runCatching {
            if (!mpvInitialized) {
                if (!mpv.create(context.applicationContext)) {
                    error("libmpv unavailable")
                }
                mpv.setOptionString("vo", "gpu")
                mpv.setOptionString("gpu-context", "android")
                mpv.setOptionString("opengl-es", "yes")
                mpv.setOptionString("ao", "audiotrack,opensles")
                mpv.setOptionString("cache", "yes")
                mpv.setOptionString("demuxer-max-bytes", "64MiB")
                mpv.setOptionString("demuxer-readahead-secs", "20")
                mpv.setOptionString("hwdec-codecs", "all")
                mpv.setOptionString("hwdec", if (decode == DecodeMode.SOFTWARE) "no" else "mediacodec,mediacodec-copy")
                mpv.init()
                mpvInitialized = true
            }
            mpvSurface?.let { mpv.attachSurface(it) }
            if (source.headers.isNotEmpty()) {
                val hdr = source.headers.entries.joinToString(",") { "${it.key}: ${it.value}" }
                mpv.setOptionString("http-header-fields", hdr)
            }
            if (resumeMs > 0L) {
                mpv.setOptionString("start", String.format("%.2f", resumeMs / 1000.0))
            } else {
                mpv.setOptionString("start", "0")
            }
            mpv.command(arrayOf("loadfile", source.url, "replace"))
            mpv.setPropertyDouble("speed", speed.toDouble())
            mpv.setPropertyBoolean("pause", false)
            true
        }.getOrDefault(false)

        if (!ok) {
            Toast.makeText(context, "MPV 初始化失败，已回退 ExoPlayer", Toast.LENGTH_SHORT).show()
            kernel = PlayerKernel.EXO
            play(source, PlayerKernel.EXO, decode, resumeMs)
        }
    }

    fun attachMpvSurfaceView(sv: SurfaceView) {
        sv.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                mpvSurface = holder.surface
                if (mpvInitialized && kernel == PlayerKernel.MPV) {
                    runCatching { mpv.attachSurface(holder.surface) }
                }
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                if (mpvInitialized && kernel == PlayerKernel.MPV) {
                    runCatching { mpv.setPropertyString("android-surface-size", "${width}x${height}") }
                }
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                mpvSurface = null
                if (mpvInitialized) runCatching { mpv.detachSurface() }
            }
        })
    }

    fun switchKernel(newKernel: PlayerKernel) {
        if (newKernel == kernel) return
        val pos = currentPositionMs()
        val src = currentSource ?: return
        play(src, newKernel, decodeMode, pos)
    }

    fun toggleDecode(): DecodeMode {
        val next = if (decodeMode == DecodeMode.HARDWARE) DecodeMode.SOFTWARE else DecodeMode.HARDWARE
        decodeMode = next
        if (kernel == PlayerKernel.MPV && mpvInitialized) {
            runCatching {
                mpv.setPropertyString("hwdec", if (next == DecodeMode.SOFTWARE) "no" else "mediacodec,mediacodec-copy")
                mpv.command(arrayOf("seek", "0", "relative+keyframes"))
            }
            Toast.makeText(context, "MPV 已切换为${next.label}", Toast.LENGTH_SHORT).show()
        } else {
            val pos = currentPositionMs()
            val src = currentSource
            createExo(next)
            if (src != null) play(src, PlayerKernel.EXO, next, pos)
            Toast.makeText(context, "ExoPlayer 已切换为${next.label}", Toast.LENGTH_SHORT).show()
        }
        return next
    }

    fun cycleScale(): VideoScaleMode {
        scaleMode = when (scaleMode) {
            VideoScaleMode.FIT -> VideoScaleMode.FILL
            VideoScaleMode.FILL -> VideoScaleMode.ZOOM
            VideoScaleMode.ZOOM -> VideoScaleMode.FIT
        }
        if (kernel == PlayerKernel.MPV && mpvInitialized) {
            runCatching {
                when (scaleMode) {
                    VideoScaleMode.FIT -> {
                        mpv.setPropertyString("video-aspect-override", "-1")
                        mpv.setPropertyDouble("panscan", 0.0)
                    }
                    VideoScaleMode.FILL -> {
                        mpv.setPropertyString("video-aspect-override", "16:9")
                        mpv.setPropertyDouble("panscan", 0.0)
                    }
                    VideoScaleMode.ZOOM -> {
                        mpv.setPropertyString("video-aspect-override", "-1")
                        mpv.setPropertyDouble("panscan", 1.0)
                    }
                }
            }
        }
        return scaleMode
    }

    fun exoResizeMode(): Int = when (scaleMode) {
        VideoScaleMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoScaleMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        VideoScaleMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    }

    fun setPlaybackSpeed(newSpeed: Float) {
        speed = newSpeed
        exoPlayer?.playbackParameters = PlaybackParameters(newSpeed)
        if (mpvInitialized && kernel == PlayerKernel.MPV) {
            runCatching { mpv.setPropertyDouble("speed", newSpeed.toDouble()) }
        }
    }

    fun togglePlayPause(): Boolean {
        return if (kernel == PlayerKernel.MPV && mpvInitialized) {
            val paused = mpv.getPropertyBoolean("pause") ?: false
            mpv.setPropertyBoolean("pause", !paused)
            paused
        } else {
            val p = exoPlayer ?: return false
            if (p.isPlaying) { p.pause(); false } else { p.play(); true }
        }
    }

    fun seekTo(ms: Long) {
        val clamped = ms.coerceAtLeast(0L)
        if (kernel == PlayerKernel.MPV && mpvInitialized) {
            mpv.command(arrayOf("seek", String.format("%.2f", clamped / 1000.0), "absolute"))
        } else {
            exoPlayer?.seekTo(clamped)
        }
    }

    fun currentPositionMs(): Long {
        return if (kernel == PlayerKernel.MPV && mpvInitialized) {
            ((mpv.getPropertyDouble("time-pos") ?: 0.0) * 1000.0).toLong()
        } else {
            exoPlayer?.currentPosition ?: 0L
        }
    }

    fun durationMs(): Long {
        return if (kernel == PlayerKernel.MPV && mpvInitialized) {
            ((mpv.getPropertyDouble("duration") ?: 0.0) * 1000.0).toLong()
        } else {
            (exoPlayer?.duration ?: 0L).coerceAtLeast(0L)
        }
    }

    fun isBuffering(): Boolean {
        return if (kernel == PlayerKernel.MPV && mpvInitialized) {
            mpv.getPropertyBoolean("paused-for-cache") ?: false
        } else {
            exoPlayer?.playbackState == Player.STATE_BUFFERING
        }
    }

    private fun stopMpv() {
        if (mpvInitialized) {
            mpv.command(arrayOf("stop"))
        }
    }

    fun release() {
        exoPlayer?.release()
        exoPlayer = null
        if (mpvInitialized) {
            mpv.detachSurface()
            mpv.destroy()
            mpvInitialized = false
        }
    }
}

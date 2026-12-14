package com.secretshopcat

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.util.DisplayMetrics
import android.view.Display
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Grabs the screen through MediaProjection and hands the bot the game area as a 1769x995 BGR frame. */
class Capturer(
    private val context: Context,
    private val projection: MediaProjection,
    private val settings: Settings
) {
    private var width = 0
    private var height = 0
    private var dpi = 0
    private var reader: ImageReader? = null
    private var display: VirtualDisplay? = null

    // newest full-screen frame (RGBA, our own copy) and the game-area picture made from it
    @Volatile private var raw: Mat? = null
    @Volatile private var rendered: Mat? = null
    @Volatile private var renderedRect: IntArray? = null

    // Anel de frames entregues ao bot (v2.21): cada captura ocupa um
    // slot e só libera o frame de 6 capturas atrás. Antes, o frame
    // anterior era liberado na captura seguinte enquanto o bot ainda
    // o usava (comparações antes/depois) — usar Mat liberado no
    // OpenCV derruba o processo. Também limita a memória: no máximo
    // 6 frames vivos, sem clones vazando a cada leitura.
    private val slots = arrayOfNulls<Mat>(6)
    private var slotAtual = 0
    private fun guardarNoAnel(frame: Mat): Mat {
        val i = slotAtual
        slotAtual = (slotAtual + 1) % slots.size
        val antigo = slots[i]
        slots[i] = frame
        if (antigo != null && antigo !== frame && antigo !== rendered) {
            try { antigo.release() } catch (_: Throwable) {}
        }
        return frame
    }

    /** Result of auto fit: true = game stretched over the whole screen, false = centred 16:9, null = not decided yet. */
    @Volatile var autoStretch: Boolean? = null

    // game area on screen, in screen pixels (x, y, w, h)
    @Volatile var gameRect = intArrayOf(0, 0, 1, 1)
        private set

    private fun realSize(): IntArray {
        val dm = DisplayMetrics()
        val d = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY)
        @Suppress("DEPRECATION")
        d.getRealMetrics(dm)
        return intArrayOf(dm.widthPixels, dm.heightPixels, dm.densityDpi)
    }

    private fun ensureSize() {
        val (w, h, d) = realSize().let { Triple(it[0], it[1], it[2]) }
        if (w == width && h == height && reader != null) return
        width = w
        height = h
        dpi = d
        val newReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        val vd = display
        if (vd == null) {
            display = projection.createVirtualDisplay(
                "SecretShopCat", w, h, d, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                newReader.surface, null, null,
            )
        } else {
            vd.resize(w, h, d)
            vd.surface = newReader.surface
        }
        reader?.close()
        reader = newReader
        try { raw?.release() } catch (_: Exception) {}
        try { rendered?.release() } catch (_: Exception) {}
        raw = null
        rendered = null
        renderedRect = null
        autoStretch = null
    }

    private fun fullRect() = intArrayOf(0, 0, width, height)

    /** Centred 16:9 area. */
    private fun centredRect(): IntArray {
        val target = BASE_W.toDouble() / BASE_H
        return if (width.toDouble() / height > target) {
            val gw = (height * target).toInt().coerceAtLeast(1)
            intArrayOf(((width - gw) / 2).coerceAtLeast(0), 0, gw, height)
        } else {
            val gh = (width / target).toInt().coerceAtLeast(1)
            intArrayOf(0, ((height - gh) / 2).coerceAtLeast(0), width, gh)
        }
    }

    private fun computeGameRect() {
        if (width <= 0 || height <= 0) {
            gameRect = intArrayOf(0, 0, 1, 1)
            return
        }
        val stretch = if (settings.auto) (autoStretch ?: settings.stretch) else settings.stretch
        gameRect = if (stretch) fullRect() else centredRect()
    }

    /** Takes the newest frame from the reader, if there is a new one. */
    private fun pull() {
        val image = reader?.acquireLatestImage() ?: return
        try {
            val plane = image.planes[0]
            val full = Mat(image.height, image.width, CvType.CV_8UC4, plane.buffer, plane.rowStride.toLong())
            val copy = full.clone()
            full.release()
            val prevRaw = raw
            raw = copy
            try { prevRaw?.release() } catch (_: Exception) {}
            // Não libera o rendered aqui: ele pode estar em uso pelo
            // bot; o anel de frames cuida da liberação segura.
            rendered = null
            renderedRect = null
        } finally {
            image.close()
        }
    }

    /** Waits up to ~3 s for the first frame. */
    private fun waitForFrame() {
        val deadline = System.currentTimeMillis() + 3000
        while (true) {
            pull()
            if (raw != null) return
            if (System.currentTimeMillis() > deadline) {
                throw Stop("Screen capture gave no image. Reopen the app and allow screen capture again.")
            }
            Thread.sleep(20)
        }
    }

    /** Cuts the given screen area out of the newest frame and resizes it to the 1769x995 game frame. */
    private fun render(g: IntArray): Mat {
        val full = raw ?: throw Stop("Screen capture gave no image. Reopen the app and allow screen capture again.")
        val x = g[0].coerceIn(0, (full.cols() - 1).coerceAtLeast(0))
        val y = g[1].coerceIn(0, (full.rows() - 1).coerceAtLeast(0))
        val cw = g[2].coerceAtLeast(1).coerceAtMost((full.cols() - x).coerceAtLeast(1))
        val ch = g[3].coerceAtLeast(1).coerceAtMost((full.rows() - y).coerceAtLeast(1))
        val cropped = Mat(full, Rect(x, y, cw, ch))
        val bgr = Mat()
        val out = Mat()
        try {
            Imgproc.cvtColor(cropped, bgr, Imgproc.COLOR_RGBA2BGR)
            val interp = if (bgr.cols() > BASE_W) Imgproc.INTER_AREA else Imgproc.INTER_LINEAR
            Imgproc.resize(bgr, out, Size(BASE_W.toDouble(), BASE_H.toDouble()), 0.0, 0.0, interp)
        } finally {
            bgr.release()
            cropped.release()
        }
        return out
    }

    private fun shopFitScore(frame: Mat, shop: Mat): Double {
        val direct = Vision.bestMatch(frame, SHOP_REGION, shop).score
        if (direct >= 0.5) return direct
        val scaledRegion = Vision.bestMatch(frame, SHOP_REGION, shop, SCALES).score
        if (scaledRegion >= 0.5) return scaledRegion
        val lowerLeft = intArrayOf(0, (frame.rows() * 0.55).toInt(), (frame.cols() * 0.65).toInt(), frame.rows())
        return maxOf(direct, scaledRegion, Vision.bestMatch(frame, lowerLeft, shop, SCALES).score)
    }

    /** Newest frame of the game area. */
    @Synchronized
    fun capture(): Mat {
        ensureSize()
        computeGameRect()
        waitForFrame()
        val g = gameRect
        val cached = rendered
        if (cached != null && !cached.empty() && renderedRect != null && renderedRect.contentEquals(g)) {
            return cached
        }
        val out = render(g)
        rendered = out
        renderedRect = g.clone()
        return guardarNoAnel(out)
    }

    /**
     * Auto fit: tries both layouts (centred 16:9 and stretched over the whole screen) on the shop's refresh button
     * and keeps the one that matches better. Call it while the shop is open. If it cannot tell, nothing changes.
     */
    @Synchronized
    fun autoFit(shop: Mat) {
        ensureSize()
        val aspect = width.toDouble() / height
        val target = BASE_W.toDouble() / BASE_H
        if (Math.abs(aspect / target - 1.0) < 0.03) {
            autoStretch = false
            try { rendered?.release() } catch (_: Exception) {}
            rendered = null
            renderedRect = null
            return
        }
        waitForFrame()
        val a = render(centredRect())
        val b = render(fullRect())
        val scoreCentred = shopFitScore(a, shop)
        val scoreStretched = shopFitScore(b, shop)
        a.release()
        b.release()
        if (maxOf(scoreCentred, scoreStretched) < 0.5) return
        autoStretch = scoreStretched > scoreCentred + 0.02
        try { rendered?.release() } catch (_: Exception) {}
        rendered = null
        renderedRect = null
    }

    /** Game-frame point -> screen pixel. */
    fun toScreen(x: Int, y: Int): IntArray {
        val g = gameRect
        return intArrayOf(
            g[0] + Math.round(x.toDouble() * g[2] / BASE_W).toInt(),
            g[1] + Math.round(y.toDouble() * g[3] / BASE_H).toInt()
        )
    }

    fun isPortrait() = realSize().let { it[1] > it[0] }

    fun release() {
        try { display?.release() } catch (_: Exception) {}
        try { reader?.close() } catch (_: Exception) {}
        try { projection.stop() } catch (_: Exception) {}
        try { raw?.release() } catch (_: Throwable) {}
        for (i in slots.indices) {
            try { slots[i]?.release() } catch (_: Throwable) {}
            slots[i] = null
        }
        raw = null
        rendered = null
        renderedRect = null
        display = null
        reader = null
    }
}

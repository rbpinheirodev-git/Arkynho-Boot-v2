package com.secretshopcat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView

/**
 * ArkynhoMascoteOverlay — o quadrado invisível com o Arkynho andando
 * no lugar, colado à esquerda do topo da moldura de contagem. É a
 * animação do novo layout de hide, que substitui a bolha antiga que
 * andava e saía do lugar.
 *
 * Animação pela sprite sheet nova (mascote_andando.png, 8 quadros na
 * horizontal, enviada por Ronald): a folha foi recortada para a faixa
 * dos gatos e o fundo branco removido por flood-fill, então tem
 * transparência real (drawable-nodpi). Os quadros são fatiados com
 * precisão (inScaled = false) e exibidos sem filtro (isFilterBitmap =
 * false) para o pixel art ficar nítido. Dentro do quadrado ele só anda
 * no lugar (clipChildren = true); o quadrado em si pode ser arrastado
 * para mover o conjunto inteiro (mascote + contador) pela tela, e um
 * toque curto nele reabre o painel principal.
 */
class ArkynhoMascoteOverlay(
    private val context: Context,
    private val windowManager: WindowManager
) {
    private var containerQuadrado: FrameLayout? = null
    private var mascoteView: ImageView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var frames: List<Bitmap> = emptyList()

    private val handler = Handler(Looper.getMainLooper())
    private var frameIndex = 0
    private var frameIntervalMs = 110L
    private var isRunning = false

    private var lockedSizePx: Int = 0
    private var lockedX: Int = 0
    private var lockedY: Int = 0

    val isShowing: Boolean get() = containerQuadrado != null
    val tamanhoPx: Int get() = lockedSizePx

    /** Arrastar o mascote move o conjunto inteiro (o OverlayService
     *  reposiciona mascote e contador juntos). */
    var onArrastar: ((dx: Int, dy: Int) -> Unit)? = null

    /** Toque curto no mascote: reabre o painel principal. */
    var onToque: (() -> Unit)? = null

    companion object {
        fun tamanhoPara(horizontalRef: Int, verticalRef: Int): Int = minOf(
            (horizontalRef * 0.098f).toInt(),
            (verticalRef * 0.178f).toInt()
        ).coerceAtLeast(48)
    }

    private val animacaoRunnable = object : Runnable {
        override fun run() {
            if (!isRunning || frames.isEmpty()) return
            mostrarQuadro(frames[frameIndex])
            frameIndex = (frameIndex + 1) % frames.size
            handler.postDelayed(this, frameIntervalMs)
        }
    }

    /**
     * Mostra um quadro com pixel art nítida, sem borrão. O `isFilterBitmap`
     * é do Drawable (API 23+), não do ImageView — por isso não dá para
     * escrever `imageView.isFilterBitmap = false` (dava "Unresolved
     * reference"). Cada `setImageBitmap` cria um BitmapDrawable novo,
     * então o filtro é desligado em todo quadro, não só no primeiro.
     */
    private fun mostrarQuadro(bitmap: Bitmap) {
        val view = mascoteView ?: return
        view.setImageBitmap(bitmap)
        (view.drawable as? BitmapDrawable)?.isFilterBitmap = false
    }

    /**
     * Exibe o mascote andando no lugar dentro do quadrado invisível,
     * na posição informada pelo OverlayService (a mesma posição em que
     * a animação antiga do hide costumava ficar).
     */
    fun exibirAndandoNoLugar(
        spriteSheetResId: Int,
        totalFrames: Int = 8,
        posicaoX: Int,
        posicaoY: Int,
        intervaloFrameMs: Long = 110L,
        olhandoParaDireita: Boolean = true
    ) {
        if (containerQuadrado != null) {
            moverPara(posicaoX, posicaoY)
            iniciarAnimacao()
            return
        }

        frameIntervalMs = intervaloFrameMs.coerceAtLeast(30L)
        frames = fatiarSpriteSheetHorizontalExata(spriteSheetResId, totalFrames)
        if (frames.isEmpty()) return

        val (larguraTela, alturaTela) = obterDimensoesTela()
        val horizontalRef = maxOf(larguraTela, alturaTela)
        val verticalRef = minOf(larguraTela, alturaTela)

        // Tamanho do quadrado invisível (reduzido junto com o conjunto)
        lockedSizePx = tamanhoPara(horizontalRef, verticalRef)
        lockedX = posicaoX.coerceAtLeast(0)
        lockedY = posicaoY.coerceAtLeast(0)

        // Contêiner quadrado invisível: a animação não vaza dele, mas o
        // quadrado pode ser arrastado (move o conjunto) e tocado
        // (reabre o painel).
        val container = FrameLayout(context).apply {
            clipChildren = true
            clipToPadding = true
            isClickable = true
            isFocusable = false
        }
        instalarArrasto(container)

        val imageView = ImageView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            scaleX = if (olhandoParaDireita) 1f else -1f
        }

        container.addView(imageView)

        val tipoOverlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            lockedSizePx,
            lockedSizePx,
            tipoOverlay,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.TOP
            x = lockedX
            y = lockedY
        }

        containerQuadrado = container
        mascoteView = imageView
        layoutParams = params
        windowManager.addView(container, params)
        // Primeiro quadro pelo mesmo caminho dos demais (mostrarQuadro),
        // que desliga o filtro do Drawable para o pixel art ficar nítido.
        mostrarQuadro(frames.first())

        iniciarAnimacao()
    }

    /** Reposiciona o quadrado (o OverlayService move o conjunto). */
    fun moverPara(x: Int, y: Int) {
        lockedX = x.coerceAtLeast(0)
        lockedY = y.coerceAtLeast(0)
        val container = containerQuadrado ?: return
        val params = layoutParams ?: return
        params.width = lockedSizePx
        params.height = lockedSizePx
        params.gravity = Gravity.START or Gravity.TOP
        params.x = lockedX
        params.y = lockedY
        try {
            windowManager.updateViewLayout(container, params)
        } catch (_: Exception) {
        }
    }

    /** Arrastar move o conjunto; toque curto reabre o painel. Um toque
     *  é julgado por tempo + distância, como no painel principal. */
    private fun instalarArrasto(container: FrameLayout) {
        var ultimoX = 0f
        var ultimoY = 0f
        var inicioX = 0f
        var inicioY = 0f
        var inicioTempo = 0L
        var maxDx = 0
        var maxDy = 0
        val limiarArrasto = (8f * context.resources.displayMetrics.density).toInt()
        val limiarToque = (10f * context.resources.displayMetrics.density).toInt()
        container.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    ultimoX = e.rawX; ultimoY = e.rawY
                    inicioX = e.rawX; inicioY = e.rawY
                    inicioTempo = e.eventTime; maxDx = 0; maxDy = 0
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dxTotal = (e.rawX - inicioX).toInt()
                    val dyTotal = (e.rawY - inicioY).toInt()
                    maxDx = maxOf(maxDx, kotlin.math.abs(dxTotal))
                    maxDy = maxOf(maxDy, kotlin.math.abs(dyTotal))
                    if (maxDx > limiarArrasto || maxDy > limiarArrasto) {
                        val dx = (e.rawX - ultimoX).toInt()
                        val dy = (e.rawY - ultimoY).toInt()
                        if (dx != 0 || dy != 0) onArrastar?.invoke(dx, dy)
                    }
                    ultimoX = e.rawX; ultimoY = e.rawY
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val rapido = e.eventTime - inicioTempo < 600
                    if (rapido && maxDx <= limiarToque && maxDy <= limiarToque) onToque?.invoke()
                    true
                }
                else -> false
            }
        }
    }

    fun definirDirecao(olhandoParaDireita: Boolean) {
        mascoteView?.scaleX = if (olhandoParaDireita) 1f else -1f
    }

    fun iniciarAnimacao() {
        if (isRunning || frames.isEmpty()) return
        isRunning = true
        handler.removeCallbacks(animacaoRunnable)
        handler.post(animacaoRunnable)
    }

    fun pausarAnimacao() {
        isRunning = false
        handler.removeCallbacks(animacaoRunnable)
    }

    /**
     * Lê a sprite sheet sem auto-escala de densidade (inScaled = false)
     * para garantir divisão exata dos quadros em pixel art.
     */
    private fun fatiarSpriteSheetHorizontalExata(resId: Int, frameCount: Int): List<Bitmap> {
        if (frameCount <= 0) return emptyList()

        val options = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val original = BitmapFactory.decodeResource(context.resources, resId, options) ?: return emptyList()

        val larguraQuadro = original.width / frameCount
        val alturaQuadro = original.height
        if (larguraQuadro <= 0 || alturaQuadro <= 0) return emptyList()

        val lista = mutableListOf<Bitmap>()
        for (i in 0 until frameCount) {
            val xInicio = i * larguraQuadro
            if (xInicio + larguraQuadro <= original.width) {
                lista.add(Bitmap.createBitmap(original, xInicio, 0, larguraQuadro, alturaQuadro))
            }
        }

        if (!original.isRecycled) {
            original.recycle()
        }
        return lista
    }

    private fun obterDimensoesTela(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            Pair(bounds.width(), bounds.height())
        } else {
            val dm = context.resources.displayMetrics
            Pair(dm.widthPixels, dm.heightPixels)
        }
    }

    fun fechar() {
        pausarAnimacao()
        containerQuadrado?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        containerQuadrado = null
        mascoteView = null
        layoutParams = null
        frames.forEach { if (!it.isRecycled) it.recycle() }
        frames = emptyList()
        frameIndex = 0
    }
}

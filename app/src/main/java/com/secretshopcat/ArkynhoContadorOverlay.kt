package com.secretshopcat

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

data class ContadorItem(
    val id: String,
    val iconeResId: Int,
    val valor: Int,
    val maxDigitos: Int = 5
)

/**
 * ArkynhoContadorOverlay — a moldura de contagem do novo layout de
 * hide, ao lado do mascote andando no lugar. Mostra as 5 contagens
 * empilhadas (marca-página, místico, amizade, pedras e ouro) com os
 * mesmos ícones do layout rodando, sobre a moldura estrelada
 * (painel_contador_estrelado.png, enviada por Ronald).
 *
 * O conjunto é arrastado pelo mascote; esta janela continua só de
 * exibição (FLAG_NOT_TOUCHABLE), para não bloquear os toques do jogo
 * nem os cliques do bot. O tamanho geral foi reduzido um pouco
 * (21,5% do lado maior x 60% do lado menor), mas os ícones mantêm o
 * tamanho anterior. O empilhamento fica centralizado na moldura e
 * cada número (com o separador) só aparece depois que o recurso é
 * obtido; antes disso fica invisível, sem deslocar os ícones.
 */
class ArkynhoContadorOverlay(
    private val context: Context,
    private val windowManager: WindowManager
) {
    private var rootView: FrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var listaContainer: LinearLayout? = null

    private var lockedWidth: Int = 0
    private var lockedHeight: Int = 0
    private var isSizeLocked: Boolean = true

    var painelX: Int = 0
        private set
    var painelY: Int = 0
        private set

    val isShowing: Boolean get() = rootView != null

    private val itensConfigPorId = mutableMapOf<String, ContadorItem>()
    private val textViewsPorId = mutableMapOf<String, TextView>()
    private val separadoresPorId = mutableMapOf<String, TextView>()
    private var tamanhoIconePx: Int = 22

    val larguraPainel: Int get() = lockedWidth
    val alturaPainel: Int get() = lockedHeight

    companion object {
        // Moldura mais estreita (v2.17, marcação do Ronald): 475px na
        // referência, aproximando ícones e números sem apertar o ouro.
        fun larguraPara(horizontalRef: Int): Int = (horizontalRef * 0.175f).toInt()
        fun alturaPara(verticalRef: Int): Int = (verticalRef * 0.55f).toInt()

        /** Ícones um pouco menores (v2.15): 88px no aparelho de
         *  referência, contra 97px de antes. Só o contador muda; os
         *  ícones das Opções mantêm o tamanho aprovado. */
        fun tamanhoIconePara(horizontalRef: Int): Int =
            (horizontalRef * 0.0265f).toInt().coerceAtLeast(22)
    }

    fun exibir(
        itens: List<ContadorItem>,
        posicaoX: Int? = null,
        posicaoY: Int? = null
    ) {
        isSizeLocked = true

        if (rootView != null) {
            atualizarContadores(itens)
            if (posicaoX != null && posicaoY != null) moverPara(posicaoX, posicaoY)
            return
        }

        val (larguraTela, alturaTela) = obterDimensoesTela()
        val horizontalRef = maxOf(larguraTela, alturaTela)
        val verticalRef = minOf(larguraTela, alturaTela)

        lockedWidth = larguraPara(horizontalRef)
        lockedHeight = alturaPara(verticalRef)
        tamanhoIconePx = tamanhoIconePara(horizontalRef)

        // O OverlayService posiciona o conjunto no hide; sem posição
        // informada, mantém o comportamento antigo (direita, centrado).
        painelX = (posicaoX ?: (larguraTela - lockedWidth)).coerceAtLeast(0)
        painelY = (posicaoY ?: ((alturaTela - lockedHeight) / 2)).coerceAtLeast(0)

        val root = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(lockedWidth, lockedHeight)
        }

        // 1. Moldura compacta externa
        val molduraImage = ImageView(context).apply {
            setImageResource(R.drawable.painel_contador_estrelado)
            scaleType = ImageView.ScaleType.FIT_XY
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        root.addView(molduraImage)

        // 2. Área interna útil dentro da moldura. A margem lateral é
        // calculada pela linha mais larga (ícone + " : " + 9 dígitos),
        // para o bloco inteiro ficar centralizado sem desalinhar os
        // ícones entre si.
        val larguraTextoMaxima = (12 * 7.8f * context.resources.displayMetrics.density).toInt()
        val margemLateral = ((lockedWidth - tamanhoIconePx - larguraTextoMaxima) / 2)
            .coerceIn((lockedWidth * 0.12f).toInt(), (lockedWidth * 0.22f).toInt())
        val margemTopo = (lockedHeight * 0.10f).toInt()
        val margemBase = (lockedHeight * 0.10f).toInt()

        val linhasLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ).apply {
                // Deslocado para a direita, dentro da parte azul
                // (v2.19): margem esquerda maior, sem centralizar e
                // sem encostar/vazar na borda esquerda.
                // Contido na caixa azul (v2.32): margens laterais
                // proporcionais à moldura, ícones e números dentro
                // da área azul interna, sem encostar nas bordas.
                setMargins(
                    (lockedWidth * 0.24f).toInt(), margemTopo,
                    (lockedWidth * 0.20f).toInt(), margemBase
                )
            }
        }

        listaContainer = linhasLayout
        root.addView(linhasLayout)

        preencherLinhas(itens)

        val tipoOverlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            lockedWidth,
            lockedHeight,
            tipoOverlay,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.START or Gravity.TOP
            x = painelX
            y = painelY
        }

        rootView = root
        layoutParams = params
        windowManager.addView(root, params)
    }

    private fun preencherLinhas(itens: List<ContadorItem>) {
        val container = listaContainer ?: return
        container.removeAllViews()
        itensConfigPorId.clear()
        textViewsPorId.clear()
        separadoresPorId.clear()

        val tamanhoIcone = tamanhoIconePx

        itens.forEach { item ->
            itensConfigPorId[item.id] = item

            val linha = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (lockedHeight * 0.012f).toInt().coerceAtLeast(4)
                }
            }

            val imgIcone = ImageView(context).apply {
                setImageResource(item.iconeResId)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(tamanhoIcone, tamanhoIcone)
            }

            val txtSeparador = TextView(context).apply {
                text = " : "
                setTextColor(Color.parseColor("#FFE89E"))
                textSize = 13f
                typeface = Typeface.MONOSPACE
                // Invisível (não GONE) até o recurso ser obtido, para o
                // empilhamento não se deslocar quando o número aparece.
                visibility = if (item.valor > 0) View.VISIBLE else View.INVISIBLE
            }

            val txtValor = TextView(context).apply {
                text = formatarValor(item.valor, item.maxDigitos)
                setTextColor(Color.WHITE)
                textSize = 13f
                typeface = Typeface.MONOSPACE
                // Alinhado ao ícone (v2.33): número logo após os dois
                // pontos, uma linha só, sem flutuar p/ direita/quebrar.
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                maxLines = 1
                setSingleLine(true)
                setShadowLayer(4f, 0f, 0f, Color.BLACK)
                visibility = if (item.valor > 0) View.VISIBLE else View.INVISIBLE
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }

            textViewsPorId[item.id] = txtValor
            separadoresPorId[item.id] = txtSeparador

            linha.addView(imgIcone)
            linha.addView(txtSeparador)
            linha.addView(txtValor)
            container.addView(linha)
        }
    }

    fun atualizarContadores(itens: List<ContadorItem>) {
        if (textViewsPorId.size != itens.size || itens.any { it.id !in textViewsPorId }) {
            preencherLinhas(itens)
            return
        }

        itens.forEach { item ->
            itensConfigPorId[item.id] = item
            textViewsPorId[item.id]?.apply {
                val novo = formatarValor(item.valor, item.maxDigitos)
                if (text.toString() != novo) text = novo
                visibility = if (item.valor > 0) View.VISIBLE else View.INVISIBLE
            }
            separadoresPorId[item.id]?.visibility =
                if (item.valor > 0) View.VISIBLE else View.INVISIBLE
        }
    }

    fun atualizarValorUnico(id: String, novoValor: Int) {
        val maxDigitos = itensConfigPorId[id]?.maxDigitos ?: 5
        textViewsPorId[id]?.apply {
            text = formatarValor(novoValor, maxDigitos)
            visibility = if (novoValor > 0) View.VISIBLE else View.INVISIBLE
        }
        separadoresPorId[id]?.visibility =
            if (novoValor > 0) View.VISIBLE else View.INVISIBLE
    }

    /** Move a moldura junto com o conjunto arrastado pelo mascote. */
    fun moverPara(x: Int, y: Int) {
        painelX = x.coerceAtLeast(0)
        painelY = y.coerceAtLeast(0)
        val view = rootView ?: return
        val params = layoutParams ?: return
        params.x = painelX
        params.y = painelY
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Exception) {
        }
    }

    fun aplicarTravaTamanho() {
        val view = rootView ?: return
        val params = layoutParams ?: return
        if (isSizeLocked && lockedWidth > 0 && lockedHeight > 0) {
            params.width = lockedWidth
            params.height = lockedHeight
            params.gravity = Gravity.START or Gravity.TOP
            params.x = painelX
            params.y = painelY
            try {
                windowManager.updateViewLayout(view, params)
            } catch (_: Exception) {
            }
        }
    }

    private fun formatarValor(valor: Int, maxDigitos: Int): String {
        val digitos = maxDigitos.coerceIn(1, 9)
        val limiteMaximo = when (digitos) {
            9 -> 999999999
            8 -> 99999999
            7 -> 9999999
            6 -> 999999
            else -> 99999
        }
        val limitado = valor.coerceIn(0, limiteMaximo)
        // Ouro (9 dígitos) em unidade de milhar (v2.32): 184k,
        // 1,500k — sem kk e sem número gigante na caixa.
        if (digitos == 9 && limitado >= 1000) {
            return String.format(Locale.US, "%,dk", limitado / 1000)
        }
        // Sem zeros à esquerda (v2.24): 5, 10, 15... direto.
        return String.format(Locale.US, "%,d", limitado)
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
        rootView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        rootView = null
        layoutParams = null
        listaContainer = null
        itensConfigPorId.clear()
        textViewsPorId.clear()
        separadoresPorId.clear()
    }
}

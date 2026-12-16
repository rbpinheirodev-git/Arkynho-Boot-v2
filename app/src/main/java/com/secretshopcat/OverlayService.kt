package com.secretshopcat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.CheckBox
import android.util.TypedValue
import android.widget.EditText
import android.text.TextUtils
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ImageSpan
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.opencv.android.OpenCVLoader
import org.opencv.core.MatOfByte
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val BG = 0xF00A1328.toInt()
private const val PANEL = 0xFF111F3D.toInt()
private const val ACCENT = 0xFF3B82F6.toInt()
private const val TEXT = 0xFFDBE7FF.toInt()
private const val MUTED = 0xFF7F93B8.toInt()
private const val GOLD = 0xFFFFD666.toInt()
private const val OK = 0xFF7EE2A8.toInt()
private const val BAD = 0xFFFF8DA1.toInt()

class OverlayService : Service() {
    companion object {
        @Volatile var running = false
    }

    private lateinit var wm: WindowManager
    private lateinit var settings: Settings
    private val ui = Handler(Looper.getMainLooper())

    private var projection: MediaProjection? = null
    private var capturer: Capturer? = null
    private var models: Map<Item, Mat> = emptyMap()
    private var screens: Map<String, Mat> = emptyMap()

    private var botThread: Thread? = null
    @Volatile private var stopFlag = false
    @Volatile private var activeBot: Bot? = null
    @Volatile private var working = false
    @Volatile private var looking = false

    // views — the root IS the panel (a LinearLayout, the original itu's
    // bot structure). No FrameLayout wrapper, no complete background image,
    // no fixed aspect ratio: separate images + real views only.
    private lateinit var root: LinearLayout
    private var typing = false
    private lateinit var rootParams: WindowManager.LayoutParams
    private lateinit var status: TextView
    private lateinit var stats: TextView
    // Grade 2x2 dos contadores (rodando): caixa + 4 números (os ícones
    // são ImageViews fixos, só os números mudam a cada refreshStats).
    private lateinit var countersBox: LinearLayout
    private lateinit var counterBooks: TextView
    private lateinit var counterMedals: TextView
    private lateinit var counterFriends: TextView
    private lateinit var counterStones: TextView
    private lateinit var settingsBox: LinearLayout
    private lateinit var settingsScroll: ScrollView
    // Janela de opções (novo layout v2.13): o painel principal fecha e
    // as opções abrem no mesmo lugar (centralizado), com o template
    // novo (opcoes_template.png), botão Confirmar e as configurações
    // rolando dentro da moldura. Só existe enquanto aberta.
    private lateinit var optionsRoot: FrameLayout
    private lateinit var optionsParams: WindowManager.LayoutParams
    private lateinit var confirmBtn: TextView
    private var optionsAdded = false
    // Novo layout de hide: mascote andando no lugar + moldura de
    // contagem colada à direita dele. Substitui por completo a bolha
    // antiga que andava e saía do lugar. O conjunto abre ao ocultar
    // (parado ou rodando), fecha ao voltar ao painel e pode ser
    // arrastado pelo mascote; ao entrar no hide, volta para a mesma
    // posição em que a animação antiga costumava ficar (canto superior
    // esquerdo, x/y = 8dp).
    private var contadorOverlay: ArkynhoContadorOverlay? = null
    private var mascoteOverlay: ArkynhoMascoteOverlay? = null
    private var conjuntoX = 0
    private var conjuntoY = 0
    private lateinit var startBtn: TextView
    private lateinit var lookBtn: TextView
    private lateinit var stonesInput: EditText
    private lateinit var stonesNote: TextView
    private lateinit var goalBookInput: EditText
    private lateinit var goalMedalInput: EditText
    private lateinit var goldInput: EditText
    private var typingView: EditText? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // Responsividade do painel: lado maior de referência (aparelho do
    // Ronald, 2712px em paisagem). Em telas iguais ou maiores o painel
    // mantém exatamente o tamanho de referência (não cresce); em telas
    // menores ele encolhe proporcionalmente e uiScale (< 1) reduz
    // textos e detalhes na mesma proporção, para caber sem cortar.
    private val REFERENCE_LONG_SIDE_PX = 2712
    private var uiScale = 1f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (running) return START_NOT_STICKY
        val code = intent?.getIntExtra("code", 0) ?: 0
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>("data")
        if (data == null) { stopSelf(); return START_NOT_STICKY }

        if (android.os.Build.VERSION.SDK_INT >= 29) {
            startForeground(1, notification(), android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, notification())
        }
        if (!OpenCVLoader.initLocal()) { stopSelf(); return START_NOT_STICKY }

        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        settings = Settings(this)
        Lang.code = settings.lang ?: "en"

        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = mpm.getMediaProjection(code, data)
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { ui.post { setStatus(tr("st_capture_ended"), BAD); shutdown() } }
        }, ui)
        projection = mp
        capturer = Capturer(this, mp, settings)

        try { loadModels() } catch (e: Throwable) { stopSelf(); return START_NOT_STICKY }
        // UI inicial isolada (v2.34): falha ao montar overlay não
        // derruba o APK; encerra o serviço de forma limpa.
        try { buildUi() } catch (e: Throwable) { stopSelf(); return START_NOT_STICKY }
        running = true
        setStatus(tr("st_open_shop"), MUTED)
        return START_NOT_STICKY
    }

    // ---------------------------------------------------------------- setup

    private fun notification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("cat", "Arkynho Boot", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, "cat")
            .setContentTitle(tr("notif_title"))
            .setContentText(tr("notif_text"))
            .setSmallIcon(R.drawable.cat)
            .build()
    }

    private fun readModel(name: String): Mat {
        val bytes = assets.open("modelos/$name").use { it.readBytes() }
        val m = MatOfByte(*bytes)
        val img = Imgcodecs.imdecode(m, Imgcodecs.IMREAD_COLOR)
        m.release()
        return img
    }

    private fun loadModels() {
        models = ITEMS.associateWith { readModel(it.file) }
        val s = HashMap<String, Mat>()
        s["shop"] = readModel("loja_renovar.png")
        s["top"] = readModel("moeda_topo.png")
        s["confirm"] = readModel("dialogo_confirmar.png")
        s["buy"] = readModel("dialogo_comprar.png")
        for (item in ITEMS) if (item.priceThreshold != null) {
            s["price_${item.key}"] = readModel("preco_${if (item.key == "bookmark") "marca" else "medalha"}.png")
            s["dialog_price_${item.key}"] = readModel("janela_preco_${if (item.key == "bookmark") "marca" else "medalha"}.png")
        }
        screens = s
    }

    // ---------------------------------------------------------------- UI

    private fun pill(color: Int, radius: Int = 3): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    /** Vertical gradient with rounded corners, from the web prototype's styles.css. */
    private fun grad(colors: IntArray, radius: Int = 3): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors).apply { cornerRadius = dp(radius).toFloat() }

    // Gradients from the web prototype (styles.css): panel background and the
    // red "stop" state. (The buttons now use the ornate button images.)
    private val BTN_STOP_GRAD = intArrayOf(0xFFE0566F.toInt(), 0xFFB23A55.toInt())
    private val PANEL_GRAD = intArrayOf(0xFF284C6F.toInt(), 0xFF0D2743.toInt(), 0xFF0B2037.toInt())

    private fun label(text: String, size: Float = 12f, color: Int = TEXT, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text; setTextSize(TypedValue.COMPLEX_UNIT_DIP, size); setTextColor(color)
            typeface = if (bold) Typeface.create(Typeface.SERIF, Typeface.BOLD) else Typeface.SERIF
        }

    /** Clareia uma cor misturando-a com branco (0 = original, 1 = branco). */
    private fun lighten(color: Int, frac: Float): Int {
        val r = Color.red(color); val g = Color.green(color); val b = Color.blue(color)
        return Color.rgb(
            (r + (255 - r) * frac).toInt(),
            (g + (255 - g) * frac).toInt(),
            (b + (255 - b) * frac).toInt())
    }

    /** Bottom-button background com efeito de vidro: gradiente vertical
        com brilho no topo (cor clareada) e transparência controlada
        (alfa 90% no topo, 95% embaixo, para o fundo aparecer de leve),
        cantos arredondados e borda fina com reflexo sutil. O raio e a
        borda acompanham uiScale (telas menores). */
    private fun bottomBtnBg(fill: Int, border: Int): GradientDrawable {
        val top = lighten(fill, 0.45f)
        val topA = Color.argb(0xE6, Color.red(top), Color.green(top), Color.blue(top))
        val botA = Color.argb(0xF2, Color.red(fill), Color.green(fill), Color.blue(fill))
        return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(topA, botA)).apply {
            cornerRadius = (dp(12) * uiScale).toFloat()
            setStroke(maxOf(1, (dp(1) * uiScale).toInt()), border)
        }
    }

    private fun check(text: String, checked: Boolean, onChange: (Boolean) -> Unit) = CheckBox(this).apply {
        this.text = text; setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f); setTextColor(TEXT)
        buttonTintList = ColorStateList.valueOf(GOLD)
        isChecked = checked
        setOnCheckedChangeListener { _, v -> onChange(v) }
    }

    /** Ícone do layout contador correspondente a cada item das opções. */
    private fun iconeContador(item: Item): Int = when (item.key) {
        "bookmark" -> R.drawable.counter_bookmark
        "medal" -> R.drawable.counter_mystic
        else -> R.drawable.counter_friendship
    }

    /** Célula da lista horizontal das opções: só o ícone (sem nome),
        no mesmo tamanho que ele tem no layout contador. Nos itens de
        compra, tocar alterna a seleção — selecionado fica com borda
        dourada, ícone vivo e um "✓" embaixo; desmarcado fica apagado.
        A célula das pedras celestes não é seleção: tocar nela leva ao
        campo de quantidade logo abaixo. */
    private fun celulaIconeOpcoes(
        iconeRes: Int,
        tamanhoIcone: Int,
        descricao: String,
        selecionadoInicial: Boolean?,
        aoTocar: (() -> Boolean?)?
    ): View {
        val celula = LinearLayout(this).apply {
            // Ícone com a marca de seleção ao lado direito (v2.15).
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(4), dp(4), dp(2))
            contentDescription = descricao
            isClickable = true
        }
        val icone = ImageView(this).apply {
            setImageResource(iconeRes)
            scaleType = ImageView.ScaleType.FIT_CENTER
            // Compensa a largura da marca à direita (v2.25): o ícone
            // fica visualmente centrado na caixa, não puxado p/ esquerda.
            layoutParams = LinearLayout.LayoutParams(tamanhoIcone, tamanhoIcone).apply {
                marginStart = dp(11)
            }
        }
        val marca = TextView(this).apply {
            text = "✓"
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
            setTextColor(GOLD)
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            setShadowLayer(3f, 0f, 1f, Color.BLACK)
            layoutParams = LinearLayout.LayoutParams(dp(22), -1)
        }
        fun aplicarEstado(selecionado: Boolean?) {
            icone.alpha = if (selecionado == false) 0.35f else 1f
            marca.visibility = if (selecionado == true) View.VISIBLE else View.INVISIBLE
            celula.background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = dp(12).toFloat()
                if (selecionado == true) setStroke(dp(2), GOLD)
                else if (selecionado == false) setStroke(dp(1), MUTED)
            }
        }
        aplicarEstado(selecionadoInicial)
        celula.addView(icone)
        celula.addView(marca)
        celula.setOnClickListener {
            val novoEstado = aoTocar?.invoke()
            if (novoEstado != null) aplicarEstado(novoEstado)
        }
        return celula
    }

    /** Lista horizontal de ícones das opções (sem nomes): os 3 itens
        de compra selecionáveis + pedras celestes, reaproveitando os
        ícones do layout contador no mesmo tamanho. */
    private fun listaIconesOpcoes(tamanhoIcone: Int): View {
        val linha = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        for (item in ITEMS) {
            val celula = celulaIconeOpcoes(
                iconeRes = iconeContador(item),
                tamanhoIcone = tamanhoIcone,
                descricao = item.label,
                selecionadoInicial = settings.itemOn(item)
            ) {
                val novo = !settings.itemOn(item)
                settings.setItem(item, novo)
                novo
            }
            linha.addView(celula, LinearLayout.LayoutParams(0, -2, 1f).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
        // Skystone saiu da linha de botões (v2.15): virou caixa de
        // input abaixo, ao lado da caixa de Gold, para não parecer
        // mais um botão clicável.
        return linha
    }

    private fun layoutParams(): WindowManager.LayoutParams = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(8); y = dp(8) }

    /** Lets a view drag the window; a short press without movement counts as a tap.
        A tap is judged by time + distance, so a finger that wobbles a little
        still counts as a tap (the old 4dp latch swallowed taps). */
    private fun makeDraggable(handle: View, params: WindowManager.LayoutParams, target: View, onTap: (() -> Unit)? = null, onMoved: (() -> Unit)? = null, onDown: (() -> Unit)? = null) {
        var sx = 0f; var sy = 0f; var px = 0; var py = 0
        var downTime = 0L; var maxDx = 0; var maxDy = 0
        handle.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = e.rawX; sy = e.rawY; px = params.x; py = params.y; downTime = e.eventTime; maxDx = 0; maxDy = 0; onDown?.invoke(); true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - sx).toInt(); val dy = (e.rawY - sy).toInt()
                    maxDx = maxOf(maxDx, Math.abs(dx)); maxDy = maxOf(maxDy, Math.abs(dy))
                    if (maxDx > dp(8) || maxDy > dp(8)) {
                        // Clamp na tela (v2.34): janela nunca sai dos
                        // limites visíveis, em qualquer aparelho.
                        val dm = resources.displayMetrics
                        params.x = (px + dx).coerceIn(0, maxOf(0, dm.widthPixels - target.width))
                        params.y = (py + dy).coerceIn(0, maxOf(0, dm.heightPixels - target.height))
                        try { wm.updateViewLayout(target, params) } catch (_: Throwable) {}
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val quick = e.eventTime - downTime < 600
                    try {
                        if (quick && maxDx <= dp(10) && maxDy <= dp(10)) onTap?.invoke() else onMoved?.invoke()
                    } catch (_: Throwable) {}
                    true
                }
                else -> false
            }
        }
    }

    private fun buildUi() {
        // --- painel estruturado (moldura estrelada, base e0f4897c com bordas
        // transparentes): a imagem já traz o gato, o título "Arkynho Boot"
        // e a barra "opções | ocultar | sair" desenhados. As áreas brancas
        // das bordas foram removidas (canal alfa), então o jogo aparece
        // através delas. NÃO há views de título, gato ou barra por cima —
        // só áreas de toque invisíveis sobre a barra desenhada, e a caixa
        // de texto transparente (para não cobrir a arte). Os botões
        // inferiores ficam ATRÁS da imagem (a imagem é a camada de cima),
        // alinhados aos retângulos marcados no mapa. Como a imagem é opaca
        // na região dos botões (céu estrelado), eles ficam cobertos por ela
        // e só a área de toque permanece — se o Ronald mandar a imagem com
        // os botões desenhados/recortados, eles aparecem alinhados às
        // bordas. Tamanho travado (44% do lado maior) com a proporção da
        // imagem (1184x863), para o FIT_XY não deformar a moldura ao girar.
        // As opções abrem no lugar do painel (janela própria, centralizada);
        // ao ocultar, quem aparece é o novo conjunto mascote + contador.
        val dm = resources.displayMetrics
        val longSide = maxOf(dm.widthPixels, dm.heightPixels)
        // Responsividade: o painel usa 44% do lado maior, mas travado no
        // tamanho de referência (2712px de lado maior). Em telas maiores
        // ele não cresce; em telas menores encolhe proporcionalmente e
        // uiScale reduz textos/detalhes na mesma proporção.
        val effLongSide = minOf(longSide, REFERENCE_LONG_SIDE_PX)
        // Painel menor (v2.17, retângulo vermelho do Ronald): 36% do
        // lado maior em vez de 44%; uiScale acompanha e encolhe textos.
        val lockedWidth = (effLongSide * 0.36f).toInt()
        uiScale = minOf(1f, lockedWidth.toFloat() / (REFERENCE_LONG_SIDE_PX * 0.44f))
        val lockedHeight = (lockedWidth * 832 / 1184).toInt()
        // Limites da área interna (céu estrelado, dentro da moldura).
        val innerLeft = (lockedWidth * 0.135f).toInt()
        val innerTop = (lockedHeight * 0.145f).toInt()
        val innerBottom = (lockedHeight * 0.185f).toInt()
        val innerWidth = (lockedWidth - innerLeft * 2).coerceAtLeast(1)
        val innerHeight = (lockedHeight - innerTop - innerBottom).coerceAtLeast(1)

        root = Panel(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.TRANSPARENT) }
        val frame = FrameLayout(this).apply { setBackgroundColor(Color.TRANSPARENT) }
        root.addView(frame, LinearLayout.LayoutParams(-1, -1))
        // 5. Botões inferiores REAIS, alinhados às BORDAS EXTERNAS das
        // molduras douradas da nova imagem (sem os mascotes alados, que
        // voltam depois). Molduras medidas na imagem: esquerda
        // x206-590, direita x600-984, ambas y562-659 (retângulo da
        // moldura, sem os losangos). Os dois botões são NIVELADOS — mesmo
        // tamanho (x 17,4-49,8% e 50,7-83,1%, y 67,5-79,2%) — e com
        // CANTOS ARREDONDADOS (raio 12dp) para acompanhar o estilo
        // arredondado das molduras. Efeito de vidro: gradiente com
        // brilho no topo e transparência controlada (ver bottomBtnBg),
        // texto branco com sombra para manter a legibilidade. Criados e
        // adicionados ANTES da imagem de fundo, para ficarem ATRÁS dela
        // (a imagem é a camada de cima e suas molduras ficam por cima
        // dos botões). Borda fina (1dp). Kyuu! azul celeste brilhante;
        // Espiar azul vivo. Tamanhos de texto acompanham uiScale
        // (responsividade por tamanho de tela).
        startBtn = label(tr("start"), 11f * uiScale, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = bottomBtnBg(0xFF00BFFF.toInt(), 0xFFF5C26B.toInt())
            setShadowLayer(2f, 0f, 1f, Color.BLACK)
            setOnClickListener { toggleRun() }
        }
        lookBtn = label(tr("look"), 11f * uiScale, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = bottomBtnBg(0xFF5B8DEF.toInt(), 0xFFB8C7D9.toInt())
            setShadowLayer(2f, 0f, 1f, Color.BLACK)
            setOnClickListener { look() }
        }
        frame.addView(startBtn, FrameLayout.LayoutParams((0.324f * lockedWidth).toInt(), (0.117f * lockedHeight).toInt()).apply {
            leftMargin = (0.174f * lockedWidth).toInt(); topMargin = (0.675f * lockedHeight).toInt()
        })
        frame.addView(lookBtn, FrameLayout.LayoutParams((0.324f * lockedWidth).toInt(), (0.117f * lockedHeight).toInt()).apply {
            leftMargin = (0.507f * lockedWidth).toInt(); topMargin = (0.675f * lockedHeight).toInt()
        })
        // 1. Moldura estrelada de fundo (preenche o painel inteiro, POR
        // CIMA dos botões inferiores).
        frame.addView(ImageView(this).apply {
            setImageResource(R.drawable.moldura_estrelada_base)
            scaleType = ImageView.ScaleType.FIT_XY
            setBackgroundColor(Color.TRANSPARENT)
        }, FrameLayout.LayoutParams(-1, -1))
        // 2. Alça de arrastar invisível sobre o título (o título é parte
        // da imagem; a alça só serve para arrastar o painel).
        val headerH = (innerHeight * 0.22f).toInt()
        val dragHandle = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT); isClickable = true
        }
        frame.addView(dragHandle, FrameLayout.LayoutParams(innerWidth, headerH).apply {
            leftMargin = innerLeft; topMargin = innerTop
        })
        // 3. Abas invisíveis sobre a barra desenhada na imagem ("opções |
        // ocultar | sair", medidos na imagem: opções 32,6-47,5%, ocultar
        // 52,3-66,9%, sair 73,2-82,9%; texto em y 36,5-41,1%). Áreas com
        // folga para o toque, sem nenhum visual próprio.
        fun tabArea(x0: Float, x1: Float, y0: Float, y1: Float, onTap: () -> Unit) = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = true
            setOnClickListener { onTap() }
        }.also {
            frame.addView(it, FrameLayout.LayoutParams(((x1 - x0) * lockedWidth).toInt(), ((y1 - y0) * lockedHeight).toInt()).apply {
                leftMargin = (x0 * lockedWidth).toInt()
                topMargin = (y0 * lockedHeight).toInt()
            })
        }
        tabArea(0.31f, 0.50f, 0.34f, 0.42f) { toggleOptions() }
        tabArea(0.50f, 0.70f, 0.34f, 0.42f) { showPanel(false) }
        tabArea(0.70f, 0.86f, 0.34f, 0.42f) { if (working) stopFlag = true; shutdown() }
        // 4. Caixa de texto (status + contadores), TRANSPARENTE e ESTÁTICA
        // (sem rolagem — o texto fica fixo dentro da área). Abaixada um
        // pouco (46% da altura interna) para não encostar no rabinho.
        val boxTop = innerTop + (innerHeight * 0.44f).toInt()
        val boxH = (innerHeight * 0.35f).toInt().coerceAtLeast(dp(36))
        val boxX = (innerWidth * 0.08f).toInt()
        val boxInner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        status = TextView(this).apply {
            text = ""; setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12f * uiScale); gravity = Gravity.CENTER
            setPadding((dp(12) * uiScale).toInt(), (dp(8) * uiScale).toInt(), (dp(12) * uiScale).toInt(), (dp(8) * uiScale).toInt())
            setShadowLayer(3f, 0f, 1f, Color.BLACK)
            maxLines = 4
        }
        stats = TextView(this).apply {
            text = ""; setTextColor(GOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f * uiScale); gravity = Gravity.CENTER
            setPadding((dp(12) * uiScale).toInt(), 0, (dp(12) * uiScale).toInt(), (dp(8) * uiScale).toInt())
            setShadowLayer(3f, 0f, 1f, Color.BLACK)
            maxLines = 2
        }
        // Grade 2x2 dos contadores (só visível rodando, no lugar dos
        // alertas). Parado, fica GONE e a caixa mostra status + stats
        // como antes (layout parado intacto). A grade preenche a caixa
        // e centraliza as 2 linhas verticalmente; cada linha tem 2
        // células de metade da largura (weight 1) com o conteúdo
        // centralizado na metade, então as duas linhas compartilham as
        // mesmas colunas (a coluna da direita fica alinhada) e o
        // espaçamento fica distribuído, sem aperto.
        countersBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        val (row1, booksNum, medalsNum) = counterRow(R.drawable.counter_bookmark, R.drawable.counter_mystic)
        val (row2, friendsNum, stonesNum) = counterRow(R.drawable.counter_friendship, R.drawable.counter_skystone)
        counterBooks = booksNum; counterMedals = medalsNum
        counterFriends = friendsNum; counterStones = stonesNum
        countersBox.addView(row1, LinearLayout.LayoutParams(-1, -2))
        countersBox.addView(row2, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = (dp(6) * uiScale).toInt()
        })
        boxInner.addView(status, LinearLayout.LayoutParams(-1, -2))
        boxInner.addView(stats, LinearLayout.LayoutParams(-1, -2))
        boxInner.addView(countersBox, LinearLayout.LayoutParams(-1, -1))
        frame.addView(boxInner, FrameLayout.LayoutParams((innerWidth - boxX * 2).coerceAtLeast(1), boxH).apply {
            leftMargin = innerLeft + boxX; topMargin = boxTop
        })
        // Janela: tamanho travado, iniciando no canto superior
        // esquerdo (v2.15; antes iniciava no centro). Arrastar continua
        // funcionando durante a sessão.
        rootParams = layoutParams().apply {
            width = lockedWidth; height = lockedHeight
            // Canto superior esquerdo também em retrato (v2.16):
            // gravidade explícita no topo/início, sem centralizar.
            gravity = Gravity.TOP or Gravity.START
            x = dp(8); y = dp(8)
        }
        makeDraggable(dragHandle, rootParams, root, null) { settings.panelX = rootParams.x; settings.panelY = rootParams.y }



        settingsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // Sem fundo aqui: o template das opções (opcoes_template.png)
            // é o fundo da janela, então a moldura fica fixa enquanto as
            // configurações rolam dentro da área dela. Só um respiro
            // embaixo para o último item não colar no fim da rolagem.
            // Respiro lateral (v2.18): ícones dos itens não colam na
            // borda esquerda nem parecem cortados.
            setPadding(dp(10), 0, dp(10), dp(12))
        }
        // Título das opções, como no rascunho: dourado centralizado, rola junto com a lista.
        settingsBox.addView(label("CONFIGURAÇÕES", 12f, 0xFFFFF3C4.toInt(), true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(16))
        })
        // Sem nomes: lista horizontal só com os ícones do layout
        // contador, no mesmo tamanho que têm lá (3 itens selecionáveis
        // + pedras celestes). O campo de quantidade vem logo abaixo.
        // Tamanho aprovado dos ícones das Opções (97px na referência);
        // a redução da v2.15 vale só para o contador do hide.
        val tamanhoIconeOpcoes = (longSide * 0.026f).toInt().coerceAtLeast(22)
        settingsBox.addView(listaIconesOpcoes(tamanhoIconeOpcoes), LinearLayout.LayoutParams(-1, -2))
        stonesInput = EditText(this).apply {
            setText(settings.stones.toString())
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
            setTextColor(GOLD)
            setHintTextColor(MUTED)
            hint = "-"
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            inputType = InputType.TYPE_CLASS_NUMBER
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            gravity = Gravity.CENTER
            filters = arrayOf(InputFilter.LengthFilter(6))
            setBackgroundResource(R.drawable.bg_arky_input)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setSelectAllOnFocus(true)
            toqueLimpoParaDigitar(this)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) { finishTyping(); true } else false
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                override fun afterTextChanged(s: Editable?) { showStonesNote() }
            })
        }
        // Skystone e Gold como caixas de input lado a lado (v2.15), do
        // tamanho das caixas de "parar antes (opcional)", cada uma com
        // seu ícone. Gold vazio = sem limite de ouro na run.
        goldInput = goalField(settings.goldLimit, 9)
        settingsBox.addView(label("Quantidade por: ", 12f), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        val recursosRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((input, iconeRes, descricao) in listOf(
            Triple(stonesInput, R.drawable.counter_skystone, ":"),
            Triple(goldInput, R.drawable.counter_gold, ":")
        )) {
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
            }
            // Texto descritivo com o ícone (v2.18), no padrão dos
            // rótulos de "parar antes (opcional)".
            val cabecalho = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            cabecalho.addView(ImageView(this).apply {
                setImageResource(iconeRes)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = descricao
            }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(4) })
            val rotulo = label(descricao, 11f, MUTED).apply { setSingleLine(true) }
            cabecalho.addView(rotulo)
            col.addView(cabecalho, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
            if (input === goldInput) {
                // Ouro a partir de 1 milhão em formato compacto na
                // descrição (v2.20): 1kk, 1.5kk etc.
                fun atualizarRotuloGold() {
                    val v = goldInput.text.toString().toLongOrNull() ?: 0L
                    rotulo.text = if (v >= 1_000_000L) {
                        // Unidade de milhar (v2.32): 1,500k em vez de kk.
                        ": " + String.format(java.util.Locale.US, "%,dk", v / 1000)
                    } else descricao
                }
                goldInput.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
                    override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
                    override fun afterTextChanged(s: Editable?) { atualizarRotuloGold() }
                })
                atualizarRotuloGold()
            }
            input.setSingleLine(true)
            // Mesmo tamanho das caixas de "parar antes" (v2.18).
            col.addView(input, LinearLayout.LayoutParams(-1, -2))
            recursosRow.addView(col, LinearLayout.LayoutParams(0, -2, 1f).apply { if (input === stonesInput) marginEnd = dp(6) })
        }
        settingsBox.addView(recursosRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        stonesNote = label("", 11f, MUTED).apply { gravity = Gravity.END }
        settingsBox.addView(stonesNote)
        settingsBox.addView(label(tr("goal_title"), 12f), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        goalBookInput = goalField(settings.goalBookmark)
        goalMedalInput = goalField(settings.goalMedal)
        val goalRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((input, iconeRes) in listOf(
            goalBookInput to R.drawable.counter_bookmark,
            goalMedalInput to R.drawable.counter_mystic
        )) {
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val cabecalho = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            cabecalho.addView(ImageView(this).apply {
                setImageResource(iconeRes)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(4) })
            cabecalho.addView(label(":", 11f, MUTED))
            col.addView(cabecalho, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
            col.addView(input, LinearLayout.LayoutParams(-1, -2))
            goalRow.addView(col, LinearLayout.LayoutParams(0, -2, 1f).apply { if (input === goalBookInput) marginEnd = dp(6) })
        }
        settingsBox.addView(goalRow, LinearLayout.LayoutParams(-1, -2))
        settingsBox.addView(label(tr("goal_note"), 11f, MUTED))
        settingsBox.addView(check(tr("opt_auto"), settings.auto) { settings.auto = it })
        settingsBox.addView(check(tr("opt_stretch"), settings.stretch) { settings.stretch = it })
        settingsBox.addView(check(tr("opt_slow"), settings.slow) { settings.slow = it })
        settingsBox.addView(check(tr("opt_safe"), settings.safeMode) { settings.safeMode = it })
        settingsBox.addView(label(tr("opt_safe_note"), 11f, MUTED))
        // Janela de opções (v2.13): o template novo (opcoes_template.png)
        // já traz a moldura dourada, o cabeçalho e a área de conteúdo,
        // então o ScrollView fica transparente por cima dele (sem o
        // 9-patch antigo). Barra de rolagem invisível: a lista rola pelo
        // toque, sem barra desenhada. As posições do botão Confirmar e
        // da rolagem são as do mapa (MENU.png) e são aplicadas na abertura,
        // quando o tamanho da janela é travado.
        settingsScroll = OptionsScroll(this).apply {
            addView(settingsBox)
            isVerticalScrollBarEnabled = false
            background = null
        }
        optionsRoot = FrameLayout(this).apply {
            background = null
        }
        optionsRoot.addView(ImageView(this).apply {
            setImageResource(R.drawable.opcoes_template)
            scaleType = ImageView.ScaleType.FIT_XY
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        })
        // Botão Confirmar: volta ao painel principal. O vidro e a borda
        // dourada são os mesmos dos botões do painel. Texto fixo em
        // português, como o título "CONFIGURAÇÕES" da lista.
        confirmBtn = label("Confirmar", 11f * uiScale, Color.WHITE, true).apply {
            // Idêntico ao Kyuu!/Espiar (v2.20): mesma estrutura e
            // estilo de botão do layout parado/rodando — vidro azul
            // celeste, borda dourada fina, cantos arredondados, sem
            // moldura ornamentada por cima.
            // Sem moldura ornamentada (v2.25, pedido do Ronald): a
            // borda do Espiar é desenhada na imagem do painel e não
            // existe como asset separado; a moldura por cima ficava
            // interna/distorcida. Fica o mesmo fundo/borda do Kyuu!.
            background = bottomBtnBg(0xFF00BFFF.toInt(), 0xFFF5C26B.toInt())
            setPadding(0, 0, 0, 0)
            gravity = Gravity.CENTER
            setShadowLayer(2f, 0f, 1f, Color.BLACK)
            setOnClickListener { toggleOptions() }
        }
        optionsRoot.addView(confirmBtn)
        optionsRoot.addView(settingsScroll)
        showStonesNote()

        wm.addView(root, rootParams)
    }

    /** Small number box for an optional goal (empty = no goal). */
    private fun goalField(value: Int, maxDigitos: Int = 6) = EditText(this).apply {
        if (value > 0) setText(value.toString())
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13f)
        setTextColor(GOLD)
        setHintTextColor(MUTED)
        hint = "-"
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        inputType = InputType.TYPE_CLASS_NUMBER
        imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        gravity = Gravity.CENTER
        filters = arrayOf(InputFilter.LengthFilter(maxDigitos))
        setBackgroundResource(R.drawable.bg_arky_input)
        setPadding(dp(6), dp(5), dp(6), dp(5))
        setSelectAllOnFocus(true)
        toqueLimpoParaDigitar(this)
        setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) { finishTyping(); true } else false
        }
    }

    /** Só abre o teclado em toque limpo (v2.27): se o dedo arrastar
        para rolar o menu passando pela caixa, nada de foco/teclado.
        Toque limpo = soltar perto de onde encostou, sem arraste. */
    private fun toqueLimpoParaDigitar(field: EditText) {
        var downX = 0f; var downY = 0f; var downAt = 0L; var arrastou = false
        field.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; downAt = e.eventTime; arrastou = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (dx * dx + dy * dy > dp(12) * dp(12)) arrastou = true
                }
                MotionEvent.ACTION_UP -> {
                    if (!arrastou && e.eventTime - downAt < 400 && !typing) {
                        enableTyping(true, field)
                    }
                }
                MotionEvent.ACTION_CANCEL -> arrastou = true
            }
            false
        }
    }

    private fun saveGoals() {
        settings.goalBookmark = goalBookInput.text.toString().toIntOrNull() ?: 0
        settings.goalMedal = goalMedalInput.text.toString().toIntOrNull() ?: 0
        settings.goldLimit = goldInput.text.toString().toIntOrNull() ?: 0
    }

    /** As opções normalmente nunca tomam o foco (para o jogo ficar com
        ele). Ao digitar, tomam, para o teclado abrir. A janela é a de
        opções (optionsRoot/optionsParams), não mais a sidebar. */
    private fun enableTyping(on: Boolean, field: EditText? = null) {
        if (!optionsAdded || typing == on) return
        typing = on
        if (on) typingView = field ?: stonesInput
        val view = typingView ?: stonesInput
        val flags = optionsParams.flags
        optionsParams.flags = if (on) flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        else flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        wm.updateViewLayout(optionsRoot, optionsParams)
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        if (on) {
            ui.postDelayed({
                if (typing) { view.requestFocus(); imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT) }
            }, 150)
        } else {
            view.clearFocus()
            imm.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }

    /** Saves the typed number (if it is a valid one) and gives focus back to the game. */
    private fun finishTyping() {
        val typed = stonesInput.text.toString().toIntOrNull()
        if (typed != null && typed >= REFRESH_COST) settings.stones = typed
        stonesInput.setText(settings.stones.toString())
        saveGoals()
        enableTyping(false)
        showStonesNote()
    }

    private fun showStonesNote() {
        val typed = stonesInput.text.toString().toIntOrNull()
        stonesNote.text = if (typed == null || typed < REFRESH_COST) tr("need_min", "n" to REFRESH_COST) else tr("refreshes_note", "n" to (typed / REFRESH_COST))
    }

    private inner class Panel(context: Context) : LinearLayout(context) {
        override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
            super.onWindowFocusChanged(hasWindowFocus)
            if (!hasWindowFocus && typing) finishTyping()
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (typing && event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) finishTyping()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    /** O ScrollView das opções: mesmo tratamento de foco / VOLTAR do
        painel, para digitar nos campos numéricos do mesmo jeito. */
    private inner class OptionsScroll(context: Context) : ScrollView(context) {
        override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
            super.onWindowFocusChanged(hasWindowFocus)
            if (!hasWindowFocus && typing) finishTyping()
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean {
            if (typing && event.keyCode == KeyEvent.KEYCODE_BACK) {
                if (event.action == KeyEvent.ACTION_UP) finishTyping()
                return true
            }
            return super.dispatchKeyEvent(event)
        }
    }

    private fun showPanel(show: Boolean) {
        if (show) {
            // Voltar ao painel fecha as opções e o conjunto do hide,
            // para nunca ficarem visíveis ao mesmo tempo.
            setOptionsOpen(false)
            fecharContadorEMascote()
            try { if (root.parent != null) wm.removeView(root) } catch (_: Exception) {}
            try { wm.addView(root, rootParams) } catch (_: Exception) { return }
        } else {
            // Hide: o painel some e entra só o novo conjunto (mascote
            // andando no lugar + moldura de contagem), na mesma posição
            // em que a animação antiga costumava ficar. A bolha antiga
            // que andava e saía do lugar foi removida por completo.
            setOptionsOpen(false)
            try { if (root.parent != null) wm.removeView(root) } catch (_: Exception) {}
            // Rodando: contador + animação. Parado: só a animação
            // no mesmo lugar, sem o contador (v2.19).
            if (working) mostrarConjuntoHide() else mostrarSomenteMascote()
        }
    }

    /** Options open/close. As opções vivem numa janela própria (v2.13):
        quando abrem, o painel principal some e elas aparecem centralizadas
        no mesmo lugar dele, com o template novo e as configurações rolando
        dentro da moldura. Só existem enquanto abertas. */
    private fun toggleOptions() {
        if (optionsAdded) {
            // Fechar as opções volta ao painel principal, no mesmo lugar.
            setOptionsOpen(false)
            showPanel(true)
        } else {
            setOptionsOpen(true)
        }
    }

    private fun setOptionsOpen(open: Boolean) {
        if (open) {
            if (optionsAdded) return
            val dm = resources.displayMetrics
            // Tamanho travado na abertura, para a rotação não redimensionar:
            // altura 96% do lado menor e largura pela proporção do template
            // (786x1280), centralizado no mesmo lugar do painel principal.
            val optH = (minOf(dm.widthPixels, dm.heightPixels) * 0.96f).toInt()
            val optW = (optH * 786f / 1280f).toInt()
            // Posições em fração da janela de opções: botão Confirmar no
            // retângulo verde do mapa (MENU.png); a rolagem foi puxada
            // para cima para ficar contida na caixa interna azul do
            // template, sem passar na frente dos gatinhos dourados com
            // asas da parte de baixo da moldura (eles começam por volta
            // de 82% da altura; a rolagem termina em 81,5%).
            confirmBtn.layoutParams = FrameLayout.LayoutParams(
                (optW * 0.35f).toInt(), (optH * 0.06f).toInt()
            ).apply {
                leftMargin = (optW * 0.43f).toInt()
                topMargin = (optH * 0.24f).toInt()
            }
            settingsScroll.layoutParams = FrameLayout.LayoutParams(
                (optW * 0.72f).toInt(), (optH * 0.49f).toInt()
            ).apply {
                leftMargin = (optW * 0.14f).toInt()
                topMargin = (optH * 0.325f).toInt()
            }
            optionsParams = WindowManager.LayoutParams(
                optW,
                optH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            ).apply {
                // Mesmas coordenadas X/Y do painel no clique (v2.19),
                // inclusive se ele tiver sido arrastado.
                gravity = Gravity.TOP or Gravity.START
                // Mesma posição do painel, contida na tela (v2.34).
                x = rootParams.x.coerceIn(0, maxOf(0, dm.widthPixels - optW))
                y = rootParams.y.coerceIn(0, maxOf(0, dm.heightPixels - optH))
            }
            // Troca no mesmo lugar: o painel principal some e as
            // opções abrem onde ele estava.
            try { if (root.parent != null) wm.removeView(root) } catch (_: Exception) { }
            try {
                wm.addView(optionsRoot, optionsParams)
                optionsAdded = true
            } catch (_: Exception) { }
        } else {
            if (!optionsAdded) return
            if (typing) finishTyping()
            try { wm.removeView(optionsRoot) } catch (_: Exception) { }
            optionsAdded = false
            // Não reabre o painel aqui: quem fecha decide para onde vai
            // (Confirmar / aba voltam ao painel; iniciar ou ocultar não).
        }
    }

    private fun setStatus(text: String, color: Int = TEXT) {
        // Rodando: sem alertas na caixa (só os contadores 2/2/1). A
        // mensagem final da run aparece quando ela termina, quando
        // working já é false e o status volta a ser visível.
        if (working) return
        status.text = text; status.setTextColor(color)
    }

    private fun setRunningUi(on: Boolean) {
        startBtn.text = tr(if (on) "stop" else "start")
        // Kyuu! parado é azul celeste vívido com texto branco; rodando
        // ("parar") vira vermelho com texto branco, para o estado ler de
        // relance. A borda dourada é a mesma nos dois estados.
        startBtn.background = bottomBtnBg(
            if (on) 0xFFFF5252.toInt() else 0xFF00BFFF.toInt(), 0xFFF5C26B.toInt())
        startBtn.setTextColor(Color.WHITE)
        // Rodando: a caixa mostra só a grade de contadores (2x2), sem os
        // alertas de status. Parado: volta ao status + stats de antes.
        if (::countersBox.isInitialized) {
            countersBox.visibility = if (on) View.VISIBLE else View.GONE
            status.visibility = if (on) View.GONE else View.VISIBLE
            stats.visibility = if (on) View.GONE else View.VISIBLE
        }
        if (on) setOptionsOpen(false)
    }

    /** A count with the item's icon instead of its name, e.g. [bookmark] 5.
        Used in the live stats while the bot runs. */
    private fun itemCountSpan(item: Item, count: Int): CharSequence {
        val d = getDrawable(item.iconRes)?.mutate()
        if (d == null) return item.label + " " + count
        val size = dp(20)
        d.setBounds(0, 0, size, size)
        return SpannableStringBuilder().apply {
            append(" ", ImageSpan(d, ImageSpan.ALIGN_BASELINE), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            append(" $count")
        }
    }

    /** Uma célula da grade de contadores: ícone fixo + número que muda.
        A célula ocupa metade da linha (weight 1) e centraliza o conteúdo
        na metade, então as duas linhas compartilham as mesmas colunas. */
    private fun counterCell(iconRes: Int): Pair<LinearLayout, TextView> {
        val cell = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val icon = ImageView(this).apply {
            setImageResource(iconRes)
            layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                marginEnd = dp(6)
            }
        }
        val num = TextView(this).apply {
            text = ""; setTextColor(GOLD)
            setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11f * uiScale)
            gravity = Gravity.CENTER_VERTICAL
            setShadowLayer(3f, 0f, 1f, Color.BLACK)
        }
        cell.addView(icon)
        cell.addView(num)
        return Pair(cell, num)
    }

    /** Uma linha da grade de contadores: 2 células lado a lado, cada uma
        com metade da largura. Devolve a linha e os 2 números (esq/dir). */
    private fun counterRow(leftIcon: Int, rightIcon: Int): Triple<LinearLayout, TextView, TextView> {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val (leftCell, leftNum) = counterCell(leftIcon)
        val (rightCell, rightNum) = counterCell(rightIcon)
        row.addView(leftCell, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(rightCell, LinearLayout.LayoutParams(0, -2, 1f))
        return Triple(row, leftNum, rightNum)
    }

    private fun refreshStats() {
        val bot = activeBot ?: return
        val books = bot.bought(ITEMS[0]) * ITEMS[0].quantity
        val medals = bot.bought(ITEMS[1]) * ITEMS[1].quantity
        val friends = bot.bought(ITEMS[2]) * ITEMS[2].quantity
        // Pedras gastas = redução em relação à quantidade definida nas
        // opções (3 por renovação). Tudo vem das detecções do bot,
        // não de valores digitados: só conta quando o OpenCV vê a compra.
        val stonesSpent = bot.refreshes * REFRESH_COST
        val gold = bot.goldSpent()
        // Grade 2x2 dos contadores (só visível rodando). Ouro removido:
        // só marca-página, místico, amizade e pedras. Vírgula a cada
        // 3 dígitos (Locale.US garante a vírgula).
        if (::countersBox.isInitialized) {
            fun fmt(n: Int) = String.format(Locale.US, "%,d", n)
            counterBooks.text = fmt(books)
            counterMedals.text = fmt(medals)
            counterFriends.text = fmt(friends)
            counterStones.text = fmt(stonesSpent)
        }
        // Contador lateral (durante a run): atualiza em tempo real, sem
        // perder o alinhamento nem o tamanho travado. Ouro incluído
        // aqui, como pedido para este overlay.
        if (contadorOverlay?.isShowing == true) {
            contadorOverlay?.atualizarContadores(
                listOf(
                    ContadorItem("bookmark", R.drawable.counter_bookmark, books),
                    ContadorItem("mystic", R.drawable.counter_mystic, medals),
                    ContadorItem("friendship", R.drawable.counter_friendship, friends),
                    ContadorItem("skystone", R.drawable.counter_skystone, stonesSpent),
                    ContadorItem("gold", R.drawable.counter_gold, gold, 9)
                )
            )
        }
        if (working) return
        val sb = SpannableStringBuilder()
        sb.append(tr("stat_refreshes") + " " + bot.refreshes + "\n")
        sb.append(itemCountSpan(ITEMS[0], books))
        sb.append("  ")
        sb.append(itemCountSpan(ITEMS[1], medals))
        sb.append("  ")
        sb.append(itemCountSpan(ITEMS[2], friends))
        stats.text = sb
    }

    // ---------------------------------------------------------------- bot control

    private val rnd = java.util.Random()
    private fun jit(range: Int) = rnd.nextInt(range * 2 + 1) - range

    private fun io() = object : GameIO {
        val cap = capturer ?: throw Stop(tr("st_cantlook"))
        override fun capture(): Mat {
            if (stopFlag) throw UserStop()
            return cap.capture()
        }
        override fun click(x: Int, y: Int, holdMs: Long) {
            val acc = BotAccessibilityService.instance ?: throw Stop(tr("st_acc_off"))
            if (stopFlag) throw UserStop()
            val p = cap.toScreen(x + jit(6), y + jit(6))
            acc.tap(p[0], p[1], holdMs)
        }
        override fun drag(x: Int, y1: Int, y2: Int, durationMs: Long) {
            val acc = BotAccessibilityService.instance ?: throw Stop(tr("st_acc_off"))
            if (stopFlag) throw UserStop()
            val a = cap.toScreen(x + jit(30), y1 + jit(15)); val b = cap.toScreen(x, y2 + jit(15))
            val ms = if (settings.slow) (durationMs * 1.6).toLong() else durationMs
            acc.drag(a[0], a[1], b[1], ms)
        }
        override fun wait(seconds: Double) {
            val scaled = if (settings.slow) seconds * 1.6 else seconds
            val end = System.nanoTime() + (scaled * 1e9).toLong()
            while (true) {
                if (stopFlag) throw UserStop()
                val left = end - System.nanoTime()
                if (left <= 0) return
                Thread.sleep(minOf(left / 1_000_000, 20L).coerceAtLeast(1L))
            }
        }
    }

    private fun toggleRun() {
        if (working) { stopFlag = true; setStatus(tr("st_stopping"), MUTED); return }
        if (BotAccessibilityService.instance == null) {
            setStatus(tr("st_acc_first"), BAD); return
        }
        if (capturer?.isPortrait() == true) { setStatus(tr("st_rotate"), BAD); return }
        val items = ITEMS.filter { settings.itemOn(it) }
        if (items.isEmpty()) { setStatus(tr("st_tick_item"), BAD); return }
        val typed = stonesInput.text.toString().toIntOrNull()
        if (typed == null || typed < REFRESH_COST) {
            setOptionsOpen(true)
            setStatus(tr("st_type_stones", "n" to REFRESH_COST), BAD); return
        }
        settings.stones = typed
        saveGoals()
        if (typing) finishTyping()
        // Safe mode: no new run until the 10-minute cooldown is over.
        if (settings.safeMode && System.currentTimeMillis() < settings.safeCooldownUntil) {
            val mins = ((settings.safeCooldownUntil - System.currentTimeMillis()) / 60000) + 1
            setStatus(tr("safe_cooldown", "n" to mins), MUTED); return
        }
        startRun(items)
    }

    /** Novo layout de hide: mascote andando no lugar + moldura de
        contagem colada à direita dele, com o topo alinhado. Ao entrar
        no hide, o conjunto vai para a mesma posição em que a animação
        antiga costumava ficar (canto superior esquerdo, 8dp). Arrastar
        o mascote move o conjunto inteiro; tocar nele reabre o painel.
        Os números começam ocultos e só aparecem quando cada recurso é
        obtido (ver ArkynhoContadorOverlay). */
    private fun mostrarConjuntoHide() {
        try {
            val dm = resources.displayMetrics
            val horizontalRef = maxOf(dm.widthPixels, dm.heightPixels)
            val verticalRef = minOf(dm.widthPixels, dm.heightPixels)
            val mascoteTamanho = ArkynhoMascoteOverlay.tamanhoPara(horizontalRef, verticalRef)
            val contadorLargura = ArkynhoContadorOverlay.larguraPara(horizontalRef)
            val contadorAltura = ArkynhoContadorOverlay.alturaPara(verticalRef)
            val espacamento = dp(6)
            val conjuntoLargura = mascoteTamanho + espacamento + contadorLargura
            val conjuntoAltura = maxOf(mascoteTamanho, contadorAltura)

            conjuntoX = dp(8).coerceIn(0, maxOf(0, dm.widthPixels - conjuntoLargura))
            conjuntoY = dp(8).coerceIn(0, maxOf(0, dm.heightPixels - conjuntoAltura))

            if (contadorOverlay == null) contadorOverlay = ArkynhoContadorOverlay(this, wm)
            contadorOverlay?.exibir(
                listaContadores(),
                posicaoX = conjuntoX + mascoteTamanho + espacamento,
                posicaoY = conjuntoY
            )
            if (mascoteOverlay == null) mascoteOverlay = ArkynhoMascoteOverlay(this, wm)
            mascoteOverlay?.onArrastar = { dx, dy -> moverConjunto(dx, dy) }
            mascoteOverlay?.onToque = { if (running) showPanel(true) }
            mascoteOverlay?.exibirAndandoNoLugar(
                spriteSheetResId = R.drawable.mascote_andando,
                totalFrames = 8,
                posicaoX = conjuntoX,
                posicaoY = conjuntoY
            )
        } catch (_: Exception) {
        }
    }

    /** Ocultar parado (v2.19): só a animação do Arkynho andando no
        mesmo lugar do painel, sem o layout contador. Arrastar move
        só ele; toque curto reabre o painel. */
    private fun mostrarSomenteMascote() {
        try {
            contadorOverlay?.fechar()
            val dm = resources.displayMetrics
            val horizontalRef = maxOf(dm.widthPixels, dm.heightPixels)
            val verticalRef = minOf(dm.widthPixels, dm.heightPixels)
            val mascoteTamanho = ArkynhoMascoteOverlay.tamanhoPara(horizontalRef, verticalRef)
            conjuntoX = rootParams.x.coerceIn(0, maxOf(0, dm.widthPixels - mascoteTamanho))
            conjuntoY = rootParams.y.coerceIn(0, maxOf(0, dm.heightPixels - mascoteTamanho))
            if (mascoteOverlay == null) mascoteOverlay = ArkynhoMascoteOverlay(this, wm)
            mascoteOverlay?.onArrastar = { dx, dy ->
                val d = resources.displayMetrics
                conjuntoX = (conjuntoX + dx).coerceIn(0, maxOf(0, d.widthPixels - mascoteTamanho))
                conjuntoY = (conjuntoY + dy).coerceIn(0, maxOf(0, d.heightPixels - mascoteTamanho))
                mascoteOverlay?.moverPara(conjuntoX, conjuntoY)
            }
            mascoteOverlay?.onToque = { if (running) showPanel(true) }
            mascoteOverlay?.exibirAndandoNoLugar(
                spriteSheetResId = R.drawable.mascote_andando,
                totalFrames = 8,
                posicaoX = conjuntoX,
                posicaoY = conjuntoY
            )
        } catch (_: Exception) {
        }
    }

    /** Move mascote + contador juntos, mantendo o conjunto na tela. */
    private fun moverConjunto(dx: Int, dy: Int) {
        val dm = resources.displayMetrics
        val horizontalRef = maxOf(dm.widthPixels, dm.heightPixels)
        val verticalRef = minOf(dm.widthPixels, dm.heightPixels)
        val mascoteTamanho = ArkynhoMascoteOverlay.tamanhoPara(horizontalRef, verticalRef)
        val contadorLargura = ArkynhoContadorOverlay.larguraPara(horizontalRef)
        val contadorAltura = ArkynhoContadorOverlay.alturaPara(verticalRef)
        val espacamento = dp(6)
        val conjuntoLargura = mascoteTamanho + espacamento + contadorLargura
        val conjuntoAltura = maxOf(mascoteTamanho, contadorAltura)

        conjuntoX = (conjuntoX + dx).coerceIn(0, maxOf(0, dm.widthPixels - conjuntoLargura))
        conjuntoY = (conjuntoY + dy).coerceIn(0, maxOf(0, dm.heightPixels - conjuntoAltura))
        mascoteOverlay?.moverPara(conjuntoX, conjuntoY)
        contadorOverlay?.moverPara(conjuntoX + mascoteTamanho + espacamento, conjuntoY)
    }

    private fun fecharContadorEMascote() {
        try {
            contadorOverlay?.fechar()
        } catch (_: Exception) {
        }
        try {
            mascoteOverlay?.fechar()
        } catch (_: Exception) {
        }
    }

    /** Os 5 contadores da moldura do hide. Parado (ou no início da
        run, antes do bot novo existir) todos zerados — e portanto
        ocultos. Rodando, vêm das detecções do bot ativo. Ouro incluído
        aqui, como pedido para este layout (na grade 2x2 do painel ele
        foi removido). */
    private fun listaContadores(): List<ContadorItem> {
        val bot = if (working) activeBot else null
        val books = bot?.let { it.bought(ITEMS[0]) * ITEMS[0].quantity } ?: 0
        val medals = bot?.let { it.bought(ITEMS[1]) * ITEMS[1].quantity } ?: 0
        val friends = bot?.let { it.bought(ITEMS[2]) * ITEMS[2].quantity } ?: 0
        val stones = (bot?.refreshes ?: 0) * REFRESH_COST
        val gold = bot?.goldSpent() ?: 0
        return listOf(
            ContadorItem("bookmark", R.drawable.counter_bookmark, books),
            ContadorItem("mystic", R.drawable.counter_mystic, medals),
            ContadorItem("friendship", R.drawable.counter_friendship, friends),
            ContadorItem("skystone", R.drawable.counter_skystone, stones),
            ContadorItem("gold", R.drawable.counter_gold, gold, 9)
        )
    }

    private fun startRun(items: List<Item>) {
        working = true; stopFlag = false
        // Bot novo ainda não existe: os contadores do hide começam
        // zerados/ocultos, sem reaproveitar os da run anterior.
        activeBot = null
        setRunningUi(true)
        // Ao iniciar entra no hide: só o conjunto mascote + contador,
        // na posição antiga da animação. Tocar no mascote reabre o
        // painel (com o botão parar).
        showPanel(false)
        setStatus(tr("st_starting"), TEXT)
        val goals = HashMap<Item, Int>()
        if (settings.goalBookmark > 0) goals[ITEMS[0]] = settings.goalBookmark
        if (settings.goalMedal > 0) goals[ITEMS[1]] = settings.goalMedal
        val limits = Limits(stones = settings.stones, gold = settings.goldLimit.takeIf { it > 0 }, units = goals)
        val io = io()
        botThread = Thread {
            val bot = Bot(io, models, screens, items, settings.safeMode) { msg -> ui.post { try { setStatus(msg, TEXT) } catch (_: Throwable) {} } }
            activeBot = bot
            val ticker = object : Runnable {
                override fun run() {
                    // UI isolada (v2.28): erro ao atualizar contador
                    // nunca derruba o app nem para o ticker.
                    try { refreshStats() } catch (_: Throwable) {}
                    if (working) ui.postDelayed(this, 150)
                }
            }
            ui.post(ticker)
            var message: String
            var color = OK
            try {
                io.wait(1.0)
                fitScreen()
                bot.run(limits)
                if (bot.end == "safe_time") {
                    settings.safeCooldownUntil = System.currentTimeMillis() + 10 * 60 * 1000L
                    message = tr("safe_stopped") + "\n" + bot.summary()
                } else {
                    message = tr("st_done") + "\n" + bot.summary()
                }
            } catch (e: UserStop) {
                message = tr("st_stopped") + "\n" + bot.summary(); color = MUTED
            } catch (e: Stop) {
                saveShot("stopped")
                message = (e.message ?: tr("st_stopped")) + "\n" + bot.summary(); color = BAD
            } catch (e: Throwable) {
                // Erro nativo do OpenCV não é Exception (v2.21): sem
                // isto ele escapava e fechava o bot em silêncio.
                try { saveShot("error") } catch (_: Throwable) {}
                message = tr("st_broke", "err" to (e.javaClass.simpleName + " " + (e.message ?: ""))) + "\n" + bot.summary(); color = BAD
            }
            try {
                settings.addLifetime(bot.refreshes, bot.bought(ITEMS[0]) * ITEMS[0].quantity,
                    bot.bought(ITEMS[1]) * ITEMS[1].quantity, bot.goldSpent())
            } catch (_: Exception) {}
            if (color != MUTED) try { notifyDone(message) } catch (_: Throwable) {}
            working = false
            ui.post {
                try {
                    setRunningUi(false); refreshStats(); setStatus(message, color)
                    if (running) showPanel(true)
                } catch (_: Throwable) {}
            }
        }.also { it.isDaemon = true; it.start() }
    }

    /** Dry run: checks what the bot sees, taps nothing, saves an annotated picture.
        If the Secret Shop is not open, it only says so — the panel stays put.
        v2.15: o Espiar fechava o app sozinho. Correções: (1) guarda
        contra toques repetidos — cada toque abria uma thread nova e
        várias capturas/detecções simultâneas nos mesmos modelos do
        OpenCV derrubavam o processo; (2) captura nula vira mensagem em
        vez de "!!"; (3) captura qualquer Throwable (erro nativo do
        OpenCV não é Exception e escapava do catch antigo, matando o
        serviço); (4) salvar a imagem anotada nunca derruba o fluxo. */
    private fun look() {
        if (working || looking) return
        val cap = capturer
        if (cap == null) {
            setStatus(tr("st_cantlook"), BAD)
            return
        }
        looking = true
        Thread {
            var frame: Mat? = null
            var shot: Mat? = null
            try {
                // Clone próprio (v2.23): o frame do anel pode ser
                // substituído por capturas seguintes; trabalhar e
                // desenhar só no clone evita uso após liberação.
                frame = cap.capture().clone()
                val bot = Bot(io(), models, screens, ITEMS.filter { settings.itemOn(it) }) {}
                if (!bot.shopOpen(frame)) {
                    ui.post { setStatus(tr("look_not_shop"), BAD) }
                    return@Thread
                }
                fitScreen()
                val (text, marks) = bot.look(frame)
                shot = frame.clone()
                for (m in marks) Imgproc.circle(shot, Point(m[0].toDouble(), m[1].toDouble()), 18, Scalar(0.0, 0.0, 255.0), 3)
                val path = try { saveMat(shot, "look") } catch (_: Throwable) { null }
                ui.post { setStatus(text + (path?.let { "\nSalvo:" + it } ?: ""), TEXT) }
            } catch (e: Stop) {
                ui.post { setStatus(e.message ?: tr("st_cantlook"), BAD) }
            } catch (e: Throwable) {
                ui.post { setStatus(tr("st_error", "msg" to (e.message ?: e.javaClass.simpleName)), BAD) }
            } finally {
                looking = false
                try { shot?.release() } catch (_: Throwable) {}
                try { frame?.release() } catch (_: Throwable) {}
            }
        }.also { it.isDaemon = true; it.start() }
    }

    /** Auto fit: let the capturer work out how the game sits on this screen. Never blocks a run if it fails. */
    private fun fitScreen() {
        if (!settings.auto) return
        try { capturer?.autoFit(screens.getValue("shop")) } catch (_: Throwable) {}
    }

    /** A notification (with the default sound) when a run ends on its own. */
    private fun notifyDone(text: String) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("done", "Arkynho Boot finished", NotificationManager.IMPORTANCE_DEFAULT))
            val n = Notification.Builder(this, "done")
                .setContentTitle(tr("notif_done_title"))
                .setContentText(text.lineSequence().firstOrNull() ?: "")
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setSmallIcon(R.drawable.cat)
                .setAutoCancel(true)
                .build()
            nm.notify(2, n)
        } catch (_: Exception) {}
    }

    private fun saveShot(name: String) {
        var shot: Mat? = null
        try {
            shot = capturer?.capture()
            if (shot != null) saveMat(shot, name)
        } catch (_: Exception) {
        } catch (_: Throwable) {
        }
        // shot pertence ao anel do Capturer: não liberar aqui.
    }

    private fun saveMat(mat: Mat, name: String): String? {
        return try {
            val dir = File(getExternalFilesDir(null), "captures").apply { mkdirs() }
            val f = File(dir, "${name}_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.png")
            if (!mat.empty() && Imgcodecs.imwrite(f.absolutePath, mat)) f.absolutePath else null
        } catch (_: Throwable) { null }
    }

    private fun shutdown() {
        stopFlag = true
        running = false
        fecharContadorEMascote()
        try { if (root.parent != null) wm.removeView(root) } catch (_: Exception) {}
        try { if (optionsAdded) wm.removeView(optionsRoot) } catch (_: Exception) {}
        optionsAdded = false
        try { capturer?.release() } catch (_: Throwable) {}
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (_: Throwable) {}
        stopSelf()
    }

    override fun onDestroy() {
        stopFlag = true
        running = false
        super.onDestroy()
    }
}

package com.secretshopcat

import kotlin.random.Random
import org.opencv.core.Mat

/** What the bot needs from the phone. All points are in game-frame (1769x995) coordinates. */
interface GameIO {
    fun capture(): Mat
    fun click(x: Int, y: Int, holdMs: Long = 55)
    fun drag(x: Int, y1: Int, y2: Int, durationMs: Long)
    fun wait(seconds: Double)
}

private fun now() = System.nanoTime() / 1e9

class Bot(
    private val io: GameIO,
    private val models: Map<Item, Mat>,
    private val screens: Map<String, Mat>,
    private val items: List<Item>,
    private val safeMode: Boolean = false,
    private val log: (String) -> Unit,
) {
    var limits = Limits()
    @Volatile var refreshes = 0
    val purchases = HashMap<Item, Int>()
    var end: Any? = null           // "stones", "gold" or the Item whose goal was reached
    private var freeGreen = 0.0
    private var newList = false
    private var started = false
    private var unseen: MutableList<Item> = ArrayList()
    private val listsWithoutSeeing = HashMap<Item, Int>()

    // Rest escalation after 1,000 skystones, capped at 150s (180s in safe
    // mode). Both the interval and the length are randomised, so the pauses
    // never land on exact refresh counts.
    private val restMinSkystones = 1000
    private val restMinStepRefreshes = 40
    private val restMaxStepRefreshes = 60
    private val restBaseSeconds get() = if (safeMode) 25.0 else 15.0 // v2.35 mais rápido
    private val restIncrementSeconds get() = if (safeMode) 25.0 else 15.0
    private val restMaxSeconds get() = if (safeMode) 120.0 else 75.0
    private var breakCount = 0
    private var nextRestRefresh = 0

    // Safe mode: 90-minute sessions, then a stop. The stone limit is
    // fuzzed once per run so it never stops at the exact same number.
    private val safeMaxMs = 90L * 60 * 1000
    private var runStartMs = 0L
    private var stoneLimit: Int? = null
    private var firstRefresh = true

    /** Captura com recuperação (v2.21): falha pontual de leitura
        (frame nulo/vazio, erro nativo do OpenCV) tenta de novo em vez
        de derrubar a run; Stop/UserStop passam direto. */
    private fun capturarSeguro(): Mat {
        var ultimoErro: Throwable? = null
        for (tentativa in 0 until 4) {
            try {
                val frame = io.capture()
                if (!frame.empty()) return frame
            } catch (e: Stop) {
                throw e
            } catch (e: Throwable) {
                ultimoErro = e
            }
            if (tentativa < 3) io.wait(0.15)
        }
        throw Stop("Falha ao ler a tela (${ultimoErro?.javaClass?.simpleName ?: "frame vazio"}). Toque em Kyuu! para tentar de novo.")
    }

    fun bought(item: Item): Int = purchases[item] ?: 0

    fun goldSpent(): Int = items.sumOf { it.price * bought(it) }

    // ---------- humanization & responsive helpers ----------

    private fun jitter(value: Int, delta: Int, min: Int, max: Int): Int {
        if (delta <= 0) return value.coerceIn(min, max)
        return (value + Random.nextInt(-delta, delta + 1)).coerceIn(min, max)
    }

    private fun humanClick(x: Int, y: Int, deltaX: Int = 4, deltaY: Int = 3) {
        io.click(
            jitter(x, deltaX, 0, BASE_W - 1),
            jitter(y, deltaY, 0, BASE_H - 1),
            Random.nextLong(55, 131) // tap hold: 55-130ms, like a real finger
        )
    }

    private fun humanDrag(x: Int, y1: Int, y2: Int, minMs: Long = 150, maxMs: Long = 450, deltaX: Int = 6, deltaY: Int = 5) {
        io.drag(
            jitter(x, deltaX, 0, BASE_W - 1),
            jitter(y1, deltaY, 0, BASE_H - 1),
            jitter(y2, deltaY, 0, BASE_H - 1),
            Random.nextLong(minMs, maxMs + 1)
        )
    }

    private fun humanPause(minSec: Double = 0.05, maxSec: Double = 0.18) {
        // Ritmo mais rápido (v2.35), randomização mantida: pausas
        // ~45% menores; Modo Seguro continua ~10% acima do padrão.
        val f = if (safeMode) 0.65 else 0.55
        val low = (minSec * f).coerceAtLeast(0.0)
        val high = (maxSec * f).coerceAtLeast(low)
        val spanMs = ((high - low) * 1000.0).toInt()
        if (spanMs <= 0) {
            if (low > 0.0) io.wait(low)
            return
        }
        io.wait(low + Random.nextInt(spanMs + 1) / 1000.0)
    }

    private fun resetRestState() {
        breakCount = 0
        nextRestRefresh = 0
    }

    /** Returns true when it actually rested. */
    private fun restBetweenCycles(): Boolean {
        val spentStones = refreshes * REFRESH_COST
        if (spentStones < restMinSkystones) return false
        if (nextRestRefresh == 0) nextRestRefresh = refreshes + Random.nextInt(0, 21)
        if (refreshes < nextRestRefresh) return false

        breakCount++
        nextRestRefresh = refreshes + Random.nextInt(restMinStepRefreshes, restMaxStepRefreshes + 1)

        // Escalating range instead of fixed steps: 30-60s, 60-90s,
        // 90-120s, then 120-150s once the cap is reached.
        val low = (restBaseSeconds + (breakCount - 1) * restIncrementSeconds)
            .coerceAtMost(restMaxSeconds - restIncrementSeconds)
        val high = (low + restIncrementSeconds).coerceAtMost(restMaxSeconds)
        val totalSec = Random.nextDouble(low, high)

        log("spent $spentStones skystones; resting for ${"%.1f".format(totalSec)}s (break #$breakCount, next in ${nextRestRefresh - refreshes} refreshes).")
        io.wait(totalSec)
        return true
    }

    /** Short breather now and then — but never right at the start of a run,
        and shorter than before, so it never feels like the bot stalled.
        Safe mode: slightly more often, and up to 10s. */
    private fun maybeMicroBreak() {
        if (refreshes < 25) return
        if (Random.nextDouble() >= if (safeMode) 0.03 else 0.02) return
        val seconds = if (safeMode) Random.nextDouble(3.0, 7.0) else Random.nextDouble(2.0, 5.0)
        log("taking a short breather for ${"%.0f".format(seconds)}s.")
        io.wait(seconds)
    }

    /** Occasional longer hesitation before a decision, like a human
        double-checking the screen. */
    private fun maybeHesitate(chance: Double = 0.02) {
        if (Random.nextDouble() < chance) io.wait(Random.nextDouble(0.5, 1.2))
    }

    /** Builds a clamped region using relative fractions (0.0..1.0) of the current frame. */
    private fun relRegion(frame: Mat, left: Double, top: Double, right: Double, bottom: Double): IntArray {
        val w = frame.cols().coerceAtLeast(1)
        val h = frame.rows().coerceAtLeast(1)
        val x1 = (w * left).toInt().coerceIn(0, w - 1)
        val y1 = (h * top).toInt().coerceIn(0, h - 1)
        val x2 = (w * right).toInt().coerceIn(x1 + 1, w)
        val y2 = (h * bottom).toInt().coerceIn(y1 + 1, h)
        return intArrayOf(x1, y1, x2, y2)
    }

    /** Finds a template responsively: primary region first, then wider/relative fallback with scales. */
    private fun bestMatchResponsive(
        frame: Mat,
        primaryRegion: IntArray,
        model: Mat,
        threshold: Double,
        fallbackRegion: IntArray? = null
    ): Match {
        val direct = Vision.bestMatch(frame, primaryRegion, model)
        if (direct.score >= threshold) return direct

        val scaledPrimary = Vision.bestMatch(frame, primaryRegion, model, SCALES)
        val bestPrimary = if (scaledPrimary.score > direct.score) scaledPrimary else direct
        if (bestPrimary.score >= threshold) return bestPrimary

        val fb = fallbackRegion ?: relRegion(frame, 0.0, 0.55, 0.65, 1.0)
        val scaledFallback = Vision.bestMatch(frame, fb, model, SCALES)
        if (scaledFallback.score >= threshold) return scaledFallback

        val full = intArrayOf(0, 0, frame.cols(), frame.rows())
        val scaledFull = Vision.bestMatch(frame, full, model, SCALES)
        return listOf(bestPrimary, scaledFallback, scaledFull).maxBy { it.score }
    }

    // ---------- what is on screen ----------

    private fun findItem(frame: Mat, item: Item): Int? {
        Vision.findItem(frame, models.getValue(item), item.threshold)?.let { return it.y }
        val pt = item.priceThreshold ?: return null
        return Vision.findByPrice(frame, screens.getValue("top"), screens.getValue("price_${item.key}"), pt)
    }

    private fun dialogShows(frame: Mat, item: Item): Boolean {
        if (Vision.bestMatch(frame, DIALOG_ICON_REGION, models.getValue(item), SCALES).score >= item.threshold) return true
        if (item.priceThreshold == null) return false
        return Vision.bestMatch(frame, DIALOG_PRICE_REGION, screens.getValue("dialog_price_${item.key}")).score >= DIALOG_PRICE_THRESHOLD
    }

    private fun shopMatchScore(frame: Mat): Double {
        val shopModel = screens.getValue("shop")
        return bestMatchResponsive(
            frame = frame,
            primaryRegion = SHOP_REGION,
            model = shopModel,
            threshold = SHOP_THRESHOLD,
            fallbackRegion = relRegion(frame, 0.0, 0.55, 0.65, 1.0)
        ).score
    }

    private fun inShop(frame: Mat): Boolean {
        val score = shopMatchScore(frame)
        return score >= SHOP_THRESHOLD && Vision.greenFraction(frame, REFRESH_STRIP) >= REFRESH_ACTIVE_THRESHOLD
    }

    private fun isFree(frame: Mat): Boolean =
        inShop(frame) && Vision.greenFraction(frame, REFRESH_STRIP) >= CLEAR_SCREEN_FRACTION * freeGreen

    private fun hasCoin(frame: Mat, region: IntArray) =
        Vision.bestMatch(frame, region, screens.getValue("top"), SCALES).score >= TOP_THRESHOLD

    private fun atTop(frame: Mat) = hasCoin(frame, COIN_TOP_REGION)
    private fun atEnd(frame: Mat) = hasCoin(frame, COIN_END_REGION)
    private fun newListReady(frame: Mat) = atTop(frame) && hasCoin(frame, COIN_ROW4_REGION)

    private fun buyButtonActive(frame: Mat, yIcon: Int): Boolean {
        val y = yIcon + DY_BUY
        return Vision.greenFraction(frame, intArrayOf(1475, y - 30, 1720, y + 30)) >= BUTTON_ACTIVE_THRESHOLD
    }

    /** Waits for the list to stop moving. Returns the frame and whether it reached what it should. */
    private fun stableFrame(ready: ((Mat) -> Boolean)? = null, tries: Int = 60): Pair<Mat, Boolean> {
        val pairs = if (ready != null) 1 else 2
        var previous = capturarSeguro()
        var same = 0
        for (i in 0 until tries) {
            io.wait(0.02)
            val current = capturarSeguro()
            same = if (Vision.listDiff(previous, current) < LIST_STILL_THRESHOLD) same + 1 else 0
            if (same >= pairs && (ready == null || ready(current))) return Pair(current, true)
            previous = current
        }
        return Pair(previous, false)
    }

    private fun firmFrame(): Mat {
        var frame = capturarSeguro()
        val start = now()
        var stillSince = start
        while (true) {
            io.wait(0.02)
            val fresh = capturarSeguro()
            val t = now()
            if (Vision.listDiff(frame, fresh) >= LIST_STILL_THRESHOLD) stillSince = t
            frame = fresh
            if (t - stillSince >= SECONDS_FIRM || t - start >= SECONDS_UNTIL_STOPPED) return frame
        }
    }

    /** Checks we are in the shop. Mid-run it waits (up to PAUSE_SECONDS) for the shop to come back instead of stopping. */
    private fun requireShop(frame: Mat): Mat {
        var f = frame
        if (Vision.isBlank(f)) throw Stop(tr("b_black"))
        if (!inShop(f)) {
            if (!started) throw Stop(tr("b_notopen"))
            log(tr("b_paused"))
            val begin = now()
            while (now() - begin < PAUSE_SECONDS) {
                io.wait(0.5)
                f = capturarSeguro()
                if (!Vision.isBlank(f) && inShop(f)) break
            }
            if (!inShop(f)) throw Stop(tr("b_notopen"))
        }
        freeGreen = Vision.greenFraction(f, REFRESH_STRIP)
        return f
    }

    // ---------- limits ----------

    private fun goalReached(): Item? {
        for ((item, units) in limits.units) if (bought(item) * item.quantity >= units) return item
        return null
    }

    private fun limitReached(): Any? {
        goalReached()?.let { return it }
        val maxRefreshes = limits.refreshes
        if (maxRefreshes != null && refreshes >= maxRefreshes) return "refreshes"
        val gold = limits.gold
        if (gold != null && gold - goldSpent() < items.minOf { it.price }) return "gold"
        val stones = stoneLimit
        if (stones != null && (refreshes + 1) * REFRESH_COST > stones) return "stones"
        if (safeMode && runStartMs > 0 && System.currentTimeMillis() - runStartMs >= safeMaxMs) return "safe_time"
        return null
    }

    // ---------- confirmation windows ----------

    private fun openDialog(point: IntArray, model: Mat, dx: Int, action: String): Pair<IntArray, Mat> {
        var melhorScore = 0.0
        var melhorPonto: IntArray? = null
        var melhorFrame: Mat? = null
        for (attempt in 0 until 3) {
            // Diálogo já aberto (ex.: primeira renovação, clique
            // anterior abriu mas a leitura falhou): confirma direto,
            // sem clicar de novo no botão atrás do diálogo (v2.22).
            val jaAberto = capturarSeguro()
            val mAberto = Vision.bestMatch(jaAberto, DIALOG_REGION, model, SCALES)
            if (mAberto.score > melhorScore) {
                melhorScore = mAberto.score
                melhorPonto = intArrayOf(mAberto.x + dx, mAberto.y)
                melhorFrame = jaAberto
            }
            if (mAberto.score >= DIALOG_BUTTON_THRESHOLD) {
                return Pair(intArrayOf(mAberto.x + dx, mAberto.y), jaAberto)
            }
            if (attempt > 0) {
                log(tr("b_ignored", "action" to action))
                humanPause(0.06, 0.16)
            }
            humanClick(point[0], point[1])
            // The dialog fades in: give it longer to show up before giving up.
            // Limiar de aparição = limiar do botão (0.85): 0.90 perdia
            // o diálogo da primeira renovação durante o fade-in.
            for (i in 0 until 90) {
                io.wait(0.01)
                val mEspera = Vision.bestMatch(capturarSeguro(), DIALOG_REGION, model, SCALES)
                if (mEspera.score > melhorScore) {
                    melhorScore = mEspera.score
                    melhorPonto = intArrayOf(mEspera.x + dx, mEspera.y)
                }
                if (mEspera.score >= DIALOG_BUTTON_THRESHOLD) {
                    io.wait(BUTTON_WAIT)
                    humanPause(0.04, 0.10)
                    val frame = capturarSeguro()
                    val m = Vision.bestMatch(frame, DIALOG_REGION, model, SCALES)
                    if (m.score >= DIALOG_BUTTON_THRESHOLD) return Pair(intArrayOf(m.x + dx, m.y), frame)
                }
            }
        }
        // Reserva (v2.29): diálogo aberto mas modelo abaixo do
        // limiar — clica no melhor ponto encontrado em vez de parar
        // com o diálogo aberto. Score registrado p/ diagnóstico.
        val ponto = melhorPonto
        val frameReserva = melhorFrame
        if (ponto != null && frameReserva != null && melhorScore >= 0.55) {
            log("Confirmar por reserva (score ${"%.2f".format(melhorScore)})")
            return Pair(ponto, frameReserva)
        }
        // Reserva final (v2.30): diálogo aberto (tela não livre) mas
        // modelo não casou — clica no centro conhecido do Confirmar
        // (995, 636 no quadro 1769x995, do print do Ronald) em vez
        // de parar com o diálogo aberto.
        val agora = capturarSeguro()
        if (!isFree(agora)) {
            log("Confirmar por ponto fixo (score ${"%.2f".format(melhorScore)})")
            return Pair(intArrayOf(995, 636), agora)
        }
        throw Stop(tr("b_nopopup", "action" to action) + " (score ${"%.2f".format(melhorScore)})")
    }

    private fun confirm(button: IntArray, model: Mat, action: String) {
        humanPause(0.05, 0.12)
        humanClick(button[0], button[1])
        var clicks = 1
        var neutral = 0
        val start = now()
        var last = start
        var stuck = false
        while (now() - start < SERVER_SECONDS) {
            io.wait(0.01)
            val frame = capturarSeguro()
            if (isFree(frame)) return
            if (now() - last < SECONDS_PER_CLICK) continue
            val m = Vision.bestMatch(frame, DIALOG_REGION, model, SCALES)
            if (m.score >= DIALOG_BUTTON_THRESHOLD) {
                if (clicks == 6) { stuck = true; break }
                clicks++
                log(tr("b_ignored", "action" to action))
                humanPause(0.05, 0.14)
                // Redetecta o botão a cada tentativa (v2.24): clicar
                // no centro atual do Confirmar, não num ponto antigo.
                humanClick(m.x, m.y)
            } else if (neutral < 3) {
                // v2.30: sem reconhecimento, repete o clique no centro
                // conhecido do Confirmar em vez de clique neutro.
                neutral++
                humanPause(0.05, 0.14)
                humanClick(995, 636, deltaX = 8, deltaY = 8)
            }
            last = now()
        }
        if (!stuck) throw Stop(tr("b_noresp"))
        throw Stop(tr("b_noclose", "action" to action))
    }

    private fun buy(item: Item, yIcon: Int) {
        // Safe mode: a human takes a moment to notice the item.
        if (safeMode) io.wait(Random.nextDouble(0.3, 0.8))
        maybeHesitate()
        val action = tr("act_buying", "item" to item.label)
        val (button, frame) = openDialog(intArrayOf(BUY_X, yIcon + DY_BUY), screens.getValue("buy"), DX_BUY, action)
        if (!dialogShows(frame, item)) throw Stop(tr("b_wrongitem", "item" to item.label))
        confirm(button, screens.getValue("buy"), action)
        val start = now()
        var attempt = 0
        while (now() - start < SERVER_SECONDS) {
            attempt++
            io.wait(0.02)
            val f = capturarSeguro()
            if (isFree(f)) {
                if (!buyButtonActive(f, yIcon)) {
                    purchases[item] = bought(item) + 1
                    log(tr("b_bought", "item" to item.label, "n" to bought(item)))
                    humanPause(0.06, 0.16)
                    return
                }
            } else if (attempt == 40 || attempt == 80) {
                humanClick(NEUTRAL_POINT[0], NEUTRAL_POINT[1], deltaX = 8, deltaY = 8)
            }
        }
        throw Stop(tr("b_noconfirm", "item" to item.label))
    }

    // ---------- list ----------

    private fun goToTop(first: Mat): Mat {
        var frame = first
        for (i in 0 until 3) {
            if (atTop(frame)) break
            humanDrag(DRAG_X, DRAG_HIGH, DRAG_LOW, 150, 400)
            frame = stableFrame({ atTop(it) }, LIST_TRIES).first
        }
        return frame
    }

    private fun scrollDown(): Mat {
        var after: Mat = capturarSeguro()
        for (attempt in 0 until 3) {
            if (attempt > 0) {
                log(tr("b_listend"))
                humanPause(0.06, 0.15)
            }
            // Usually a full swipe; sometimes a shorter one. The last
            // attempt is always full so the end of the list is reached.
            val full = attempt == 2 || Random.nextDouble() < 0.7
            val y2 = if (full) DRAG_HIGH else DRAG_HIGH + Random.nextInt(80, 251)
            humanDrag(DRAG_X, DRAG_LOW, y2, 180, 550)
            val (f, arrived) = stableFrame({ atEnd(it) }, LIST_TRIES)
            after = f
            if (arrived) return f
        }
        return after
    }

    private fun sweepList(first: Mat): Mat {
        var frame = first
        val missing = ArrayList(items)
        unseen = missing
        for ((view, seconds) in listOf(SECONDS_LOOKING_TOP, SECONDS_LOOKING_END).withIndex()) {
            frame = requireShop(frame)
            frame = buyWhatShowsUp(frame, missing, seconds)
            if (end != null || missing.isEmpty() || view == 1) return frame
            humanPause(0.06, 0.18)
            frame = scrollDown()
        }
        return frame
    }

    private fun buyWhatShowsUp(first: Mat, missing: MutableList<Item>, seconds: Double): Mat {
        var frame = first
        val start = now()
        var deadline = start + seconds
        while (true) {
            // Most of the time check items in the usual order; sometimes
            // scan them in a different order, like a human looking at the list.
            val order = if (Random.nextDouble() < 0.3) ArrayList(missing).shuffled() else ArrayList(missing)
            for (item in order) {
                var y = findItem(frame, item)
                if (y == null || y + DY_BUY > BUTTON_Y_LIMIT) continue
                frame = firmFrame()
                y = findItem(frame, item) ?: y
                missing.remove(item)
                if (!newList && !buyButtonActive(frame, y)) continue
                val gold = limits.gold
                if (gold != null && goldSpent() + item.price > gold) { end = "gold"; return frame }
                buy(item, y)
                end = goalReached()
                if (end != null) return frame
                frame = firmFrame()
            }
            val t = now()
            if (missing.isEmpty() || t >= deadline || t - start >= SECONDS_UNTIL_STOPPED) return frame
            io.wait(0.02)
            val fresh = capturarSeguro()
            if (Vision.listDiff(frame, fresh) >= LIST_STILL_THRESHOLD) deadline = now() + seconds
            frame = fresh
        }
    }

    private fun checkSeenItems() {
        for (item in items) {
            val n = if (item in unseen) (listsWithoutSeeing[item] ?: 0) + 1 else 0
            listsWithoutSeeing[item] = n
            val max = item.maxUnseen
            if (max != null && n >= max) throw Stop(tr("b_unseen", "n" to n, "item" to item.label))
        }
    }

    private fun refresh(first: Mat): Mat {
        val before = requireShop(first)
        maybeHesitate()
        humanPause(0.08, 0.22)
        val action = tr("act_refreshing")
        try {
            val (button, _) = openDialog(REFRESH_BUTTON, screens.getValue("confirm"), DX_CONFIRM, action)
            confirm(button, screens.getValue("confirm"), action)
        } catch (e: Stop) {
            // The popup may have been confirmed already (by the user) or
            // missed while it was open: only fail if the list did not
            // actually change. If it changed, the refresh happened — carry on.
            val f = capturarSeguro()
            if (Vision.listSimilarity(before, f) >= LIST_OTHER_THRESHOLD) throw e
        }
        val start = now()
        while (now() - start < SERVER_SECONDS) {
            io.wait(0.01)
            val frame = capturarSeguro()
            if (isFree(frame) && Vision.listSimilarity(before, frame) < LIST_OTHER_THRESHOLD) {
                refreshes++
                newList = true
                val settled = stableFrame({ newListReady(it) }, NEW_LIST_TRIES).first
                humanPause(0.09, 0.24)
                if (!restBetweenCycles()) maybeMicroBreak()
                return settled
            }
        }
        throw Stop(tr("b_listsame"))
    }

    fun run(limits: Limits) {
        this.limits = limits
        resetRestState()
        runStartMs = System.currentTimeMillis()
        firstRefresh = true
        // Safe mode: the stone limit is fuzzed +/-5% once per run, so the
        // bot never stops at the exact same number every time.
        stoneLimit = limits.stones?.let {
            if (safeMode) (it * Random.nextDouble(0.95, 1.05)).toInt().coerceAtLeast(REFRESH_COST)
            else it
        }
        humanPause(0.15, 0.35)
        var frame = stableFrame().first
        frame = requireShop(frame)
        started = true
        // Recuperação por ciclo (v2.28): erro pontual inesperado não
        // encerra a run — registra, espera, confirma a loja e segue.
        // Só para após 3 falhas seguidas; Stop/UserStop passam direto.
        var falhasSeguidas = 0
        while (true) {
            try {
                frame = sweepList(goToTop(frame))
                while (end == null) {
                    end = limitReached()
                    if (end != null) break
                    checkSeenItems()
                    if (firstRefresh) {
                        firstRefresh = false
                        if (safeMode) io.wait(Random.nextDouble(2.0, 5.0))
                    }
                    frame = refresh(frame)
                    falhasSeguidas = 0
                    val total = limits.refreshes
                    log(if (total == null) tr("b_refresh", "n" to refreshes) else tr("b_refresh_of", "n" to refreshes, "total" to total))
                    frame = sweepList(frame)
                }
                return
            } catch (e: Stop) {
                throw e
            } catch (e: Throwable) {
                falhasSeguidas++
                if (falhasSeguidas > 3) {
                    throw Stop("Falhas seguidas na execução (${e.javaClass.simpleName}). Toque em Kyuu! para tentar de novo.")
                }
                log("Recuperando de um erro pontual ($falhasSeguidas/3)...")
                io.wait(1.0)
                frame = requireShop(capturarSeguro())
            }
        }
    }

    fun summary(): String {
        val sb = StringBuilder(tr("sum_refreshes", "n" to refreshes, "stones" to refreshes * REFRESH_COST))
        for (item in items) sb.append("\n" + item.label + ": " + bought(item))
        sb.append("\n" + tr("sum_gold", "n" to "%,d".format(goldSpent())))
        return sb.toString()
    }

    // ---------- dry run ----------

    /** Public check for the overlay: is this frame the Secret Shop? */
    fun shopOpen(frame: Mat): Boolean = inShop(frame)

    /** Look only: describes what the bot sees, without tapping anything.
        O texto de status é curto ("Loja Aberta: Kyuu! Vamos lá"); os
        detalhes por item não vão mais pro painel, mas as marcas (círculos)
        continuam sendo desenhadas na imagem salva, pra conferência. */
    fun look(frame: Mat): Pair<String, List<IntArray>> {
        val marks = ArrayList<IntArray>()
        for ((item, model) in models) {
            val m = Vision.bestMatch(frame, COLUMN_ICONS, model, SCALES)
            if (m.score < item.threshold) continue
            marks.add(intArrayOf(BUY_X, m.y + DY_BUY))
        }
        return Pair(tr("look_open"), marks)
    }
}

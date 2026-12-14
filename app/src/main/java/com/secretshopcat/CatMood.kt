package com.secretshopcat

import android.animation.ObjectAnimator
import android.graphics.drawable.AnimationDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.ImageView

/**
 * Arkynho Boot — cat moods.
 *
 * EDIT THIS FILE to change which frames play for each behaviour.
 * Each mood is one animation-list XML in res/drawable/ (cat_idle.xml,
 * cat_walking.xml, ...). To change the frames, order or speed of a mood,
 * edit its XML — no code change needed. To change *when* a mood plays,
 * edit the calls to catAnimator.play(...) in OverlayService.kt.
 *
 * RUN is the same walk cycle played faster, for the pet's little runs
 * across the screen (see the pet-life engine in OverlayService.kt).
 *
 * One-shot moods (HAPPY, ALERT, EXCITED, BLINK) play once and then go
 * back to the mood given in play(..., returnTo) — or to their own
 * returnTo below when none is given.
 */
enum class CatMood(
    val animRes: Int,
    val oneShot: Boolean,
    val returnTo: CatMood?,
) {
    IDLE(R.drawable.cat_idle, false, null),
    WALKING(R.drawable.cat_walking, false, null),
    RUN(R.drawable.cat_run, false, null),
    SLEEPING(R.drawable.cat_sleeping, false, null),
    HAPPY(R.drawable.cat_happy, true, IDLE),
    ALERT(R.drawable.cat_alert, true, IDLE),
    EXCITED(R.drawable.cat_excited, true, IDLE),
    BLINK(R.drawable.cat_blink, true, IDLE),
}

/** Plays CatMood animations on an ImageView, handling one-shot returns.
 *
 * The bubble passes a second ImageView holding the tail on its own layer
 * (pet_tail.png, same 205x181 canvas as the walk frames). While the pet
 * walks or runs, the body plays the tail-less animation (cat_walk_nt /
 * cat_run_nt) and the tail wags by itself, rotating around its base — so
 * the tail moves independently of the body, like the in-game battle pet.
 * Every other mood uses the full frames and hides the tail layer. The
 * panel header cat has no tail layer (tailView = null) and behaves
 * exactly as before. */
class CatAnimator(private val view: ImageView, private val tailView: ImageView? = null) {
    private val ui = Handler(Looper.getMainLooper())
    private var current: CatMood = CatMood.IDLE
    private var returnRunnable: Runnable? = null
    private var wagAnim: ObjectAnimator? = null

    /** Tail-less animation for the moods whose tail wags on its own layer. */
    private fun tailLessRes(mood: CatMood): Int? = when (mood) {
        CatMood.WALKING -> R.drawable.cat_walk_nt
        CatMood.RUN -> R.drawable.cat_run_nt
        else -> null
    }

    fun current(): CatMood = current

    fun play(mood: CatMood, returnToMood: CatMood? = null) {
        returnRunnable?.let { ui.removeCallbacks(it) }
        returnRunnable = null
        current = mood
        val nt = tailLessRes(mood)
        if (nt != null && tailView != null) {
            view.setBackgroundResource(nt)
            showTail(mood)
        } else {
            view.setBackgroundResource(mood.animRes)
            hideTail()
        }
        val anim = view.background as? AnimationDrawable ?: return
        // AnimationDrawable only animates once the view is attached.
        view.post {
            anim.stop()
            anim.start()
        }
        if (mood.oneShot) {
            val target = returnToMood ?: mood.returnTo ?: CatMood.IDLE
            var total = 0
            for (i in 0 until anim.numberOfFrames) total += anim.getDuration(i)
            val r = Runnable { play(target) }
            returnRunnable = r
            ui.postDelayed(r, (total + 100).toLong())
        }
    }

    /** Shows the tail layer and starts its wag. The pivot is the tail base
        (walk canvas 205x181, base around 60,140), so the tail swings from
        where it joins the body instead of spinning around its middle. */
    private fun showTail(mood: CatMood) {
        val tail = tailView ?: return
        tail.visibility = View.VISIBLE
        wagAnim?.cancel()
        wagAnim = null
        val startWag = {
            tail.pivotX = tail.width * 60f / 205f
            tail.pivotY = tail.height * 140f / 181f
            val amp = if (mood == CatMood.RUN) 16f else 12f
            val dur = if (mood == CatMood.RUN) 450L else 600L
            wagAnim = ObjectAnimator.ofFloat(tail, "rotation", -amp, amp).apply {
                duration = dur
                repeatCount = ObjectAnimator.INFINITE
                repeatMode = ObjectAnimator.REVERSE
                interpolator = LinearInterpolator()
                start()
            }
        }
        if (tail.width > 0 && tail.height > 0) startWag() else tail.post { startWag() }
    }

    private fun hideTail() {
        wagAnim?.cancel()
        wagAnim = null
        tailView?.visibility = View.GONE
        tailView?.rotation = 0f
    }

    fun stop() {
        returnRunnable?.let { ui.removeCallbacks(it) }
        returnRunnable = null
        hideTail()
        (view.background as? AnimationDrawable)?.stop()
    }
}

package com.secretshopcat

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.text.Editable
import android.text.TextWatcher
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

private const val REQ_CAPTURE = 42
private const val BG = 0xFF0A1328.toInt()
private const val PANEL = 0xFF111F3D.toInt()
private const val EDGE = 0xFF1E3A6B.toInt()
private const val ACCENT = 0xFF3B82F6.toInt()
private const val TEXT = 0xFFDBE7FF.toInt()
private const val MUTED = 0xFF7F93B8.toInt()
private const val GOLD = 0xFFFFD666.toInt()
private const val OK = 0xFF7EE2A8.toInt()
private const val BAD = 0xFFFF8DA1.toInt()

class MainActivity : Activity() {
    private lateinit var overlayState: TextView
    private lateinit var accState: TextView
    private lateinit var startBtn: View
    // the project's own Settings class (android.provider.Settings is imported above under the same name)
    private val prefs by lazy { com.secretshopcat.Settings(this) }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun box(color: Int, r: Int = 4) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }


    private fun text(t: String, size: Float, color: Int = TEXT, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        typeface = if (bold) Typeface.create(Typeface.SERIF, Typeface.BOLD) else Typeface.SERIF
    }

    private fun button(t: String, color: Int, onTap: () -> Unit) = text(t, 14f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER; setPadding(dp(12), dp(10), dp(12), dp(10)); background = getDrawable(R.drawable.btn_gradient)
        setOnClickListener { onTap() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        // First launch: use the phone's language automatically when it is one
        // of the supported languages, so the user never has to pick. The
        // language can still be changed later with the button at the bottom.
        if (prefs.lang == null) {
            val device = java.util.Locale.getDefault().language
            if (Lang.options.any { it.first == device }) {
                prefs.lang = device
                Lang.code = device
            } else {
                Lang.code = "en"
            }
        } else {
            Lang.code = prefs.lang!!
        }
        buildUi()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)

        if (prefs.lang == null) showLanguageDialog(first = true)
    }

    private fun buildUi() {
        // narrow phones get smaller side padding so nothing gets squeezed
        val side = if (resources.configuration.screenWidthDp < 360) dp(14) else dp(20)
        // Responsiveness: the content never stretches wider than 440dp, so on
        // a tablet, in landscape or on a very wide phone the cards and
        // buttons stay compact and centred instead of spreading edge to edge.
        // On a normal phone (< 440dp) nothing changes: it stays full width.
        val contentW = minOf(resources.configuration.screenWidthDp, 440)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(side, dp(28), side, dp(28))
        }
        // Header: the big-tail cat logo centred on top, and below it the
        // "Arkynho Boot" name image (separate images, not the banner).
        col.addView(ImageView(this).apply {
            setImageResource(R.drawable.cat_logo)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(-1, dp(90)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(2); bottomMargin = dp(2) })
        col.addView(ImageView(this).apply {
            setImageResource(R.drawable.title_text)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, LinearLayout.LayoutParams(-1, -2).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = -dp(16); bottomMargin = dp(4) })
        col.addView(text(tr("app_sub"), 12f, MUTED).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(18)) })

        fun card(title: String, body: String, state: TextView?, btn: View?) {
            val c = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = getDrawable(R.drawable.card_bg)
                // The ornate frame is an OUTER border around the content:
                // the padding clears the frame's corner decorations (sword /
                // wings / cat, ~32dp) so the text and buttons are never
                // covered by them.
                setPadding(dp(36), dp(36), dp(36), dp(32))
            }
            c.addView(text(title, 15f, TEXT, true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(-1, -2))
            c.addView(text(body, 12f, MUTED).apply { setPadding(0, dp(2), 0, dp(6)) })
            state?.let { c.addView(it) }
            btn?.let { c.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); leftMargin = dp(8); rightMargin = dp(8) }) }
            col.addView(c, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        }

        // Status lines ("ainda não permitido" / "desligado...") are centered.
        overlayState = text("", 12f, MUTED).apply { gravity = Gravity.CENTER }
        accState = text("", 12f, MUTED).apply { gravity = Gravity.CENTER }
        startBtn = button(tr("c3_btn"), ACCENT) { startCapture() }

        card(tr("c1_title"), tr("c1_body"), overlayState,
            button(tr("c1_btn"), ACCENT) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            })
        card(tr("c2_title"), tr("c2_body"), accState,
            button(tr("c2_btn"), ACCENT) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        card(tr("c3_title"), tr("c3_body"), null, startBtn)

        // Language button: narrower than the full width, aligned with the
        // card buttons (44dp from the edge: 36dp card padding + 8dp margin).
        col.addView(button(tr("lang_label") + ": " + Lang.nameOf(Lang.code), EDGE) { showLanguageDialog(first = false) },
            LinearLayout.LayoutParams(-1, -2).apply { leftMargin = dp(44); rightMargin = dp(44) })

        // App version, so the installed build is never in doubt when testing.
        col.addView(text("Arkynho Boot v" + BuildConfig.VERSION_NAME, 11f, MUTED).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(12), 0, 0)
        })

        setContentView(ScrollView(this).apply {
            setBackgroundResource(R.drawable.bg_stars)
            addView(col, FrameLayout.LayoutParams(dp(contentW), FrameLayout.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            })
        })
        refreshStates()
    }

    // ---------------------------------------------------------------- popups

    private fun popup(cancelable: Boolean, build: (LinearLayout, Dialog) -> Unit): Dialog {
        val d = Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setCancelable(cancelable)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = box(BG).apply { setStroke(dp(2), ACCENT) }
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        build(body, d)
        d.setContentView(body)
        d.window?.setBackgroundDrawableResource(android.R.color.transparent)
        d.show()
        d.window?.setLayout((resources.displayMetrics.widthPixels * 0.88).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        return d
    }

    private fun showLanguageDialog(first: Boolean) {
        popup(cancelable = !first) { body, d ->
            body.addView(text(tr("lang_title"), 16f, GOLD, true).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(10)) })

            val search = EditText(this).apply {
                hint = tr("lang_search"); setHintTextColor(MUTED); setTextColor(TEXT)
                typeface = Typeface.SERIF; textSize = 14f
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                setSingleLine(true)
                background = box(PANEL, 4).apply { setStroke(dp(2), EDGE) }
                setPadding(dp(12), dp(10), dp(12), dp(10))
            }
            body.addView(search, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })

            val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            val scroll = ScrollView(this).apply { addView(list) }
            // fixed height so the popup never grows into a long page, the list scrolls inside it
            body.addView(scroll, LinearLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * 0.42).toInt()))

            fun fill(query: String) {
                list.removeAllViews()
                val q = query.trim().lowercase()
                val shown = Lang.options.filter { (code, name) ->
                    q.isEmpty() || name.lowercase().contains(q) || code.contains(q) || (Lang.tags[code] ?: "").contains(q)
                }
                if (shown.isEmpty()) list.addView(text(tr("lang_none"), 13f, MUTED).apply { gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(16)) })
                for ((code, name) in shown) {
                    list.addView(button(name, if (code == Lang.code) ACCENT else EDGE) {
                        prefs.lang = code
                        Lang.code = code
                        d.dismiss()
                        buildUi()
                    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
                }
            }
            fill("")
            search.addTextChangedListener(object : TextWatcher {
                override fun afterTextChanged(e: Editable?) { fill(e?.toString() ?: "") }
                override fun beforeTextChanged(t: CharSequence?, st: Int, c: Int, a: Int) {}
                override fun onTextChanged(t: CharSequence?, st: Int, b: Int, c: Int) {}
            })
        }.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
    }

    // ---------------------------------------------------------------- state + capture

    override fun onResume() {
        super.onResume()
        refreshStates()
    }

    private fun refreshStates() {
        if (!::overlayState.isInitialized) return
        val overlay = Settings.canDrawOverlays(this)
        overlayState.text = tr(if (overlay) "allowed" else "not_allowed")
        overlayState.setTextColor(if (overlay) OK else BAD)
        val acc = accessibilityOn()
        accState.text = tr(if (acc) "acc_on" else "acc_off")
        accState.setTextColor(if (acc) OK else BAD)
        startBtn.alpha = if (overlay && acc) 1f else 0.5f
    }

    private fun accessibilityOn(): Boolean {
        if (BotAccessibilityService.instance != null) return true
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return enabled.contains("$packageName/")
    }

    private fun startCapture() {
        if (!Settings.canDrawOverlays(this) || !accessibilityOn()) { refreshStates(); return }
        if (OverlayService.running) { moveTaskToBack(true); return }
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CAPTURE && resultCode == RESULT_OK && data != null) {
            val i = Intent(this, OverlayService::class.java).putExtra("code", resultCode).putExtra("data", data)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
            moveTaskToBack(true)
        }
    }
}

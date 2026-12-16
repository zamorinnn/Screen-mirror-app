package com.phonecast.screen

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.net.Uri
import android.os.Looper
import android.provider.Settings
import android.text.SpannableString
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.text.style.ForegroundColorSpan

private val BG = Color.parseColor("#0E0E10")
private val SURFACE = Color.parseColor("#1A1A1E")
private val RED = Color.parseColor("#FF3B47")
private val TEXT = Color.parseColor("#F2F2F3")
private val MUTED = Color.parseColor("#9A9AA2")
private val LINE = Color.parseColor("#2A2A30")
private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

private enum class Screen { HOME, PHONE, LAPTOP }

class MainActivity : Activity() {

    private lateinit var root: FrameLayout
    private val handler = Handler(Looper.getMainLooper())
    private var screen = Screen.HOME
    private var quality = 1

    private var statusLabel: TextView? = null
    private var linkLabel: TextView? = null
    private var streamBtn: TextView? = null
    private var copyBtn: TextView? = null
    private var controlLabel: TextView? = null
    private var chips: List<TextView> = emptyList()

    private val tick = object : Runnable {
        override fun run() {
            updateUi()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        root.setBackgroundColor(BG)
        setContentView(root)
        showHome()
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (screen != Screen.HOME) showHome() else super.onBackPressed()
    }

    // ---------- small UI helpers ----------

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun shape(color: Int, radius: Int, stroke: Int = 0): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(color)
        g.cornerRadius = dp(radius).toFloat()
        if (stroke != 0) g.setStroke(dp(1), stroke)
        return g
    }

    private fun label(s: CharSequence, size: Float, color: Int = TEXT, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        return t
    }

    private fun lp(top: Int = 0): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(MATCH, WRAP)
        p.topMargin = dp(top)
        return p
    }

    private fun pill(text: String, filled: Boolean, onClick: () -> Unit): TextView {
        val t = label(text, 17f, if (filled) Color.WHITE else RED, true)
        t.gravity = Gravity.CENTER
        t.setPadding(dp(24), dp(17), dp(24), dp(17))
        t.background = if (filled) shape(RED, 30) else shape(Color.TRANSPARENT, 30, RED)
        t.setOnClickListener { onClick() }
        return t
    }

    private fun column(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.setPadding(dp(24), dp(28), dp(24), dp(28))
        return c
    }

    private fun setPage(content: LinearLayout) {
        root.removeAllViews()
        val sv = ScrollView(this)
        sv.isFillViewport = true
        sv.addView(content)
        root.addView(sv, FrameLayout.LayoutParams(MATCH, MATCH))
    }

    private fun resetRefs() {
        statusLabel = null
        linkLabel = null
        streamBtn = null
        copyBtn = null
        controlLabel = null
        chips = emptyList()
    }

    private fun backRow(title: String): LinearLayout {
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val back = label("\u2190", 28f, RED, true)
        back.setPadding(0, dp(6), dp(18), dp(6))
        back.setOnClickListener { showHome() }
        row.addView(back)
        row.addView(label(title, 28f, TEXT, true))
        return row
    }

    private fun card(title: String, sub: String, onClick: () -> Unit): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = shape(SURFACE, 24, LINE)
        c.setPadding(dp(22), dp(24), dp(22), dp(24))
        val bar = View(this)
        bar.background = shape(RED, 2)
        val barLp = LinearLayout.LayoutParams(dp(30), dp(4))
        barLp.bottomMargin = dp(14)
        c.addView(bar, barLp)
        c.addView(label(title, 26f, TEXT, true))
        c.addView(label(sub, 15f, MUTED), lp(4))
        c.setOnClickListener { onClick() }
        return c
    }

    private fun panel(): LinearLayout {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        c.background = shape(SURFACE, 22, LINE)
        c.setPadding(dp(20), dp(18), dp(20), dp(18))
        return c
    }

    private fun linkView(): TextView {
        val t = label("", 15f, TEXT)
        t.typeface = Typeface.MONOSPACE
        t.setTextIsSelectable(true)
        return t
    }

    // ---------- screens ----------

    private fun showHome() {
        screen = Screen.HOME
        resetRefs()
        val col = column()
        col.gravity = Gravity.CENTER_VERTICAL

        val title = SpannableString("PhoneCast")
        title.setSpan(ForegroundColorSpan(RED), 5, 9, 0)
        col.addView(label(title, 38f, TEXT, true))
        col.addView(label("Mirror this phone on your laptop.\nNo cables, no setup on the laptop.", 16f, MUTED), lp(8))
        col.addView(label("Which device is this?", 14f, MUTED), lp(44))
        col.addView(card("Phone", "Share this phone's screen") { showPhone() }, lp(12))
        col.addView(card("Laptop", "How to watch it on your laptop") { showLaptop() }, lp(14))
        setPage(col)
    }

    private fun showPhone() {
        screen = Screen.PHONE
        resetRefs()
        val col = column()
        col.addView(backRow("Phone"))

        val status = panel()
        val st = label("Not streaming", 20f, TEXT, true)
        val link = linkView()
        status.addView(st)
        status.addView(link, lp(12))
        col.addView(status, lp(22))
        statusLabel = st
        linkLabel = link

        val ctl = panel()
        val cl = label("Remote control: off", 17f, TEXT, true)
        controlLabel = cl
        ctl.addView(cl)
        ctl.addView(
            label(
                "Lets your laptop tap, swipe and type on this phone. Turn on PhoneCast under Accessibility \u2192 Installed apps. If the switch is greyed out: App info \u2192 \u22EE menu \u2192 Allow restricted settings, then try again.",
                13f, MUTED
            ), lp(6)
        )
        ctl.addView(pill("Open Accessibility settings", true) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }, lp(14))
        ctl.addView(pill("Open App info", false) {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + packageName))
            )
        }, lp(10))
        col.addView(ctl, lp(16))

        col.addView(label("Quality", 14f, MUTED), lp(24))
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val names = listOf("Smooth", "Balanced", "Sharp")
        val made = mutableListOf<TextView>()
        names.forEachIndexed { i, n ->
            val c = label(n, 15f, MUTED, true)
            c.gravity = Gravity.CENTER
            c.setPadding(0, dp(12), 0, dp(12))
            c.setOnClickListener {
                quality = i
                styleChips()
            }
            val p = LinearLayout.LayoutParams(0, WRAP, 1f)
            if (i > 0) p.leftMargin = dp(8)
            row.addView(c, p)
            made.add(c)
        }
        chips = made
        styleChips()
        col.addView(row, lp(8))

        val go = pill("Start streaming", true) { toggleStream() }
        streamBtn = go
        col.addView(go, lp(28))

        val copy = pill("Copy link", false) { copyLink() }
        copy.visibility = View.GONE
        copyBtn = copy
        col.addView(copy, lp(12))

        col.addView(
            label(
                "Open the link in any browser on your laptop. When Android asks what to share, choose \u201CEntire screen\u201D. Quality applies the next time you start.",
                13f, MUTED
            ), lp(22)
        )
        setPage(col)
        updateUi()
    }

    private fun showLaptop() {
        screen = Screen.LAPTOP
        resetRefs()
        val col = column()
        col.addView(backRow("Laptop"))
        col.addView(label("Nothing to install on the laptop. It just needs a browser.", 15f, MUTED), lp(14))

        val steps = panel()
        steps.addView(label("1.  Put both devices on the same network", 16f, TEXT, true))
        steps.addView(label("Same Wi-Fi, or turn on this phone's hotspot and join it from the laptop.", 14f, MUTED), lp(4))
        steps.addView(label("2.  On this phone: Phone \u2192 Start streaming", 16f, TEXT, true), lp(18))
        steps.addView(label("Allow screen capture when Android asks.", 14f, MUTED), lp(4))
        steps.addView(label("3.  Open the link on your laptop", 16f, TEXT, true), lp(18))
        steps.addView(label("Type it into the browser's address bar. Click and drag with the mouse, type on your keyboard, and use Edit keys to map keys.", 14f, MUTED), lp(4))
        col.addView(steps, lp(20))

        col.addView(label("Link for your laptop", 14f, MUTED), lp(24))
        val box = panel()
        val link = linkView()
        box.addView(link)
        col.addView(box, lp(8))
        linkLabel = link

        val copy = pill("Copy link", false) { copyLink() }
        copy.visibility = View.GONE
        copyBtn = copy
        col.addView(copy, lp(14))

        col.addView(pill("Go to Phone screen", true) { showPhone() }, lp(14))
        setPage(col)
        updateUi()
    }

    private fun styleChips() {
        chips.forEachIndexed { i, c ->
            val on = i == quality
            c.setTextColor(if (on) Color.WHITE else MUTED)
            c.background = if (on) shape(RED, 20) else shape(SURFACE, 20, LINE)
        }
    }

    // ---------- state ----------

    private fun currentUrls(): List<String> {
        if (!ScreenService.running || ScreenService.port == 0) return emptyList()
        return NetUtil.ipv4Addresses(this).map { "http://$it:${ScreenService.port}/?k=${ScreenService.key}" }
    }

    private fun updateUi() {
        if (screen == Screen.HOME) return
        val running = ScreenService.running
        val urls = currentUrls()

        statusLabel?.let {
            val n = ScreenService.clients
            it.text = when {
                running && n > 0 -> "Live \u00B7 $n watching"
                running -> "Live \u00B7 waiting for laptop"
                ScreenService.error != null -> ScreenService.error ?: ""
                else -> "Not streaming"
            }
            it.setTextColor(if (running) RED else TEXT)
        }

        linkLabel?.text = when {
            !running -> "Start streaming to get your link."
            urls.isEmpty() -> "No network found yet. Connect to Wi-Fi or turn on this phone's hotspot. The link appears here."
            else -> urls.joinToString("\n\n")
        }

        streamBtn?.let {
            it.text = if (running) "Stop streaming" else "Start streaming"
            it.setTextColor(if (running) RED else Color.WHITE)
            it.background = if (running) shape(Color.TRANSPARENT, 30, RED) else shape(RED, 30)
        }
        controlLabel?.let {
            val on = ControlService.available()
            it.text = if (on) "Remote control: ON" else "Remote control: off"
            it.setTextColor(if (on) RED else TEXT)
        }
        copyBtn?.visibility = if (running && urls.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun copyLink() {
        val u = currentUrls().firstOrNull() ?: return
        val cm = getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("PhoneCast link", u))
        Toast.makeText(this, "Link copied", Toast.LENGTH_SHORT).show()
    }

    // ---------- start / stop ----------

    private fun toggleStream() {
        if (ScreenService.running) {
            startService(Intent(this, ScreenService::class.java).setAction(ScreenService.ACTION_STOP))
            return
        }
        ScreenService.error = null
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
        } else {
            launchProjection()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 2) launchProjection()
    }

    @Suppress("DEPRECATION")
    private fun launchProjection() {
        val mpm = getSystemService(MediaProjectionManager::class.java)
        startActivityForResult(mpm.createScreenCaptureIntent(), 1001)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null) {
            val i = Intent(this, ScreenService::class.java)
            i.putExtra("code", resultCode)
            i.putExtra("data", data)
            i.putExtra("quality", quality)
            startForegroundService(i)
        }
    }
}

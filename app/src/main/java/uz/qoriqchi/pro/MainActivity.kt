package uz.qoriqchi.pro

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.app.KeyguardManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    /** Rang palitrasi: telefon sozlamasiga qarab qorong'i yoki yorug'. */
    private class Pal(val dark: Boolean) {
        val bg = if (dark) 0xFF0B1220.toInt() else 0xFFF4F7FB.toInt()
        val card = if (dark) 0xFF141C2F.toInt() else 0xFFFFFFFF.toInt()
        val ink = if (dark) 0xFFF1F5F9.toInt() else 0xFF0F172A.toInt()
        val sub = if (dark) 0xFF8FA0BC.toInt() else 0xFF5B6B85.toInt()
        val field = if (dark) 0xFF0F1626.toInt() else 0xFFF1F4FA.toInt()
        val line = if (dark) 0xFF223049.toInt() else 0xFFE3E8F2.toInt()
        val accent = 0xFF3B82F6.toInt()
        val accent2 = 0xFF0891B2.toInt()
        val good = 0xFF16A34A.toInt()
        val warn = 0xFFF59E0B.toInt()
        val bad = 0xFFDC2626.toInt()
    }

    /** Xavfsizlik halqasi: foiz, ravon to'lish va tekshiruv paytidagi aylanuvchi yoy. */
    private class ScoreRing(
        ctx: Context,
        private val color: Int,
        private val track: Int,
        private val labelColor: Int
    ) : View(ctx) {
        var ratio = 0f
        var customLabel: String? = null
        private var angle = 0f
        private var spinning = false
        private var spinStart = 0L
        private var filling = false
        private var fillStart = 0L
        private var fillTarget = 0f
        private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }

        // Vaqtga asoslangan chizish: tizimdagi "animatsiya o'chirilgan" / quvvat tejash
        // sozlamasi ta'sir qilmaydi.
        fun startSpin() {
            if (spinning) return
            spinning = true
            spinStart = SystemClock.uptimeMillis()
            postInvalidateOnAnimation()
        }

        fun stopSpin() {
            spinning = false
            invalidate()
        }

        /** Halqani 0 dan berilgan qiymatgacha ravon to'ldiradi. */
        fun fillTo(target: Float) {
            fillTarget = target
            fillStart = SystemClock.uptimeMillis()
            filling = true
            ratio = 0f
            postInvalidateOnAnimation()
        }

        override fun onDetachedFromWindow() {
            spinning = false
            filling = false
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            val now = SystemClock.uptimeMillis()
            if (spinning) angle = ((now - spinStart) % 1100L) / 1100f * 360f
            if (filling) {
                val t = ((now - fillStart) / 900f).coerceIn(0f, 1f)
                ratio = fillTarget * (1f - (1f - t) * (1f - t))
                if (t >= 1f) filling = false
            }
            val w = width.toFloat()
            val h = height.toFloat()
            val side = minOf(w, h)
            val stroke = side * 0.085f
            arc.strokeWidth = stroke
            val left = (w - side) / 2f + stroke
            val top = (h - side) / 2f + stroke
            val box = RectF(left, top, left + side - 2 * stroke, top + side - 2 * stroke)
            arc.color = track
            canvas.drawArc(box, 0f, 360f, false, arc)
            arc.color = color
            val sweep = 360f * ratio.coerceIn(0f, 1f)
            if (sweep > 0f) canvas.drawArc(box, -90f, sweep, false, arc)
            if (spinning) {
                arc.color = color
                canvas.drawArc(box, -90f + angle, 100f, false, arc)
            }
            txt.color = labelColor
            txt.textSize = side * 0.25f
            val label = customLabel ?: "${(ratio.coerceIn(0f, 1f) * 100).toInt()}%"
            canvas.drawText(label, w / 2f, h / 2f + txt.textSize * 0.35f, txt)
            if (spinning || filling) postInvalidateOnAnimation()
        }
    }

    private lateinit var pal: Pal
    private lateinit var results: LinearLayout
    private lateinit var events: LinearLayout
    private lateinit var status: TextView
    private lateinit var linkInput: EditText
    private lateinit var keyInput: EditText
    private lateinit var guardCard: LinearLayout
    private lateinit var guardTitle: TextView
    private lateinit var guardSub: TextView
    private lateinit var guardSwitch: Switch
    private lateinit var permBox: LinearLayout
    private lateinit var clipBox: LinearLayout
    private lateinit var summaryBox: LinearLayout
    private lateinit var homeBox: LinearLayout
    private var mainView: View? = null
    private lateinit var headPill: TextView
    private var scanRing: ScoreRing? = null
    private var scanSub: TextView? = null
    private var scanBar: ProgressBar? = null
    private var scanRadar: RadarView? = null
    private lateinit var shieldStatus: TextView
    private lateinit var shieldBtn: TextView
    private lateinit var baseInfo: TextView
    private var lastText = ""
    private lateinit var callStatus: TextView
    private lateinit var callBtn: TextView
    private lateinit var callInput: EditText
    private lateinit var callModeInfo: TextView
    private lateinit var heroBox: LinearLayout
    private lateinit var tgProgress: TextView
    private lateinit var tgTrusted: TextView
    private lateinit var pwInfo: TextView
    private var scrollRoot: ScrollView? = null
    private lateinit var msgInput: EditText
    private lateinit var msgCard: View
    private var audit: Map<String, List<Pair<String, String>>>? = null
    private var updating = false
    private var started = false
    private var pendingIntent: Intent? = null

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val prefs get() = getSharedPreferences("qp", Context.MODE_PRIVATE)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun showCrash(err: String) {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(24))
        }
        col.addView(TextView(this).apply {
            text = "Oldingi ishga tushirishda xato bo'lgan. Shu matnni yuboring:"
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
        })
        col.addView(TextView(this).apply {
            text = err
            textSize = 10f
            setTextIsSelectable(true)
        })
        col.addView(Button(this).apply {
            text = "Ulashish"
            setOnClickListener {
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, err)
                }
                startActivity(Intent.createChooser(i, "Xato matnini ulashish"))
            }
        })
        col.addView(Button(this).apply {
            text = "Tozalash va qayta ochish"
            setOnClickListener {
                CrashLog.clear(this@MainActivity)
                recreate()
            }
        })
        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        val lastErr = CrashLog.read(this)
        if (lastErr != null) {
            showCrash(lastErr)
            return
        }
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        pal = Pal(night)
        window.statusBarColor = pal.bg
        window.navigationBarColor = pal.bg
        if (!night) {
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        pendingIntent = intent
        startApp()
    }

    private fun startApp() {
        if (started) return
        started = true
        buildUi()
        handleIntent(pendingIntent)
        pendingIntent = null
        if (prefs.getBoolean("guard", false)) startGuard()
        if (prefs.getBoolean("guard", false)) DailyScanService.schedule(this)
        refreshSummary()
        refreshGuardUi()
        refreshEvents()
        checkClipboard()
        if (!prefs.getBoolean("onb", false)) showOnboarding()
    }

    override fun onResume() {
        super.onResume()
        if (started) {
            refreshSummary()
            refreshGuardUi()
            refreshEvents()
            refreshShieldUi()
            refreshCallUi()
            refreshHero()
            Blocklist.maybeRefresh(applicationContext)
            PermWatch.checkIfDue(applicationContext)
            refreshUnknown()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && started) checkClipboard()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (started) handleIntent(intent) else pendingIntent = intent
    }

    // ---------- Dizayn yordamchilari ----------

    private fun shape(color: Int, radius: Int, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    /** a va b ranglarni t (0..1) nisbatda aralashtiradi. */
    private fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val r = (Color.red(a) * (1 - k) + Color.red(b) * k).toInt()
        val g = (Color.green(a) * (1 - k) + Color.green(b) * k).toInt()
        val bl = (Color.blue(a) * (1 - k) + Color.blue(b) * k).toInt()
        return Color.rgb(r, g, bl)
    }

    private fun gradBg(c1: Int, c2: Int, radius: Int, stroke: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2)).apply {
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), stroke)
        }

    /** Rangli ikonka nishoni, sarlavha va izoh. */
    private fun cardHeader(icon: String, title: String, sub: String, color: Int): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val badge = TextView(this@MainActivity).apply {
                text = icon
                textSize = 18f
                gravity = Gravity.CENTER
                background = gradBg(mix(pal.card, color, 0.34f), mix(pal.card, color, 0.14f), 14, mix(pal.line, color, 0.45f))
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            }
            val texts = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = dp(12) }
                addView(tv(title, 16f, true))
                addView(tv(sub, 12f, false, pal.sub))
            }
            addView(badge)
            addView(texts)
        }

    private fun ripple(content: Drawable): Drawable =
        RippleDrawable(ColorStateList.valueOf(0x33808080), content, null)

    private fun lp(top: Int = 0) = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top) }

    private fun tv(s: String, size: Float, bold: Boolean = false, color: Int = pal.ink) =
        TextView(this).apply {
            text = s
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setLineSpacing(0f, 1.12f)
            setPadding(0, dp(2), 0, dp(2))
        }

    /** Bosilganda yengil kichrayish animatsiyasi. */
    private fun pressable(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN ->
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
    }

    private fun card(top: Int = 12): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(16), dp(18), dp(16))
        background = shape(pal.card, 20, pal.line)
        elevation = dp(if (pal.dark) 0 else 2).toFloat()
        layoutParams = lp(top)
    }

    private fun button(label: String, fill: Int, textColor: Int = Color.WHITE, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(textColor)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = ripple(
                GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(fill, mix(fill, Color.WHITE, 0.2f)))
                    .apply { cornerRadius = dp(16).toFloat() }
            )
            isClickable = true
            setOnClickListener { onClick() }
            pressable(this)
            layoutParams = lp(10)
        }

    private fun field(hintText: String): EditText = EditText(this).apply {
        hint = hintText
        setHintTextColor(pal.sub)
        setTextColor(pal.ink)
        textSize = 15f
        setSingleLine(true)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = shape(pal.field, 14, pal.line)
        layoutParams = lp(10)
    }

    private fun tile(icon: String, title: String, sub: String, color: Int, onClick: () -> Unit): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = ripple(gradBg(mix(pal.card, color, 0.24f), pal.card, 22, mix(pal.line, color, 0.5f)))
            elevation = dp(if (pal.dark) 0 else 3).toFloat()
            isClickable = true
            setOnClickListener { onClick() }
            pressable(this)
            val badge = TextView(this@MainActivity).apply {
                text = icon
                textSize = 22f
                gravity = Gravity.CENTER
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(color, mix(color, pal.accent2, 0.45f)))
                    .apply { cornerRadius = dp(16).toFloat() }
                layoutParams = LinearLayout.LayoutParams(dp(50), dp(50)).apply { bottomMargin = dp(10) }
            }
            addView(badge)
            addView(tv(title, 15f, true))
            addView(tv(sub, 12f, false, pal.sub))
        }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun tileRow(a: LinearLayout, b: LinearLayout): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = lp(12)
        }
        a.layoutParams = LinearLayout.LayoutParams(0, MATCH, 1f).apply { rightMargin = dp(6) }
        b.layoutParams = LinearLayout.LayoutParams(0, MATCH, 1f).apply { leftMargin = dp(6) }
        row.addView(a)
        row.addView(b)
        return row
    }

    /** Natijalar ko'rinadigan joyga sahifani suradi. */
    private fun scrollToResults() {
        val sv = scrollRoot ?: return
        sv.post { sv.smoothScrollTo(0, (status.top - dp(8)).coerceAtLeast(0)) }
    }

    private fun focusMessage() {
        val sv = scrollRoot ?: return
        sv.post { sv.smoothScrollTo(0, (msgCard.top - dp(8)).coerceAtLeast(0)) }
        msgInput.requestFocus()
    }

    private fun openSettings(action: String) {
        try {
            startActivity(Intent(action))
        } catch (e: Exception) {
            toast("Sozlamani ochib bo'lmadi")
        }
    }

    private fun stateColor(state: Int): Int = when (state) {
        0 -> pal.good
        1 -> pal.warn
        2 -> pal.bad
        else -> pal.sub
    }

    private fun stateIcon(state: Int): String = when (state) {
        0 -> "✅"
        1 -> "⚠️"
        2 -> "⛔"
        else -> "❔"
    }

    // ---------- Telefon sog'lig'i ----------

    private fun showHealth() {
        results.removeAllViews()
        status.text = "Telefon sog'lig'i tekshirilmoqda…"
        status.setTextColor(pal.ink)
        scrollToResults()
        Thread {
            val h = try {
                PhoneHealth.run(this)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (h == null) {
                    status.text = "Tekshirib bo'lmadi."
                    return@runOnUiThread
                }
                status.text = ""
                renderHealth(h)
            }
        }.start()
    }

    private fun renderHealth(h: HealthResult) {
        results.removeAllViews()
        val tone = when {
            h.score >= 80 -> pal.good
            h.score >= 55 -> pal.warn
            else -> pal.bad
        }
        val head = card(0)
        head.background = gradBg(mix(pal.card, tone, 0.28f), pal.card, 22, mix(pal.line, tone, 0.6f))
        val ring = ScoreRing(this, tone, pal.line, pal.ink)
        ring.customLabel = "${h.score}"
        ring.layoutParams = LinearLayout.LayoutParams(dp(130), dp(130)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
        head.addView(ring)
        ring.fillTo(h.score / 100f)
        val title = when {
            h.score >= 80 -> "Telefoningiz yaxshi himoyalangan"
            h.score >= 55 -> "Bir necha joyni tuzatish kerak"
            else -> "Telefon himoyasi zaif"
        }
        head.addView(tv(title, 17f, true, tone).apply { gravity = Gravity.CENTER })
        head.addView(tv("Telefon sozlamalari bo'yicha ball: ${h.score} / 100", 12f, false, pal.sub).apply { gravity = Gravity.CENTER })
        results.addView(head)

        // Avval muammolar, keyin yaxshilari
        val sorted = h.checks.sortedWith(compareBy<HealthCheck> { if (it.state == 0) 1 else 0 })
        for (c in sorted) {
            val col = stateColor(c.state)
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = shape(pal.card, 16, mix(pal.line, col, 0.5f))
                layoutParams = lp(10)
            }
            box.addView(tv(stateIcon(c.state) + "  " + c.title, 15f, true, if (c.state == 0) pal.ink else col))
            box.addView(tv(c.detail, 13f, false, pal.sub))
            val fix = c.fix
            if (fix != null && (c.state == 1 || c.state == 2)) {
                val r = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = lp(8)
                }
                r.addView(smallBtn("Sozlamani ochish") { openSettings(fix) })
                box.addView(r)
            }
            results.addView(box)
        }
        results.addView(tv("Bu tekshiruv telefon sozlamalariga qaraydi. Zararli ilova bo'lmasligiga kafolat emas.", 11f, false, pal.sub).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        })
    }

    // ---------- Ilova kelib chiqishi ----------

    private fun showOrigin() {
        results.removeAllViews()
        status.text = L("Ilovalar manbasi aniqlanmoqda…", "Определяется источник приложений…", "Detecting app sources…")
        status.setTextColor(pal.ink)
        scrollToResults()
        Thread {
            val list = try {
                Origin.list(this)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (list == null) {
                    status.text = L("Ro'yxatni olib bo'lmadi.", "Не удалось получить список.", "Couldn't load the list.")
                    return@runOnUiThread
                }
                status.text = ""
                renderOrigin(list)
            }
        }.start()
    }

    private fun renderOrigin(list: List<AppOrigin>) {
        results.removeAllViews()
        val q = Quarantine.all(this)
        val store = list.count { it.kind == 0 }
        val manual = list.count { it.kind == 1 }
        val unknown = list.count { it.kind == 2 }
        val inQuar = list.count { it.pkg in q }
        val head = card(0)
        head.addView(cardHeader("🧭", L("Ilovalar nazorati", "Контроль приложений", "App control"), L("Ilovani kim o'rnatgan, qaysilari shubhali va karantinda. Do'kondan tashqari ilovalar xavfliroq.", "Кто установил приложение, какие подозрительны и какие в карантине. Приложения не из магазина опаснее.", "Who installed each app, which are suspicious and which are quarantined. Apps from outside the store are riskier."), 0xFF0EA5E9.toInt()))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = lp(12)
        }
        row.addView(counterTile(store, L("Do'kondan", "Из магазина", "From store"), pal.good))
        row.addView(counterTile(manual, L("APK orqali", "Через APK", "Via APK"), pal.warn))
        row.addView(counterTile(unknown, L("Noma'lum", "Неизвестно", "Unknown"), pal.bad))
        row.addView(counterTile(inQuar, L("Karantinda", "В карантине", "Quarantined"), 0xFFE11D48.toInt()))
        head.addView(row)
        head.addView(
            tv(
                L("Eslatma: Android boshqa ilovani o'chirmasdan bloklashga ruxsat bermaydi. Karantin ro'yxat tutadi va xavfli ruxsatlarni ko'rsatadi; ularni olib tashlash yoki ilovani o'chirish o'zingizning tasdig'ingiz bilan bo'ladi.", "Примечание: Android не позволяет блокировать чужое приложение без удаления. Карантин ведёт список и показывает опасные разрешения; убрать их или удалить приложение можно только с вашего подтверждения.", "Note: Android does not let one app block another without uninstalling it. Quarantine keeps a list and shows risky permissions; removing them or uninstalling the app is done only with your confirmation."),
                11f, false, pal.sub
            ).apply { layoutParams = lp(10) }
        )
        results.addView(head)

        val shown = list.filter { it.kind != 0 || it.pkg in q }.sortedByDescending { it.pkg in q }
        if (shown.isEmpty()) {
            results.addView(card().apply {
                addView(tv(L("Hamma ilova rasmiy do'kondan o'rnatilgan. Yaxshi holat.", "Все приложения установлены из официального магазина. Всё хорошо.", "All apps are installed from the official store. All good."), 14f, true, pal.good))
            })
            return
        }
        val fmt = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
        val week = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
        for (a in shown.take(60)) {
            val quar = a.pkg in q
            val col = if (quar) 0xFFE11D48.toInt() else if (a.kind == 1) pal.warn else pal.bad
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = shape(pal.card, 16, mix(pal.line, col, 0.5f))
                layoutParams = lp(10)
            }
            val fresh = if (a.installedAt >= week) "  🆕" else ""
            box.addView(tv((if (quar) "🧪  " else "") + a.label + fresh, 15f, true))
            box.addView(tv(a.via, 13f, true, if (a.kind == 0) pal.sub else col))
            box.addView(tv(L("O'rnatilgan", "Установлено", "Installed") + ": ${fmt.format(Date(a.installedAt))}  •  ${a.pkg}", 11f, false, pal.sub))
            if (quar) {
                val granted = Quarantine.grantedRisky(this, a.pkg)
                if (granted.isEmpty()) {
                    box.addView(tv(L("Hozir berilgan xavfli ruxsat yo'q.", "Сейчас опасных разрешений нет.", "No risky permissions granted now."), 13f, false, pal.good))
                } else {
                    box.addView(tv(L("Berilgan ruxsatlar: ", "Выданные разрешения: ", "Granted permissions: ") + granted.joinToString(", "), 13f, true, pal.bad))
                }
            }
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = lp(8)
            }
            r.addView(smallBtn(L("Tekshirish", "Проверить", "Check")) { checkOriginApp(a, box) })
            if (quar) {
                r.addView(smallBtn(L("Ruxsatlar", "Разрешения", "Permissions")) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")))
                })
            } else {
                r.addView(smallBtn(L("Karantin", "В карантин", "Quarantine")) {
                    Quarantine.add(this, a.pkg)
                    toast(L("Karantinga qo'shildi", "Добавлено в карантин", "Added to quarantine"))
                    renderOrigin(list)
                })
            }
            val r2 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = lp(6)
            }
            if (quar) {
                r2.addView(smallBtn(L("Chiqarish", "Убрать", "Release")) {
                    Quarantine.remove(this, a.pkg)
                    renderOrigin(list)
                })
            }
            r2.addView(smallBtn(L("O'chirish", "Удалить", "Uninstall")) {
                startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")))
            })
            box.addView(r)
            box.addView(r2)
            results.addView(box)
        }
    }

    private fun checkOriginApp(a: AppOrigin, box: View) {
        toast(L("Tekshirilmoqda…", "Проверяется…", "Checking…"))
        Thread {
            val rep = try {
                Scanner.analyzePackage(this, a.pkg)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (rep == null) {
                    toast(L("Ilovani tekshirib bo'lmadi", "Не удалось проверить приложение", "Couldn't check the app"))
                    return@runOnUiThread
                }
                val idx = results.indexOfChild(box)
                if (idx >= 0) {
                    results.removeViewAt(idx)
                    showReport(rep, true, idx)
                }
            }
        }.start()
    }

    // ---------- Karantin ----------

    private fun showQuarantine() {
        showOrigin()
    }

    private fun renderQuarantine() {
        results.removeAllViews()
        val list = Quarantine.active(this)
        val head = card(0)
        head.addView(cardHeader("🧪", "Karantin", "Shubhali ilovalar shu yerda yig'ib qo'yiladi: ruxsatlarini olib, keyin o'chirasiz.", 0xFFE11D48.toInt()))
        head.addView(
            tv(
                "Eslatma: Android boshqa ilovani o'chirmasdan bloklashga ruxsat bermaydi. Karantin ro'yxat tutadi va ilovaning xavfli ruxsatlarini ko'rsatadi, ularni olib tashlash yoki ilovani o'chirish o'zingizning tasdig'ingiz bilan bo'ladi.",
                12f, false, pal.sub
            )
        )
        results.addView(head)
        if (list.isEmpty()) {
            results.addView(card().apply {
                addView(tv("Karantin bo'sh.", 15f, true))
                addView(tv("Ilova hisobotidagi «Karantin» tugmasi yoki «Kelib chiqishi» ro'yxati orqali ilova qo'shiladi.", 12f, false, pal.sub))
            })
            return
        }
        val pm = packageManager
        for (pkg in list) {
            val label = try {
                pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
            } catch (e: Exception) {
                pkg
            }
            val granted = Quarantine.grantedRisky(this, pkg)
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = shape(pal.card, 16, mix(pal.line, 0xFFE11D48.toInt(), 0.5f))
                layoutParams = lp(10)
            }
            box.addView(tv("🧪  $label", 15f, true))
            box.addView(tv(pkg, 11f, false, pal.sub))
            if (granted.isEmpty()) {
                box.addView(tv("Hozir berilgan xavfli ruxsat yo'q.", 13f, false, pal.good))
            } else {
                box.addView(tv("Berilgan ruxsatlar: " + granted.joinToString(", "), 13f, true, pal.bad))
            }
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = lp(8)
            }
            r.addView(smallBtn("Ruxsatlarni olish") {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
                )
            })
            r.addView(smallBtn("O'chirish") {
                startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")))
            })
            r.addView(smallBtn("Chiqarish") {
                Quarantine.remove(this, pkg)
                renderQuarantine()
            })
            box.addView(r)
            results.addView(box)
        }
    }

    // ---------- Xabar qalqoni, oila, baza ----------

    private fun shieldEnabled(): Boolean {
        val s = try {
            Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        } catch (e: Exception) {
            null
        }
        return s != null && s.contains(packageName)
    }

    private fun refreshShieldUi() {
        val on = shieldEnabled()
        shieldStatus.text = if (on) {
            L("✅ Faol: kelgan SMS va xabarlar firibgarlikka tekshiriladi.", "✅ Активно: входящие SMS и сообщения проверяются на мошенничество.", "✅ Active: incoming SMS and messages are checked for scams.")
        } else {
            L("Hozir o'chiq. Yoqish uchun bildirishnomalarni o'qish ruxsatini bering.", "Сейчас выключено. Для включения дайте разрешение на чтение уведомлений.", "Currently off. Grant notification access to enable.")
        }
        shieldStatus.setTextColor(if (on) pal.good else pal.warn)
        shieldBtn.visibility = if (on) View.GONE else View.VISIBLE
        syncPills()
    }

    private fun callShieldOn(): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        return try {
            val rm = getSystemService(android.app.role.RoleManager::class.java)
            rm != null && rm.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)
        } catch (e: Exception) {
            false
        }
    }

    private fun refreshCallUi() {
        val on = callShieldOn()
        callStatus.text = if (on) {
            L("✅ Faol: noma'lum yoki xavfli raqamdan qo'ng'iroq kelsa, ogohlantiriladi.", "✅ Активно: предупредит при звонке с неизвестного или опасного номера.", "✅ Active: warns about calls from unknown or dangerous numbers.")
        } else {
            L("Hozir o'chiq. Yoqish uchun Qo'riqchi Pro ni qo'ng'iroq filtri qilib tanlang.", "Сейчас выключено. Выберите Qo'riqchi Pro фильтром звонков.", "Currently off. Choose Qo'riqchi Pro as the call filter.")
        }
        callStatus.setTextColor(if (on) pal.good else pal.warn)
        callBtn.visibility = if (on) View.GONE else View.VISIBLE
        val md = CallRisk.mode(this)
        callModeInfo.text = L(
            "Xavfli (78) raqam uchun hozir: " + (if (md == "reject") "rad etish" else if (md == "silence") "ovozsiz qilish" else "faqat ogohlantirish"),
            "Для опасного номера (78) сейчас: " + (if (md == "reject") "отклонять" else if (md == "silence") "без звука" else "только предупреждать"),
            "For a risky (78) number now: " + (if (md == "reject") "reject" else if (md == "silence") "silence" else "warn only")
        )
        callModeInfo.setTextColor(pal.ink)
        syncPills()
    }

    private fun setCallMode(mode: String) {
        prefs.edit().putString("call_mode", mode).apply()
        refreshCallUi()
    }

    private fun requestContacts() {
        if (CallRisk.hasContactsAccess(this)) {
            toast(L("Kontaktlarga ruxsat berilgan", "Доступ к контактам уже есть", "Contacts access is already granted"))
            return
        }
        requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 51)
    }

    /** Bosh ekrandagi umumiy himoya holati: nima yoqilgan, nima yoqilmagan. */
    private class HeroItem(val label: String, val on: Boolean, val fix: () -> Unit)

    private fun refreshHero() {
        if (!::heroBox.isInitialized) return
        heroBox.removeAllViews()
        val items = listOf(
            HeroItem(L("Xabar qalqoni: SMS va Telegram", "Щит сообщений: SMS и Telegram", "Message shield: SMS and Telegram"), shieldEnabled()) {
                openSettings("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
            },
            HeroItem(L("Qo'ng'iroq qalqoni: 78 va chet el raqamlari", "Щит звонков: номера 78 и иностранные", "Call shield: 78 and foreign numbers"), callShieldOn()) {
                requestCallRole()
            },
            HeroItem(L("Kontaktlarga ruxsat: tanish raqamni ajratish", "Доступ к контактам: отличать знакомые номера", "Contacts access: tell known numbers apart"), CallRisk.hasContactsAccess(this)) {
                requestContacts()
            },
            HeroItem(L("Telegram qalqoni: 3 qadam bajarilgan", "Щит Telegram: выполнены 3 шага", "Telegram shield: 3 steps done"), TgShield.stepsDone(this) == 3) {
                toast(L("«Telegram qalqoni» kartasidagi qadamlarni bajaring", "Выполните шаги в карточке «Щит Telegram»", "Complete the steps in the Telegram shield card"))
            },
            HeroItem(L("Real vaqt himoyasi: yangi ilova va APK", "Защита в реальном времени: новые приложения и APK", "Real-time protection: new apps and APKs"), prefs.getBoolean("guard", false)) {
                guardSwitch.isChecked = true
            }
        )
        val onCount = items.count { it.on }
        val tone = if (onCount == items.size) pal.good else if (onCount >= 2) pal.warn else pal.bad
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(12))
            background = gradBg(mix(pal.card, tone, 0.26f), pal.card, 22, mix(pal.line, tone, 0.6f))
            layoutParams = lp(16)
        }
        c.addView(tv(L("Firibgarlikdan himoya: $onCount/${items.size}", "Защита от мошенников: $onCount/${items.size}", "Scam protection: $onCount/${items.size}"), 18f, true))
        c.addView(
            tv(
                if (onCount == items.size) L("Hamma asosiy qalqonlar yoqilgan.", "Все основные щиты включены.", "All main shields are on.")
                else L("Yoqilmagan qatorni bosib, yoqing.", "Нажмите на невключённую строку, чтобы включить.", "Tap a row that is off to turn it on."),
                12f, false, pal.sub
            )
        )
        for (item in items) {
            val row = tv(
                (if (item.on) "✅  " else "⚠️  ") + item.label + (if (item.on) "" else "  ›"),
                13f, !item.on, if (item.on) pal.ink else pal.warn
            )
            row.setPadding(0, dp(9), 0, dp(9))
            if (!item.on) {
                row.isClickable = true
                row.setOnClickListener { item.fix() }
            }
            c.addView(row)
        }
        heroBox.addView(c)
    }

    /** «Hozir menga qo'ng'iroq qilishyapti»: bosqichma-bosqich harakatlar. */
    private fun showSos() {
        results.removeAllViews()
        status.text = ""
        val c = card(0)
        c.background = gradBg(mix(pal.card, pal.bad, 0.22f), pal.card, 22, mix(pal.line, pal.bad, 0.6f))
        c.addView(tv(L("To'xtang. Quyidagini bajaring", "Остановитесь. Сделайте следующее", "Stop. Do the following"), 19f, true, pal.bad))
        val steps = listOf(
            L("1) Qo'ng'iroqni tugating. Qayta qo'ng'iroq qilmang, «bank xodimi» bilan gaplashishda davom etmang.",
                "1) Завершите звонок. Не перезванивайте и не продолжайте разговор с «сотрудником банка».",
                "1) Hang up. Do not call back or keep talking to the \"bank employee\"."),
            L("2) Hech kimga SMS-kod, Telegram kodi, karta raqami, amal qilish muddati yoki PIN aytmang. Bank bularni so'ramaydi.",
                "2) Никому не называйте SMS-коды, код Telegram, номер карты, срок действия и PIN. Банк их не спрашивает.",
                "2) Tell no one any SMS or Telegram code, card number, expiry date or PIN. A bank never asks for them."),
            L("3) Ilova o'rnatgan yoki fayl ochgan bo'lsangiz: Wi-Fi va mobil internetni o'chiring, so'ng «Ilovalarimni tekshir» ni bosing va tanimaydigan ilovani o'chiring.",
                "3) Если вы установили приложение или открыли файл: отключите Wi-Fi и мобильный интернет, затем нажмите «Проверить приложения» и удалите незнакомое.",
                "3) If you installed an app or opened a file: turn off Wi-Fi and mobile data, then tap \"Scan my apps\" and remove anything unfamiliar."),
            L("4) Bankka o'zingiz (rasmiy raqam yoki bank ilovasi orqali) murojaat qilib, kartani bloklang. Tezkor murojaat pulni saqlab qolish imkonini oshiradi.",
                "4) Сами обратитесь в банк (по официальному номеру или через приложение банка) и заблокируйте карту. Быстрое обращение повышает шансы сохранить деньги.",
                "4) Contact your bank yourself (official number or bank app) and block the card. Acting fast improves the chance of saving the money."),
            L("5) Telegram: Sozlamalar → Qurilmalar bo'limida begona seanslarni tugating va ikki bosqichli parolni yoqing.",
                "5) Telegram: Настройки → Устройства: завершите чужие сеансы и включите двухэтапную проверку.",
                "5) Telegram: Settings → Devices: end unknown sessions and enable two-step verification.")
        )
        for (s in steps) c.addView(tv(s, 14f).apply { layoutParams = lp(10) })
        results.addView(c)
        results.addView(button(L("📱 Ilovalarimni tekshir", "📱 Проверить приложения", "📱 Scan my apps"), 0xFF2563EB.toInt()) { scanInstalled() })
        results.addView(button(L("🧾 Politsiya uchun dalil to'plami", "🧾 Сбор доказательств для полиции", "🧾 Evidence report for the police"), 0xFF7C3AED.toInt()) { buildEvidence() })
        scrollToResults()
    }

    private fun openTelegram() {
        for (p in TgShield.PKGS) {
            val i = packageManager.getLaunchIntentForPackage(p)
            if (i != null) {
                startActivity(i)
                return
            }
        }
        toast(L("Telegram topilmadi", "Telegram не найден", "Telegram not found"))
    }

    private fun readTrusted(uri: android.net.Uri) {
        try {
            val cur = contentResolver.query(
                uri,
                arrayOf(
                    android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER
                ),
                null, null, null
            )
            if (cur != null) {
                if (cur.moveToFirst()) TgShield.setTrusted(this, cur.getString(0) ?: "", cur.getString(1) ?: "")
                cur.close()
            }
        } catch (e: Exception) {
            toast(L("Kontaktni o'qib bo'lmadi", "Не удалось прочитать контакт", "Could not read the contact"))
        }
        refreshTgTrusted()
    }

    private fun refreshTgTrusted() {
        val n = TgShield.trustedNumber(this)
        tgTrusted.text = if (n.isBlank()) {
            L("Ishonchli odam: tanlanmagan", "Доверенное лицо: не выбрано", "Trusted person: not chosen")
        } else {
            L("Ishonchli odam: ", "Доверенное лицо: ", "Trusted person: ") + TgShield.trustedName(this) + " " + n
        }
    }

    private fun updateTgProgress() {
        tgProgress.text = L(
            "Himoya: ${TgShield.stepsDone(this)}/3 qadam",
            "Защита: ${TgShield.stepsDone(this)}/3 шагов",
            "Protection: ${TgShield.stepsDone(this)}/3 steps"
        )
    }

    /** Telegram akkauntini egallab olishdan himoya: oddiy 3 qadam va avtomatik kuzatuv. */
    private fun buildTgCard(): LinearLayout {
        val t = card()
        t.addView(
            cardHeader(
                "✈️", L("Telegram qalqoni", "Щит Telegram", "Telegram shield"),
                L("Akkauntingizni egallab olishdan himoya", "Защита аккаунта от захвата", "Protect your account from takeover"),
                0xFF0EA5E9.toInt()
            )
        )
        tgProgress = tv("", 14f, true)
        tgProgress.layoutParams = lp(8)
        t.addView(tgProgress)
        val steps = listOf(
            Pair("tg_2fa", L("Ikki bosqichli parolni yoqdim (Sozlamalar → Maxfiylik → Ikki bosqichli tasdiqlash). Bu eng kuchli himoya.",
                "Включил(а) двухэтапную проверку (Настройки → Конфиденциальность → Двухэтапная проверка). Это самая сильная защита.",
                "I turned on two-step verification (Settings → Privacy → Two-Step Verification). The strongest protection.")),
            Pair("tg_dev", L("Qurilmalarni tekshirdim va begona seanslarni tugatdim (Sozlamalar → Qurilmalar).",
                "Проверил(а) устройства и завершил(а) чужие сеансы (Настройки → Устройства).",
                "I checked devices and ended unknown sessions (Settings → Devices).")),
            Pair("tg_code", L("Kirish kodini hech kimga aytmayman, hatto «Telegram xodimi»ga ham.",
                "Я никому не называю код входа, даже «сотруднику Telegram».",
                "I never tell a login code to anyone, not even \"Telegram staff\"."))
        )
        for (st in steps) {
            val cb = android.widget.CheckBox(this)
            cb.text = st.second
            cb.textSize = 13f
            cb.setTextColor(pal.ink)
            cb.isChecked = prefs.getBoolean(st.first, false)
            cb.setOnCheckedChangeListener { _, on ->
                prefs.edit().putBoolean(st.first, on).apply()
                updateTgProgress()
                refreshHero()
            }
            t.addView(cb)
        }
        t.addView(button(L("Telegramni ochish", "Открыть Telegram", "Open Telegram"), 0xFF0EA5E9.toInt()) { openTelegram() })
        t.addView(
            tv(
                L(
                    "Avtomatik kuzatuv: «Yangi kirish» va kirish kodi xabarlari kelsa, ilova darhol ogohlantiradi (Xabar qalqoni yoqilgan bo'lsa).",
                    "Автоматический контроль: при сообщении «Новый вход» или коде входа приложение сразу предупредит (если включён щит сообщений).",
                    "Automatic watch: when a \"New login\" or login-code message arrives, the app warns you at once (with the message shield on)."
                ),
                11f, false, pal.sub
            ).apply { layoutParams = lp(10) }
        )
        tgTrusted = tv("", 12f, true)
        tgTrusted.layoutParams = lp(10)
        t.addView(tgTrusted)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = lp(6)
        }
        row.addView(smallBtn(L("Ishonchli odamni tanlash", "Выбрать доверенное лицо", "Choose trusted person")) {
            startActivityForResult(
                Intent(Intent.ACTION_PICK, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI), 61
            )
        })
        row.addView(smallBtn(L("O'chirish", "Убрать", "Remove")) {
            TgShield.setTrusted(this, "", "")
            refreshTgTrusted()
        })
        t.addView(row)
        t.addView(
            tv(
                L("Yangi kirish aniqlansa, bildirishnomadagi tugma orqali shu odamga ogohlantirish SMS'ini bir tegib yuborasiz.",
                    "При обнаружении входа вы одним касанием отправите этому человеку SMS-предупреждение из уведомления.",
                    "If a new login is detected, one tap on the notification button sends this person a warning SMS."),
                11f, false, pal.sub
            ).apply { layoutParams = lp(6) }
        )
        updateTgProgress()
        refreshTgTrusted()
        fold(t, true)
        return t
    }

    private fun trendRow(title: String, body: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = lp(10)
        addView(tv(title, 14f, true))
        addView(tv(body, 12f, false, pal.sub))
    }

    /** O'zbekistonda eng ko'p uchragan firibgarlik usullari (2026) va ulardan himoya. */
    private fun buildTrendsCard(): LinearLayout {
        val t = card()
        t.addView(
            cardHeader(
                "📈", L("2026: eng ko'p uchragan usullar", "2026: самые частые схемы", "2026: the most common schemes"),
                L("O'zbekistonda nimadan ehtiyot bo'lish kerak", "Чего остерегаться в Узбекистане", "What to watch out for in Uzbekistan"),
                0xFFF59E0B.toInt()
            )
        )
        t.addView(
            trendRow(
                L("1. Zararli APK (Telegram'da «to'y taklifnomasi», «sud chaqiruvi», «foto»)", "1. Вредоносный APK (в Telegram: «приглашение на свадьбу», «повестка», «фото»)", "1. Malicious APK (on Telegram: \"wedding invitation\", \"court summons\", \"photo\")"),
                L("Eng keng tarqalgan usul: Markaziy bank ma'lumotiga ko'ra 18 830 holat, zarar 79,3 mlrd so'm. Telegram'dan kelgan .apk faylni hech qachon o'rnatmang. «Ulashish → Qo'riqchi Pro» orqali tekshiring.",
                    "Самая массовая схема: по данным Центробанка 18 830 случаев, ущерб 79,3 млрд сумов. Никогда не устанавливайте .apk из Telegram. Проверьте через «Поделиться → Qo'riqchi Pro».",
                    "The most widespread scheme: 18,830 cases, UZS 79.3bn in losses per the Central Bank. Never install an .apk from Telegram. Check it via Share → Qo'riqchi Pro.")
            )
        )
        t.addView(
            trendRow(
                L("2. «Bank / Markaziy bank / operator / prokuratura» qo'ng'irog'i (78 va soxta raqamlar)", "2. Звонок «из банка / Центробанка / оператора / прокуратуры» (номера 78 и подменные)", "2. A call from a \"bank / central bank / operator / prosecutor\" (78 and spoofed numbers)"),
                L("Shunday qo'ng'iroqlar bo'yicha 611 holat, zarar 27,7 mlrd so'm. Raqam ekranda o'zgartirilishi mumkin: 78 prefiksi ko'rinishi qo'ng'iroq aynan shu operatordan kelganini isbotlamaydi. Qo'ng'iroqni ko'tarishning o'zi pulni yechmaydi, xavf kod, karta ma'lumoti aytilganda yoki ilova o'rnatilganda boshlanadi.",
                    "По таким звонкам 611 случаев, ущерб 27,7 млрд сумов. Номер на экране можно подделать: префикс 78 не доказывает, что звонок идёт от этого оператора. Сам по себе ответ на звонок деньги не списывает, опасность начинается, когда вы называете код, данные карты или ставите приложение.",
                    "611 cases from such calls, UZS 27.7bn in losses. The number on screen can be faked: a 78 prefix does not prove the call came from that operator. Answering alone does not drain money; the danger starts when you give a code or card data or install an app.")
            )
        )
        t.addView(
            trendRow(
                L("3. Telegram akkauntini egallash", "3. Захват аккаунта Telegram", "3. Telegram account takeover"),
                L("2 808 holat, zarar 21,9 mlrd so'm. «Ovoz bering», «bepul Premium», «Salom ona, yangi raqamim» kabi xabarlar orqali kod so'raladi. Ikki bosqichli parolni yoqing, kodni hech kimga bermang.",
                    "2 808 случаев, ущерб 21,9 млрд сумов. Код выманивают сообщениями «проголосуйте», «бесплатный Premium», «привет, мам, у меня новый номер». Включите двухэтапную проверку, никому не называйте код.",
                    "2,808 cases, UZS 21.9bn in losses. Codes are phished with \"vote for me\", \"free Premium\", \"hi mom, new number\" messages. Enable two-step verification and never share a code.")
            )
        )
        t.addView(
            trendRow(
                L("4. «Shartnomani uzaytirish» + soxta Markaziy bank xabari", "4. «Продление договора» + поддельное сообщение Центробанка", "4. \"Contract renewal\" + a fake Central Bank message"),
                L("Avval operator xodimi sifatida shaxsiy ma'lumot so'raladi, keyin Telegram'da rasmiy logotipli soxta Markaziy bank xabari keladi. Markaziy bank jismoniy shaxslarga kredit bermaydi.",
                    "Сначала «оператор» выпытывает личные данные, затем в Telegram приходит поддельное сообщение «Центробанка» с логотипом. Центробанк не выдаёт кредиты физлицам.",
                    "First a fake operator collects personal data, then a fake Central Bank message with an official logo arrives on Telegram. The Central Bank does not lend to individuals.")
            )
        )
        t.addView(
            tv(
                L("Manba: O'zbekiston Markaziy banki va IIV ma'lumotlari, 2026.", "Источник: данные Центробанка и МВД Узбекистана, 2026.", "Source: Central Bank and Interior Ministry of Uzbekistan data, 2026."),
                11f, false, pal.sub
            ).apply { layoutParams = lp(8) }
        )
        fold(t)
        return t
    }

    private fun requestCallRole() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                val rm = getSystemService(android.app.role.RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING)) {
                    startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING), 21)
                    return
                }
            } catch (e: Exception) {
                // pastdagi xabar ko'rsatiladi
            }
        }
        toast(L("Bu telefonda to'g'ridan-to'g'ri yoqib bo'lmadi. Quyidagi yo'riqnomadan foydalaning", "Включить напрямую на этом телефоне не удалось. Воспользуйтесь инструкцией ниже", "Couldn't enable it directly on this phone. Use the instructions below"))
    }

    private fun addBlackNumber() {
        val n = callInput.text.toString().trim()
        if (Blocklist.addLocalPhone(this, n)) {
            callInput.setText("")
            baseInfo.text = Blocklist.info(this)
            toast(L("Qora ro'yxatga qo'shildi", "Добавлено в чёрный список", "Added to blacklist"))
        } else {
            toast(L("Raqam noto'g'ri", "Неверный номер", "Invalid number"))
        }
    }

    private fun runPermWatch() {
        toast("Tekshirilmoqda…")
        Thread {
            val res = try {
                PermWatch.check(this)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                pwInfo.text = PermWatch.info(this)
                results.removeAllViews()
                if (res == null) {
                    status.text = "Tekshirib bo'lmadi."
                } else if (res.first) {
                    status.text = "Boshlang'ich holat saqlandi. Bundan keyin yangi ruxsatlar paydo bo'lsa, ogohlantiramiz."
                } else if (res.changes.isEmpty()) {
                    status.text = "O'zgarish topilmadi: ilovalar ruxsatlari avvalgidek."
                } else {
                    status.text = "${res.changes.size} ta ilovada yangi ruxsat topildi:"
                    for (c in res.changes) {
                        results.addView(card().apply {
                            addView(tv("⚠️ ${c.label}", 15f, true))
                            addView(tv("Yangi: " + c.added.joinToString(", "), 13f, true, if (c.critical) pal.bad else pal.warn))
                        })
                    }
                }
                scrollToResults()
            }
        }.start()
    }

    private fun refreshBase() {
        toast("Yangilanmoqda…")
        Thread {
            val msg = Blocklist.refresh(this)
            runOnUiThread {
                baseInfo.text = Blocklist.info(this)
                toast(msg)
            }
        }.start()
    }

    /** Hisobotni egasiga (Telegram yoki boshqa joyga) yuborish uchun matn tayyorlaydi. */
    private fun reportThreat(r: Report) {
        val kind = when {
            r.pkg == "matn" -> "Xabar matni"
            r.sha256 != null -> "APK fayl"
            else -> "Havola"
        }
        val what = when {
            r.pkg == "matn" -> lastText.take(600)
            r.sha256 != null -> "${r.label}\nSHA-256: ${r.sha256}"
            else -> r.label
        }
        val date = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val body = "Qo'riqchi Pro: xavf haqida xabar\nTur: $kind\n$what\nBall: ${r.score}/100\nSana: $date"
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, body)
        }
        startActivity(Intent.createChooser(i, "Kimga yuborish"))
    }

    /** Dalil to'plami: so'nggi hodisalar, shubhali ilovalar va karantin bitta matnli hisobotga yig'iladi. */
    private fun buildEvidence() {
        toast("Hisobot tayyorlanmoqda…")
        Thread {
            val sb = StringBuilder()
            try {
                val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                val ver = try {
                    packageManager.getPackageInfo(packageName, 0).versionName
                } catch (e: Exception) {
                    ""
                }
                sb.append("QO'RIQCHI PRO: DALIL HISOBOTI\n")
                sb.append("Sana: ").append(fmt.format(Date())).append("\n")
                sb.append("Qurilma: ").append(android.os.Build.MANUFACTURER).append(" ")
                    .append(android.os.Build.MODEL).append(", Android ")
                    .append(android.os.Build.VERSION.RELEASE).append("\n")
                sb.append("Ilova versiyasi: ").append(ver).append("\n\n")

                val ev = Store.list(this)
                sb.append("1) SO'NGGI HODISALAR (").append(ev.size).append(")\n")
                if (ev.isEmpty()) sb.append("Hodisa yo'q.\n")
                for (e in ev) {
                    sb.append("- ").append(fmt.format(Date(e.time))).append("  [").append(e.score)
                        .append("/100]  ").append(e.title).append("\n")
                    if (e.detail.isNotBlank()) sb.append("    ").append(e.detail.take(300)).append("\n")
                }

                val q = Quarantine.all(this)
                val apps = try {
                    Origin.list(this)
                } catch (e: Exception) {
                    emptyList()
                }
                val risky = apps.filter { it.kind != 0 || it.pkg in q }
                sb.append("\n2) SHUBHALI VA KARANTINDAGI ILOVALAR (").append(risky.size).append(")\n")
                if (risky.isEmpty()) sb.append("Do'kondan tashqari ilova yo'q.\n")
                for (a in risky.take(60)) {
                    sb.append("- ").append(a.label).append(" (").append(a.pkg).append(")  ")
                        .append(a.via).append(", o'rnatilgan ")
                        .append(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(a.installedAt)))
                    if (a.pkg in q) {
                        val g = Quarantine.grantedRisky(this, a.pkg)
                        sb.append(" [KARANTINDA")
                        if (g.isNotEmpty()) sb.append("; ruxsatlar: ").append(g.joinToString(", "))
                        sb.append("]")
                    }
                    sb.append("\n")
                }

                sb.append("\n3) RUXSAT O'ZGARISHI\n").append(PermWatch.info(this)).append("\n")
                sb.append("\n4) XAVF BAZASI\n").append(Blocklist.info(this)).append("\n")
                sb.append("\nBu hisobot telefondan chiqmagan; uni faqat o'zingiz yuborasiz. ")
                sb.append("Qo'riqchi Pro evristik tekshiruv bo'lib, rasmiy xulosa emas.\n")
            } catch (e: Exception) {
                sb.append("\nHisobotni to'liq yig'ib bo'lmadi.\n")
            }
            runOnUiThread {
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "Qo'riqchi Pro: dalil hisoboti")
                    putExtra(Intent.EXTRA_TEXT, sb.toString())
                }
                startActivity(Intent.createChooser(i, "Hisobotni yuborish"))
            }
        }.start()
    }

    private fun linkReport(u: String): Report {
        val r = LinkCheck.analyze(u)
        val hit = Blocklist.domainHit(this, u) ?: return r
        return r.copy(
            score = maxOf(r.score, 90),
            findings = listOf(Finding(60, "Umumiy xavf bazasida bor: $hit")) + r.findings
        )
    }

    // ---------- Xabar matni ----------

    private fun checkMessage() {
        val t = msgInput.text.toString().trim()
        if (t.isEmpty()) {
            toast("Xabar matnini kiriting")
            return
        }
        results.removeAllViews()
        status.text = ""
        lastText = t
        showReport(ScamText.analyze(t, this, null), false)
        scrollToResults()
    }

    // ---------- Asosiy ekran ----------

    private var panels: List<LinearLayout> = emptyList()
    private var tabBtns: List<LinearLayout> = emptyList()
    private var evWrap: View? = null

    private fun panel(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    /** Kartaning sarlavhadan keyingi qismini yig'iladigan qiladi: sarlavhani bossangiz ochiladi. */
    private fun fold(c: LinearLayout, open: Boolean = false) {
        if (c.childCount < 2) return
        val head = c.getChildAt(0) as? LinearLayout ?: return
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (open) View.VISIBLE else View.GONE
        }
        val kids = ArrayList<View>()
        for (i in 1 until c.childCount) kids.add(c.getChildAt(i))
        for (k in kids) {
            c.removeView(k)
            body.addView(k)
        }
        c.addView(body)
        val arrow = tv(if (open) "▾" else "▸", 18f, true, pal.sub)
        arrow.setPadding(dp(8), 0, 0, 0)
        head.addView(arrow)
        head.isClickable = true
        head.setOnClickListener {
            val show = body.visibility == View.GONE
            body.visibility = if (show) View.VISIBLE else View.GONE
            arrow.text = if (show) "▾" else "▸"
        }
    }

    private val pills = HashMap<TextView, TextView>()

    /** Qalqon qatoridagi rangli «Yoqilgan / O'chiq» belgisini holat matni rangiga qarab yangilaydi. */
    private fun syncPills() {
        for ((st, pill) in pills) {
            val on = st.currentTextColor == pal.good
            pill.text = if (on) L("Yoqilgan", "Включено", "On") else L("O'chiq", "Выключено", "Off")
            pill.background = shape(if (on) pal.good else pal.warn, 8)
        }
    }

    /** Qalqonlar kartasidagi bitta qator: sarlavha, holat, tugma va yig'ib qo'yiladigan batafsil qism. */
    private fun L(uz: String, ru: String, en: String): String =
        when (prefs.getString("lang", "uz")) {
            "ru" -> ru
            "en" -> en
            else -> uz
        }

    private fun shieldRow(parent: LinearLayout, title: String, status: TextView, btn: TextView?, detail: View?) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = shape(pal.bg, 14, pal.line)
            layoutParams = lp(10)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val t = tv(title, 14f, true)
        t.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        top.addView(t)
        val pill = tv("…", 10f, true, Color.WHITE)
        pill.setPadding(dp(8), dp(2), dp(8), dp(2))
        pill.background = shape(pal.sub, 8)
        pills[status] = pill
        top.addView(pill)
        if (detail != null) {
            val more = tv(L("Batafsil", "Подробнее", "Details"), 12f, true, pal.accent)
            more.setPadding(dp(8), dp(4), 0, dp(4))
            more.setOnClickListener {
                detail.visibility = if (detail.visibility == View.GONE) View.VISIBLE else View.GONE
            }
            top.addView(more)
        }
        box.addView(top)
        status.layoutParams = lp(4)
        box.addView(status)
        if (btn != null) box.addView(btn)
        if (detail != null) {
            detail.visibility = View.GONE
            box.addView(detail)
        }
        parent.addView(box)
    }

    private fun selectTab(i: Int, clear: Boolean = true) {
        if (panels.isEmpty()) return
        for ((k, p) in panels.withIndex()) p.visibility = if (k == i) View.VISIBLE else View.GONE
        for ((k, b) in tabBtns.withIndex()) {
            val on = k == i
            val ic = b.getChildAt(0) as TextView
            val lb = b.getChildAt(1) as TextView
            ic.alpha = if (on) 1f else 0.55f
            ic.animate().scaleX(if (on) 1.15f else 1f).scaleY(if (on) 1.15f else 1f).setDuration(160).start()
            lb.setTextColor(if (on) pal.accent else pal.sub)
            b.background = if (on) shape(mix(pal.card, pal.accent, 0.2f), 20) else null
        }
        evWrap?.visibility = if (i == 0) View.VISIBLE else View.GONE
        if (clear) {
            results.removeAllViews()
            status.text = ""
        }
        scrollRoot?.post { scrollRoot?.scrollTo(0, 0) }
        val p = panels[i]
        for (j in 0 until p.childCount) {
            val v = p.getChildAt(j)
            v.alpha = 0f
            v.translationY = dp(12).toFloat()
            v.animate().alpha(1f).translationY(0f).setStartDelay(j * 30L).setDuration(260).start()
        }
    }

    /** Bitta maydon: havola bo'lsa havola tekshiriladi, aks holda xabar matni. */
    private fun checkSmart() {
        val t = msgInput.text.toString().trim()
        if (t.isEmpty()) {
            toast(L("Havola yoki xabar matnini kiriting", "Введите ссылку или текст сообщения", "Enter a link or message text"))
            return
        }
        val found = urlIn(t)
        results.removeAllViews()
        status.text = ""
        val onlyLink = (found != null && t.length <= found.length + 25) ||
            (found == null && t.length < 25 && !t.contains(' '))
        if (onlyLink) {
            showLink(found ?: t)
        } else {
            lastText = t
            showReport(ScamText.analyze(t, this, null), false)
        }
        scrollToResults()
    }

    private fun buildUi() {
        val root = ScrollView(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isFillViewport = true
            isVerticalScrollBarEnabled = false
        }
        scrollRoot = root
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(26), dp(16), dp(24))
        }
        root.addView(col)

        // Sarlavha
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val logo = TextView(this).apply {
            text = "🛡️"
            textSize = 26f
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(0xFF2563EB.toInt(), 0xFF0891B2.toInt())
            ).apply { cornerRadius = dp(18).toFloat() }
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
        }
        val titles = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = dp(14) }
            addView(tv("Qo'riqchi Pro", 25f, true))
            addView(tv(L("Firibgarlikdan himoya", "Защита от мошенников", "Protection against scams"), 13f, false, pal.sub))
        }
        headPill = tv("", 11f, true, Color.WHITE)
        headPill.setPadding(dp(10), dp(5), dp(10), dp(5))
        head.addView(logo)
        head.addView(titles)
        head.addView(headPill)
        col.addView(head)

        val p0 = panel()
        val p1 = panel()
        val p2 = panel()
        val p3 = panel()
        panels = listOf(p0, p1, p2, p3)
        for (p in panels) col.addView(p)

        // =================== 1-bo'lim: HIMOYA ===================
        heroBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        p0.addView(heroBox)
        p0.addView(
            button(
                L("🆘 Hozir menga qo'ng'iroq qilishyapti", "🆘 Мне сейчас звонят мошенники", "🆘 Someone is calling me right now"),
                0xFFDC2626.toInt()
            ) { showSos() }.apply { layoutParams = lp(12) }
        )
        summaryBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        p0.addView(summaryBox)
        homeBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        p0.addView(homeBox)

        // Fon himoyasi
        guardCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            layoutParams = lp(18)
        }
        val grow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val gtext = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        }
        guardTitle = tv(L("Real vaqt himoyasi", "Защита в реальном времени", "Real-time protection"), 17f, true, Color.WHITE)
        guardSub = tv("", 13f, false, 0xFFE2E8F0.toInt())
        gtext.addView(guardTitle)
        gtext.addView(guardSub)
        guardSwitch = Switch(this)
        guardSwitch.setOnCheckedChangeListener { _, on ->
            if (!updating) setGuard(on)
        }
        grow.addView(gtext)
        grow.addView(guardSwitch)
        guardCard.addView(grow)
        permBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        guardCard.addView(permBox)
        p0.addView(guardCard)

        // Noma'lum manbalardan APK o'rnatishni yopish
        val unk = card()
        unk.addView(
            cardHeader(
                "🚫", L("APK o'rnatishni yopish", "Закрыть установку APK", "Block APK installs"),
                L("Telegram va brauzer orqali kelgan zararli APK o'rnatilmasligi uchun «Noma'lum manbalar» ruxsatini o'chiring. Eng ishonchli chora.",
                    "Отключите разрешение «Неизвестные источники», чтобы вредоносный APK из Telegram и браузера не устанавливался. Самая надёжная мера.",
                    "Turn off «Install unknown apps» so a malicious APK from Telegram or a browser can't be installed. The most reliable measure."),
                0xFFDC2626.toInt()
            )
        )
        unkBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        unk.addView(unkBox)
        p0.addView(unk)

        // Qalqonlar: xabar, qo'ng'iroq, tarmoq (bitta kartada)
        val shields = card()
        shields.addView(cardHeader("🛡️", L("Xabar qalqoni", "Щит сообщений", "Message shield"), L("Telegram, SMS va boshqa xabarlardagi firibgar havola, bot va fayllarni real vaqtda aniqlaydi.", "Находит мошеннические ссылки, ботов и файлы в Telegram, SMS и других сообщениях в реальном времени.", "Detects scam links, bots and files in Telegram, SMS and other messages in real time."), 0xFF16A34A.toInt()))

        shieldStatus = tv("", 13f, true)
        shieldBtn = button(L("Ruxsat berish", "Дать разрешение", "Grant access"), 0xFF16A34A.toInt()) {
            openSettings("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
        }
        val msgDetail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        msgDetail.addView(
            tv(
                L("SMS, Telegram, WhatsApp va boshqa xabarlar firibgarlikka tekshiriladi. Matn telefondan chiqmaydi va saqlanmaydi. Ruxsat tugmasi kulrang bo'lib, bosilmasa: Sozlamalar → Ilovalar → Qo'riqchi Pro → yuqori o'ngdagi ⋮ → «Cheklangan sozlamalarga ruxsat berish». Keyin qaytib, ruxsat bering.", "SMS, Telegram, WhatsApp и другие сообщения проверяются на мошенничество. Текст не покидает телефон и не сохраняется. Если кнопка разрешения серая и не нажимается: Настройки → Приложения → Qo'riqchi Pro → ⋮ вверху справа → «Разрешить ограниченные настройки». Затем вернитесь и дайте разрешение.", "SMS, Telegram, WhatsApp and other messages are checked for scams. The text never leaves your phone and is not stored. If the permission button is greyed out: Settings → Apps → Qo'riqchi Pro → ⋮ at the top right → «Allow restricted settings». Then come back and grant access."),
                11f, false, pal.sub
            ).apply { layoutParams = lp(8) }
        )
        val shRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = lp(8)
        }
        shRow.addView(smallBtn(L("Ilova sozlamalari", "Настройки приложения", "App settings")) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        msgDetail.addView(shRow)
        shieldRow(shields, L("💬 Xabar qalqoni", "💬 Щит сообщений", "💬 Message shield"), shieldStatus, shieldBtn, msgDetail)

        callStatus = tv("", 13f, true)
        callBtn = button(L("Qalqonni yoqish", "Включить щит", "Enable shield"), 0xFFF43F5E.toInt()) { requestCallRole() }
        val callDetail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        callDetail.addView(
            tv(
                L(
                    "Kontaktlaringizda yo'q 78 raqamlaridan va chet el raqamlaridan qo'ng'iroq kelsa, darhol ogohlantiradi. Shundan keyin 30 daqiqa ichida kod kelsa yoki ilova/APK o'rnatilsa, xavf signali kuchayadi. Raqam telefondan tashqariga chiqmaydi.",
                    "Предупреждает о звонках с номеров на 78 и иностранных номеров, которых нет в контактах. Если после этого в течение 30 минут придёт код или будет установлено приложение/APK, сигнал опасности усиливается. Номера не покидают телефон.",
                    "Warns about calls from 78 numbers and foreign numbers that are not in your contacts. If a code arrives or an app/APK is installed within 30 minutes after that, the alert escalates. Numbers never leave your phone."
                ),
                11f, false, pal.sub
            ).apply { layoutParams = lp(8) }
        )
        callDetail.addView(
            button(L("Kontaktlarga ruxsat berish", "Дать доступ к контактам", "Allow contacts access"), 0xFF0EA5E9.toInt()) { requestContacts() }
        )
        callModeInfo = tv("", 12f, true)
        callModeInfo.layoutParams = lp(10)
        callDetail.addView(callModeInfo)
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = lp(6)
        }
        modeRow.addView(smallBtn(L("Ogohlantirish", "Предупредить", "Warn")) { setCallMode("warn") })
        modeRow.addView(smallBtn(L("Ovozsiz", "Без звука", "Silence")) { setCallMode("silence") })
        modeRow.addView(smallBtn(L("Rad etish", "Отклонить", "Reject")) { setCallMode("reject") })
        callDetail.addView(modeRow)
        val rej = Switch(this)
        rej.text = L("Bazadagi raqamni avtomatik rad etish", "Автоматически отклонять номера из базы", "Auto-reject numbers from the database")
        rej.setTextColor(pal.ink)
        rej.isChecked = prefs.getBoolean("call_reject", false)
        rej.setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("call_reject", on).apply() }
        rej.layoutParams = lp(10)
        callDetail.addView(rej)
        callDetail.addView(
            tv(
                L(
                    "Yoqilmasa: Sozlamalar → Ilovalar → Standart ilovalar → «Qo'ng'iroqlarni aniqlash va spamdan himoya» ichidan Qo'riqchi Pro ni tanlang.",
                    "Если не включается: Настройки → Приложения → Приложения по умолчанию → «Определитель номера и защита от спама» и выберите Qo'riqchi Pro.",
                    "If it won't enable: Settings → Apps → Default apps → «Caller ID & spam» and choose Qo'riqchi Pro."
                ),
                11f, false, pal.sub
            ).apply { layoutParams = lp(8) }
        )
        shieldRow(shields, L("📞 Qo'ng'iroq qalqoni", "📞 Щит звонков", "📞 Call shield"), callStatus, callBtn, callDetail)
        p0.addView(buildTgCard())
        p0.addView(shields)
        p0.addView(buildTrendsCard())

        // =================== 2-bo'lim: TEKSHIRISH ===================
        p1.addView(
            tileRow(
                tile("📱", L("Ilovalarim", "Мои приложения", "My apps"), L("Hammasini tekshir", "Проверить все", "Scan all"), 0xFF2563EB.toInt()) { scanInstalled() },
                tile("📦", L("APK fayl", "APK-файл", "APK file"), L("O'rnatishdan oldin", "Перед установкой", "Before installing"), 0xFF7C3AED.toInt()) { pickFile() }
            )
        )

        val smart = card()
        msgCard = smart
        smart.addView(cardHeader("🔎", L("Havola yoki xabar tekshiruvi", "Проверка ссылки или сообщения", "Link or message check"), L("Shubhali havola yoki SMS/Telegram xabarini qo'ying. Havola ochilmaydi, matn telefondan chiqmaydi.", "Вставьте подозрительную ссылку или сообщение из SMS/Telegram. Ссылка не открывается, текст не покидает телефон.", "Paste a suspicious link or an SMS/Telegram message. The link is not opened and the text never leaves your phone."), 0xFF0891B2.toInt()))
        msgInput = field(L("Havola yoki xabar matnini shu yerga qo'ying", "Вставьте ссылку или текст сообщения сюда", "Paste the link or message text here"))
        msgInput.setSingleLine(false)
        msgInput.minLines = 3
        msgInput.maxLines = 8
        msgInput.gravity = Gravity.TOP or Gravity.START
        msgInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        linkInput = msgInput
        smart.addView(msgInput)
        smart.addView(button(L("Tekshirish", "Проверить", "Check"), 0xFF0891B2.toInt()) { checkSmart() })
        p1.addView(smart)

        clipBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        p1.addView(clipBox)

        // =================== 3-bo'lim: TELEFON ===================
        p2.addView(
            tileRow(
                tile("🩺", L("Telefon sog'lig'i", "Здоровье телефона", "Phone health"), L("Qulf, yangilanish, xavfli ruxsatlar", "Блокировка, обновления, опасные разрешения", "Lock, updates, risky permissions"), 0xFF16A34A.toInt()) { showHealth() },
                tile("🧭", L("Ilovalar nazorati", "Контроль приложений", "App control"), L("Manba va karantin", "Источник и карантин", "Source & quarantine"), 0xFF0EA5E9.toInt()) { showOrigin() }
            )
        )
        p2.addView(
            tileRow(
                tile("🧾", L("Dalil to'plami", "Сбор доказательств", "Evidence report"), L("Hodisalar hisoboti", "Отчёт о событиях", "Events report"), 0xFF7C3AED.toInt()) { buildEvidence() },
                tile("🤝", L("Ishonchli ilovalar", "Доверенные", "Trusted apps"), L("Ignor ro'yxati", "Список игнора", "Ignore list"), 0xFF16A34A.toInt()) { showIgnored() }
            )
        )
        pwInfo = tv(PermWatch.info(this), 11f, false, pal.sub)
        pwInfo.layoutParams = lp(0)

        // =================== 4-bo'lim: SOZLAMALAR ===================
        // Til tanlash
        val langCard = card()
        langCard.addView(cardHeader("🌐", "Til / Язык / Language", "O'zbekcha · Русский · English", 0xFF0EA5E9.toInt()))
        val langRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = lp(8)
        }
        for ((code, name) in listOf("uz" to "O'zbekcha", "ru" to "Русский", "en" to "English")) {
            langRow.addView(smallBtn(name) {
                prefs.edit().putString("lang", code).apply()
                recreate()
            })
        }
        langCard.addView(langRow)
        fold(langCard)
        p3.addView(langCard)

        // Xavf bazasi va qora ro'yxat
        val base = card()
        base.addView(cardHeader("🌐", L("Xavf bazasi va qora ro'yxat", "База угроз и чёрный список", "Threat database & blacklist"), L("Firibgar raqam, havola va fayllar ro'yxati internetdan yangilanadi. O'zingiz ham raqam qo'shishingiz mumkin.", "Список мошеннических номеров, ссылок и файлов обновляется из интернета. Вы также можете добавлять свои номера.", "The list of scam numbers, links and files updates from the internet. You can add your own numbers too."), 0xFF0891B2.toInt()))
        baseInfo = tv(Blocklist.info(this), 12f, false, pal.sub)
        baseInfo.layoutParams = lp(8)
        base.addView(baseInfo)
        base.addView(button(L("Bazani yangilash", "Обновить базу", "Update database"), 0xFF0891B2.toInt()) { refreshBase() })
        callInput = field(L("Qora ro'yxatga raqam (+998...)", "Номер для чёрного списка (+998...)", "Number to blacklist (+998...)"))
        callInput.inputType = InputType.TYPE_CLASS_PHONE
        base.addView(callInput)
        base.addView(button(L("Qora ro'yxatga qo'shish", "Добавить в чёрный список", "Add to blacklist"), 0xFFF43F5E.toInt()) { addBlackNumber() })
        base.addView(
            tv(L("Firibgar raqam yoki havola topsangiz, hisobotdagi «Xabar berish» tugmasi bilan yuboring. Ro'yxatga qo'shilishini egasi tekshiradi.", "Нашли мошеннический номер или ссылку — отправьте кнопкой «Xabar berish» в отчёте. Добавление в список проверяет владелец.", "If you find a scam number or link, send it with the «Xabar berish» (Report) button in the result. The owner reviews additions to the list."), 11f, false, pal.sub)
        )
        fold(base)
        p3.addView(base)

        // VirusTotal
        val vtCard = card()
        vtCard.addView(
            cardHeader(
                "🔑", L("VirusTotal (ixtiyoriy)", "VirusTotal (по желанию)", "VirusTotal (optional)"),
                L("Kalit kiritilsa, 60+ antivirus bazasi bilan solishtiriladi. Faqat fayl xeshi yuboriladi. Kalitni virustotal.com saytida bepul ro'yxatdan o'tib, profil → API key bo'limidan olasiz.", "Если ввести ключ, файл сверяется с базами 60+ антивирусов. Отправляется только хеш файла. Ключ можно получить бесплатно на virustotal.com: профиль → API key.", "If you enter a key, files are compared against 60+ antivirus databases. Only the file hash is sent. Get a free key at virustotal.com: profile → API key."),
                0xFF4F46E5.toInt()
            )
        )
        keyInput = field(L("API kaliti", "API-ключ", "API key"))
        keyInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        keyInput.setText(prefs.getString("vt", ""))
        vtCard.addView(keyInput)
        vtCard.addView(button(L("Saqlash", "Сохранить", "Save"), 0xFF4F46E5.toInt()) {
            prefs.edit().putString("vt", keyInput.text.toString().trim()).apply()
            toast(L("Saqlandi", "Сохранено", "Saved"))
        })
        fold(vtCard)
        p3.addView(vtCard)

        // =================== Umumiy: natijalar, hodisalar ===================
        status = tv("", 14f, true)
        status.layoutParams = lp(16)
        col.addView(status)
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(results)

        val ev = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        evWrap = ev
        val evHead = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = lp(22)
        }
        val evTitle = tv(L("So'nggi hodisalar", "Последние события", "Recent events"), 17f, true)
        evTitle.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        val clear = tv(L("Tozalash", "Очистить", "Clear"), 13f, true, pal.accent)
        clear.isClickable = true
        clear.setPadding(dp(8), dp(6), dp(8), dp(6))
        clear.setOnClickListener {
            Store.clear(this)
            refreshEvents()
        }
        evHead.addView(evTitle)
        evHead.addView(clear)
        ev.addView(evHead)
        events = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        ev.addView(events)
        col.addView(ev)

        val ver = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: Exception) {
            null
        }
        col.addView(
            tv("Qo'riqchi Pro ${ver ?: ""}  •  evristik tekshiruv, antivirus o'rnini bosmaydi", 11f, false, pal.sub).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(18), 0, 0)
            }
        )

        // Pastki menyu
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = shape(pal.card, 26, pal.line)
            elevation = dp(10).toFloat()
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        val tabs = listOf("🛡️" to L("Himoya", "Защита", "Protection"), "🔎" to L("Tekshirish", "Проверка", "Check"), "📱" to L("Telefon", "Телефон", "Phone"), "⚙️" to L("Sozlamalar", "Настройки", "Settings"))
        val btns = ArrayList<LinearLayout>()
        for ((i, t) in tabs.withIndex()) {
            val b = LinearLayout(this)
            b.orientation = LinearLayout.VERTICAL
            b.gravity = Gravity.CENTER
            b.setPadding(dp(4), dp(6), dp(4), dp(6))
            b.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            b.isClickable = true
            b.setOnClickListener { selectTab(i) }
            pressable(b)
            b.addView(tv(t.first, 20f, false).apply { gravity = Gravity.CENTER })
            b.addView(tv(t.second, 11f, true, pal.sub).apply { gravity = Gravity.CENTER })
            nav.addView(b)
            btns.add(b)
        }
        tabBtns = btns

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(pal.bg, mix(pal.bg, pal.accent, if (pal.dark) 0.07f else 0.04f))
            )
        }
        root.layoutParams = LinearLayout.LayoutParams(MATCH, 0, 1f)
        val navWrap = LinearLayout(this).apply {
            setPadding(dp(14), dp(2), dp(14), dp(10))
        }
        navWrap.addView(nav, LinearLayout.LayoutParams(MATCH, WRAP))
        outer.addView(root)
        outer.addView(navWrap)

        refreshShieldUi()
        refreshCallUi()
        refreshHero()
        refreshUnknown()
        selectTab(0, false)
        mainView = outer
        setContentView(outer)
    }

    // ---------- Real vaqt himoyasi ----------

    private fun notifGranted(): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun startGuard() {
        try {
            startForegroundService(Intent(this, GuardService::class.java))
        } catch (e: Exception) {
            toast("Himoyani yoqib bo'lmadi: ${e.message}")
        }
    }

    private fun setGuard(on: Boolean) {
        prefs.edit().putBoolean("guard", on).apply()
        if (on) {
            if (!notifGranted()) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 21)
            }
            startGuard()
            DailyScanService.schedule(this)
        } else {
            stopService(Intent(this, GuardService::class.java))
            DailyScanService.cancel(this)
        }
        refreshGuardUi()
    }

    private fun refreshGuardUi() {
        val on = prefs.getBoolean("guard", false)
        updating = true
        guardSwitch.isChecked = on
        updating = false
        val colors = if (on) {
            intArrayOf(0xFF059669.toInt(), 0xFF10B981.toInt())
        } else {
            intArrayOf(0xFF475569.toInt(), 0xFF64748B.toInt())
        }
        guardCard.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors)
            .apply { cornerRadius = dp(24).toFloat() }
        guardCard.elevation = dp(4).toFloat()
        if (::headPill.isInitialized) {
            headPill.text = if (on) "●  " + L("Himoya yoqilgan", "Защита включена", "Protection on") else "●  " + L("Himoya o'chiq", "Защита выключена", "Protection off")
            headPill.background = shape(if (on) pal.good else 0xFF64748B.toInt(), 14)
        }
        guardTitle.text = if (on) L("Himoya yoqilgan", "Защита включена", "Protection on") else L("Himoya o'chiq", "Защита выключена", "Protection off")
        guardSub.text = if (on) {
            L("Yangi ilova va yuklangan APK fayllar avtomatik tekshiriladi.", "Новые приложения и загруженные APK проверяются автоматически.", "New apps and downloaded APKs are scanned automatically.")
        } else {
            L("Yoqing: yangi o'rnatilgan ilovalar darrov tekshiriladi.", "Включите: новые приложения будут проверяться сразу.", "Turn on: newly installed apps are scanned right away.")
        }

        permBox.removeAllViews()
        if (on && !notifGranted()) {
            permBox.addView(button(L("🔔  Ogohlantirishlar uchun ruxsat", "🔔  Разрешение для уведомлений", "🔔  Permission for alerts"), Color.WHITE, 0xFF0F172A.toInt()) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 21)
            })
        }
        if (on && !hasFilesAccess(this)) {
            permBox.addView(button(L("📂  Yuklangan APK'larni kuzatish uchun ruxsat", "📂  Разрешение на отслеживание загруженных APK", "📂  Permission to watch downloaded APKs"), Color.WHITE, 0xFF0F172A.toInt()) {
                if (Build.VERSION.SDK_INT >= 30) {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                } else {
                    requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), 22)
                }
            })
        }
        if (on) {
            val hint = tv(
                "Xiaomi/Redmi: Sozlamalar → Ilovalar → Qo'riqchi Pro → Avtoishga tushirish va " +
                    "Batareya: \"Cheklovsiz\" ni yoqing, aks holda tizim himoyani o'chirib qo'yishi mumkin.",
                11f, false, 0xFFE2E8F0.toInt()
            )
            hint.layoutParams = lp(10)
            permBox.addView(hint)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshGuardUi()
        refreshHero()
        refreshCallUi()
    }

    private fun counterTile(num: Int, label: String, color: Int): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(12), dp(6), dp(12))
            background = gradBg(mix(pal.card, color, 0.22f), pal.card, 14, mix(pal.line, color, 0.55f))
            addView(tv("$num", 22f, true, color).apply { gravity = Gravity.CENTER })
            addView(tv(label, 12f, false, pal.sub).apply { gravity = Gravity.CENTER })
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply {
                leftMargin = dp(4)
                rightMargin = dp(4)
            }
        }

    // ---------- Ilovalarni qulflash ----------

    // ---------- Bosh ekran: hisoblagichlar, Wi-Fi, ignor ro'yxati, tanishtiruv ----------

    private class StatRow(val count: TextView, val badge: TextView)

    private fun addStat(parent: LinearLayout, icon: String, title: String, more: String, onMore: () -> Unit): StatRow {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = shape(pal.bg, 14, pal.line)
            layoutParams = lp(10)
            isClickable = true
            setOnClickListener { onMore() }
        }
        row.addView(tv(icon, 24f))
        val mid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply { leftMargin = dp(10) }
        }
        mid.addView(tv(title, 14f, true))
        val badge = tv("…", 11f, true, Color.WHITE)
        badge.setPadding(dp(8), dp(3), dp(8), dp(3))
        badge.background = shape(pal.sub, 8)
        badge.layoutParams = LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(4) }
        mid.addView(badge)
        row.addView(mid)
        val count = tv("", 24f, true)
        count.setPadding(dp(8), 0, dp(8), 0)
        row.addView(count)
        row.addView(tv(more + " ›", 12f, true, pal.accent))
        parent.addView(row)
        return StatRow(count, badge)
    }

    private fun setBadge(h: StatRow, state: Int, text: String) {
        h.badge.text = text
        h.badge.background = shape(stateColor(state), 8)
    }

    private fun setStat(h: StatRow, n: Int) {
        h.count.text = "$n"
        when {
            n == 0 -> setBadge(h, 0, L("Xavfsiz", "Безопасно", "Safe"))
            n < 3 -> setBadge(h, 1, L("Diqqat!", "Внимание!", "Attention!"))
            else -> setBadge(h, 2, L("Xavfli!", "Опасно!", "Dangerous!"))
        }
        h.count.setTextColor(if (n == 0) pal.good else if (n < 3) pal.warn else pal.bad)
    }

    private fun refreshHome() {
        homeBox.removeAllViews()
        val scanned = prefs.getLong("lastScan", 0L) != 0L
        val danger = prefs.getInt("lastDanger", 0)
        val susp = prefs.getInt("lastSusp", 0)
        val details = L("Batafsil", "Подробнее", "Details")

        val c = card()
        c.addView(
            cardHeader(
                "📊", L("Xavf hisoblagichlari", "Счётчики угроз", "Threat counters"),
                L("Telefoningizdagi xavflar toifalar bo'yicha. Qatorni bosing.", "Угрозы на вашем телефоне по категориям. Нажмите на строку.", "Threats on your phone by category. Tap a row."),
                0xFF2563EB.toInt()
            )
        )
        val apps = addStat(c, "🦠", L("Ilovalar xavfi", "Угрозы приложений", "App threats"), L("Tekshirish", "Проверить", "Scan")) { scanInstalled() }
        if (scanned) {
            setStat(apps, danger + susp)
            if (danger > 0) setBadge(apps, 2, L("Xavfli!", "Опасно!", "Dangerous!"))
        } else {
            apps.count.text = "–"
            apps.badge.text = L("Tekshirilmagan", "Не проверено", "Not scanned")
        }
        val vuln = addStat(c, "🩺", L("Telefon zaifliklari", "Уязвимости телефона", "Phone weaknesses"), details) { showHealth() }
        homeBox.addView(c)

        Thread {
            val v = try {
                HomeStats.vulnerabilities(this)
            } catch (e: Exception) {
                -1
            }
            runOnUiThread {
                if (v >= 0) setStat(vuln, v)
            }
        }.start()
    }

    private fun showLink(u: String): View {
        val v = showReport(linkReport(u), false)
        addDomainAge(v, u)
        return v
    }

    /** Hisobotga domen yoshi qatorini qo'shadi (internetdan, orqa oqimda). */
    private fun addDomainAge(v: View, u: String) {
        val host = DomainAge.hostOf(u) ?: return
        val body = ((v as? LinearLayout)?.getChildAt(1) as? LinearLayout) ?: return
        val line = tv(
            L("🕒 Domen yoshi tekshirilmoqda (faqat domen nomi yuboriladi)…", "🕒 Проверяется возраст домена (отправляется только имя домена)…", "🕒 Checking domain age (only the domain name is sent)…"),
            12f, false, pal.sub
        )
        line.layoutParams = lp(6)
        body.addView(line)
        Thread {
            val ms = DomainAge.registered(host)
            runOnUiThread {
                if (ms == null) {
                    line.text = L("🕒 Domen yoshini aniqlab bo'lmadi.", "🕒 Не удалось определить возраст домена.", "🕒 Couldn't determine the domain age.")
                    return@runOnUiThread
                }
                val days = ((System.currentTimeMillis() - ms) / 86400000L).toInt().coerceAtLeast(0)
                when {
                    days < 30 -> {
                        line.text = L(
                            "⚠️ Domen atigi $days kun oldin ochilgan. Firibgar saytlar odatda yangi bo'ladi: ehtiyot bo'ling.",
                            "⚠️ Домен зарегистрирован всего $days дн. назад. Мошеннические сайты обычно новые: будьте осторожны.",
                            "⚠️ The domain was registered only $days days ago. Scam sites are usually new: be careful."
                        )
                        line.setTextColor(pal.bad)
                        line.typeface = Typeface.DEFAULT_BOLD
                    }
                    days < 180 -> {
                        line.text = L("⚠️ Domen $days kun oldin ochilgan (yangi).", "⚠️ Домену $days дн. (новый).", "⚠️ The domain is $days days old (new).")
                        line.setTextColor(pal.warn)
                    }
                    else -> {
                        val y = days / 365
                        line.text = if (y >= 1) {
                            L("✅ Domen $y yildan beri mavjud.", "✅ Домену больше $y лет.", "✅ The domain has existed for $y+ years.")
                        } else {
                            L("✅ Domen $days kundan beri mavjud.", "✅ Домену $days дн.", "✅ The domain is $days days old.")
                        }
                        line.setTextColor(pal.good)
                    }
                }
            }
        }.start()
    }

    // ---------- Noma'lum manbalardan APK o'rnatishni yopish ----------

    private lateinit var unkBox: LinearLayout

    @Suppress("DEPRECATION")
    private fun installAllowed(pkg: String): Boolean = try {
        val uid = packageManager.getApplicationInfo(pkg, 0).uid
        val ops = getSystemService(Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        ops.checkOpNoThrow("android:request_install_packages", uid, pkg) == android.app.AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) {
        false
    }

    private fun refreshUnknown() {
        if (!::unkBox.isInitialized) return
        unkBox.removeAllViews()
        val pm = packageManager
        val known = listOf(
            "org.telegram.messenger", "org.telegram.messenger.web", "org.telegram.plus", "org.thunderdog.challegram",
            "nekox.messenger", "tw.nekomimi.nekogram",
            "com.android.chrome", "org.mozilla.firefox", "com.opera.browser", "com.sec.android.app.sbrowser",
            "com.mi.globalbrowser", "com.android.browser", "com.yandex.browser", "com.microsoft.emmx",
            "com.whatsapp", "com.viber.voip",
            "com.google.android.apps.nbu.files", "com.mi.android.globalFileexplorer", "com.sec.android.app.myfiles",
            "com.android.fileexplorer"
        )
        var shown = 0
        for (pkg in known) {
            val label = try {
                pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
            } catch (e: Exception) {
                continue
            }
            val allowed = installAllowed(pkg)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = shape(pal.bg, 14, if (allowed) pal.bad else pal.line)
                layoutParams = lp(8)
                isClickable = true
                setOnClickListener {
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$pkg")))
                    } catch (e: Exception) {
                        toast(L("Sozlamani ochib bo'lmadi", "Не удалось открыть настройки", "Couldn't open the setting"))
                    }
                }
            }
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
            }
            col.addView(tv(label, 14f, true))
            col.addView(
                if (allowed) {
                    tv(L("⚠️ Hozir ruxsat berilgan: o'chiring", "⚠️ Сейчас разрешено: отключите", "⚠️ Currently allowed: turn it off"), 12f, true, pal.bad)
                } else {
                    tv(L("Sahifada «Ruxsat berish» o'chiq bo'lsin", "На странице «Разрешить» должно быть выключено", "On the page, «Allow» should be off"), 11f, false, pal.sub)
                }
            )
            row.addView(col)
            row.addView(tv(L("Ochish", "Открыть", "Open") + " ›", 12f, true, pal.accent))
            unkBox.addView(row)
            shown++
        }
        if (shown == 0) {
            unkBox.addView(tv(L("Telegram yoki brauzer topilmadi.", "Telegram или браузер не найдены.", "No Telegram or browser found."), 12f, false, pal.sub))
        }
    }

    private fun showIgnored() {
        results.removeAllViews()
        status.text = ""
        val list = Trust.all(this).toList().sorted()
        val head = card(0)
        head.addView(
            cardHeader(
                "🤝", L("Ishonchli ilovalar", "Доверенные приложения", "Trusted apps"),
                L("«Ishonaman» deb belgilangan ilovalar tekshiruv natijasida ko'rsatilmaydi. Xohlasangiz, qaytarishingiz mumkin.",
                    "Приложения, отмеченные как доверенные, не показываются в результатах проверки. Их можно вернуть.",
                    "Apps marked as trusted are hidden from scan results. You can restore them."),
                0xFF16A34A.toInt()
            )
        )
        results.addView(head)
        if (list.isEmpty()) {
            results.addView(card().apply {
                addView(tv(L("Ro'yxat bo'sh.", "Список пуст.", "The list is empty."), 14f, true))
            })
        }
        val pm = packageManager
        for (pkg in list) {
            val label = try {
                pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
            } catch (e: Exception) {
                pkg
            }
            val box = card(8)
            box.addView(tv(label, 15f, true))
            box.addView(tv(pkg, 11f, false, pal.sub))
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = lp(6)
            }
            r.addView(smallBtn(L("Qaytarish", "Вернуть", "Restore")) {
                IgnoreList.remove(this, pkg)
                showIgnored()
            })
            box.addView(r)
            results.addView(box)
        }
        scrollToResults()
    }

    private fun showOnboarding() {
        var page = 0
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(pal.bg)
            setPadding(dp(28), dp(40), dp(28), dp(28))
        }
        fun endOnb() {
            prefs.edit().putBoolean("onb", true).apply()
            mainView?.let { setContentView(it) }
        }
        fun render() {
            box.removeAllViews()
            val skip = tv(L("O'tkazib yuborish", "Пропустить", "Skip"), 13f, true, pal.accent)
            skip.gravity = Gravity.END
            skip.setPadding(dp(8), dp(8), dp(8), dp(8))
            skip.isClickable = true
            skip.setOnClickListener { endOnb() }
            skip.layoutParams = LinearLayout.LayoutParams(MATCH, WRAP)
            if (page < 2) box.addView(skip) else box.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(MATCH, dp(36)) })

            val icon = TextView(this).apply {
                text = listOf("🛡️", "🔔", "✅")[page]
                textSize = 54f
                gravity = Gravity.CENTER
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(0xFF2563EB.toInt(), 0xFF7C3AED.toInt())
                ).apply { cornerRadius = dp(36).toFloat() }
                layoutParams = LinearLayout.LayoutParams(dp(120), dp(120)).apply { topMargin = dp(24) }
            }
            box.addView(icon)
            val title = when (page) {
                0 -> L("Xush kelibsiz!", "Добро пожаловать!", "Welcome!")
                1 -> L("Fon rejimida himoya", "Защита в фоне", "Background protection")
                else -> L("Ruxsatlarni bering", "Выдайте разрешения", "Grant permissions")
            }
            val body = when (page) {
                0 -> L(
                    "Qo'riqchi Pro telefoningizni firibgar ilova, havola, xabar va qo'ng'iroqlardan himoya qiladi. Barcha tekshiruv telefoningizning o'zida bajariladi.",
                    "Qo'riqchi Pro защищает телефон от мошеннических приложений, ссылок, сообщений и звонков. Вся проверка выполняется на самом телефоне.",
                    "Qo'riqchi Pro protects your phone from scam apps, links, messages and calls. All checks run on your phone itself."
                )
                1 -> L(
                    "24/7 himoya ishlashi uchun bir necha ruxsat kerak: bildirishnomalar va fonda ishlash. Har bir ruxsat nima uchun kerakligi ilova ichida yozilgan.",
                    "Для защиты 24/7 нужны несколько разрешений: уведомления и работа в фоне. Зачем нужно каждое, написано в приложении.",
                    "Round-the-clock protection needs a few permissions: notifications and background work. The app explains why each one is needed."
                )
                else -> L(
                    "Hozir ruxsat bering yoki keyinroq «Himoya» bo'limidan yoqing.",
                    "Дайте разрешения сейчас или включите их позже на вкладке «Защита».",
                    "Grant permissions now or enable them later in the Protection tab."
                )
            }
            box.addView(tv(title, 24f, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(24), 0, dp(8))
            })
            box.addView(tv(body, 14f, false, pal.sub).apply { gravity = Gravity.CENTER })
            if (page == 0) {
                val langRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(20) }
                }
                for ((code, name) in listOf("uz" to "O'zbekcha", "ru" to "Русский", "en" to "English")) {
                    langRow.addView(smallBtn(name) {
                        prefs.edit().putString("lang", code).apply()
                        recreate()
                    })
                }
                box.addView(langRow)
            }
            if (page == 2) {
                box.addView(button(L("🔔  Bildirishnomalarga ruxsat", "🔔  Разрешение на уведомления", "🔔  Allow notifications"), pal.accent) {
                    if (Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 5)
                    } else {
                        toast(L("Bu Android versiyasida shart emas", "На этой версии Android не требуется", "Not needed on this Android version"))
                    }
                })
                box.addView(button(L("🔋  Fonda ishlash sozlamalari", "🔋  Настройки работы в фоне", "🔋  Background settings"), 0xFF0EA5E9.toInt()) {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                })
            }
            box.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(MATCH, 0, 1f) })
            val dots = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(12) }
            }
            for (i in 0..2) {
                dots.addView(tv("●", 14f, false, if (i == page) pal.accent else pal.line).apply {
                    setPadding(dp(4), 0, dp(4), 0)
                })
            }
            box.addView(dots)
            box.addView(
                button(if (page < 2) L("Davom etish", "Продолжить", "Continue") else L("Boshlash", "Начать", "Start"), pal.accent) {
                    if (page < 2) {
                        page++
                        render()
                    } else {
                        endOnb()
                    }
                }
            )
        }
        render()
        setContentView(ScrollView(this).apply {
            setBackgroundColor(pal.bg)
            isFillViewport = true
            addView(box)
        })
    }

    private fun refreshSummary() {
        scanRing?.stopSpin()
        scanRing = null
        scanRadar?.stop()
        scanRadar = null
        scanSub = null
        scanBar = null
        summaryBox.removeAllViews()
        val last = prefs.getLong("lastScan", 0L)
        val c = card(18)
        if (last == 0L) {
            c.background = gradBg(mix(pal.card, pal.accent, 0.24f), mix(pal.card, pal.accent2, 0.10f), 28, mix(pal.line, pal.accent, 0.5f))
            val ring = ScoreRing(this, pal.accent, pal.line, pal.ink)
            ring.customLabel = "🛡️"
            ring.layoutParams = LinearLayout.LayoutParams(dp(150), dp(150)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            c.addView(ring)
            c.addView(tv("Telefoningiz hali tekshirilmagan", 20f, true).apply { gravity = Gravity.CENTER })
            c.addView(tv("Bir bosishda barcha o'rnatilgan ilovalarni tekshiring.", 12f, false, pal.sub).apply { gravity = Gravity.CENTER })
            c.addView(button("Hozir tekshirish", pal.accent) { scanInstalled() })
        } else {
            val total = prefs.getInt("lastTotal", 0)
            val risky = prefs.getInt("lastRisky", 0)
            val dangerSaved = prefs.getInt("lastDanger", -1)
            val danger = if (dangerSaved >= 0) dangerSaved else 0
            val susp = if (dangerSaved >= 0) prefs.getInt("lastSusp", 0) else risky
            val safe = (total - danger - susp).coerceAtLeast(0)
            val ratio = if (total > 0) safe.toFloat() / total else 1f
            val tone = when {
                danger > 0 -> pal.bad
                susp > 0 -> pal.warn
                else -> pal.good
            }
            val title = when {
                danger > 0 -> "Xavfli ilovalar topildi"
                susp > 0 -> "Ba'zi ilovalar e'tibor talab qiladi"
                else -> "Xavfli belgilar topilmadi"
            }
            c.background = gradBg(mix(pal.card, tone, 0.30f), pal.card, 28, mix(pal.line, tone, 0.6f))

            val ring = ScoreRing(this, tone, pal.line, pal.ink)
            ring.layoutParams = LinearLayout.LayoutParams(dp(176), dp(176)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
            }
            c.addView(ring)
            ring.fillTo(ratio)
            c.addView(tv(title, 20f, true, tone).apply { gravity = Gravity.CENTER })
            val fmt = SimpleDateFormat("dd.MM  HH:mm", Locale.getDefault())
            c.addView(
                tv("$safe / $total ta ilovada xavf belgisi yo'q  •  ${fmt.format(Date(last))}", 12f, false, pal.sub)
                    .apply { gravity = Gravity.CENTER }
            )

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = lp(14)
            }
            row.addView(counterTile(danger, "Xavfli", pal.bad))
            row.addView(counterTile(susp, "Shubhali", pal.warn))
            row.addView(counterTile(safe, "Toza", pal.good))
            c.addView(row)
            c.addView(button("Qayta tekshirish", tone) { scanInstalled() })
            c.addView(tv("Bu evristik tekshiruv: \"toza\" degani kafolat emas.", 11f, false, pal.sub).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, 0)
            })
        }
        summaryBox.addView(c)
        refreshHome()
    }

    /** Tekshiruv paytida: aylanuvchi halqa, joriy ilova nomi va progress chizig'i. */
    private fun showScanProgress() {
        scanRing?.stopSpin()
        scanRadar?.stop()
        summaryBox.removeAllViews()
        val c = card(14)
        c.background = gradBg(mix(pal.card, pal.accent, 0.3f), pal.card, 22, mix(pal.line, pal.accent, 0.6f))
        val radar = RadarView(this, pal.accent, pal.line)
        radar.layoutParams = LinearLayout.LayoutParams(dp(210), dp(210)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
        radar.start()
        c.addView(radar)
        c.addView(tv("Tekshirilmoqda…", 17f, true, pal.accent).apply { gravity = Gravity.CENTER })
        val sub = tv("Ilovalar ro'yxati o'qilmoqda", 12f, false, pal.sub).apply { gravity = Gravity.CENTER }
        c.addView(sub)
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = ColorStateList.valueOf(pal.accent)
            progressBackgroundTintList = ColorStateList.valueOf(pal.line)
            layoutParams = lp(12)
        }
        c.addView(bar)
        summaryBox.addView(c)
        scanRing = null
        scanRadar = radar
        scanSub = sub
        scanBar = bar
    }

    private fun updateScanProgress(i: Int, n: Int, name: String) {
        val radar = scanRadar ?: return
        radar.addBlip(name)
        scanSub?.text = "$i / $n  •  $name"
        scanBar?.max = n
        scanBar?.progress = i
    }

    private fun refreshEvents() {
        events.removeAllViews()
        val list = Store.list(this)
        if (list.isEmpty()) {
            events.addView(
                tv(
                    "Hozircha hodisa yo'q. Himoyani yoqing: yangi ilova yoki APK paydo bo'lganda shu yerda ko'rinadi.",
                    13f, false, pal.sub
                )
            )
            return
        }
        val fmt = SimpleDateFormat("dd.MM  HH:mm", Locale.getDefault())
        for (e in list) {
            val c = card(8)
            val dot = when {
                e.score >= 50 -> pal.bad
                e.score >= 25 -> pal.warn
                else -> pal.good
            }
            c.addView(tv(e.title, 14f, true, dot))
            if (e.detail.isNotBlank()) c.addView(tv(e.detail, 12f, false, pal.ink))
            c.addView(tv(fmt.format(Date(e.time)), 11f, false, pal.sub))
            events.addView(c)
        }
    }

    // ---------- Hisobot kartochkasi ----------

    private fun smallBtn(label: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(pal.ink)
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(10), dp(6), dp(10))
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(9, 13, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            background = ripple(shape(pal.field, 12, pal.line))
            isClickable = true
            setOnClickListener { onClick() }
            pressable(this)
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f).apply {
                leftMargin = dp(3)
                rightMargin = dp(3)
            }
        }

    private fun shareText(r: Report): String {
        val sb = StringBuilder()
        sb.append("Qo'riqchi Pro hisoboti\n")
        sb.append("Sana: ")
            .append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date()))
            .append('\n')
        sb.append("${r.label} (${r.pkg})\n")
        sb.append("${r.level.title}: ${r.score}/100\n")
        r.source?.let { sb.append("Manba: ").append(it).append('\n') }
        r.findings.forEach { sb.append(if (it.points > 0) "⚠ " else "✔ ").append(it.text).append('\n') }
        r.sha256?.let { sb.append("SHA-256: ").append(it).append('\n') }
        r.vt?.let { sb.append("VirusTotal: ").append(it).append('\n') }
        return sb.toString()
    }

    private fun share(r: Report) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText(r))
        }
        startActivity(Intent.createChooser(i, "Hisobotni ulashish"))
    }

    private fun deepForInstalled(r: Report, wrap: View) {
        val path = r.apkPath
        if (path == null) {
            toast("Ilova fayli topilmadi")
            return
        }
        toast("Chuqur tahlil boshlandi…")
        Thread {
            val deep = try {
                DeepScan.apply(r, path)
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                if (deep == null) {
                    toast("Chuqur tahlil bajarilmadi")
                    return@runOnUiThread
                }
                val idx = results.indexOfChild(wrap)
                if (idx >= 0) {
                    results.removeViewAt(idx)
                    showReport(deep, true, idx)
                }
            }
        }.start()
    }

    /** Oddiy tilda "endi nima qilay?" maslahati. */
    private fun adviceFor(r: Report, installed: Boolean): String {
        val hot = r.level == Level.CRITICAL || r.level == Level.HIGH
        if (r.pkg == "matn") {
            return when {
                hot ->
                    "Nima qilish kerak: xabarga javob bermang va havolani ochmang. SMS-kod, karta raqami va parolni HECH KIMGA aytmang: haqiqiy bank xodimi ham so'ramaydi. Raqamni bloklang."
                r.level == Level.MEDIUM ->
                    "Nima qilish kerak: ehtiyot bo'ling. Xabardagi raqam yoki havoladan foydalanmang, bank yoki idorani rasmiy raqami/ilovasi orqali o'zingiz tekshiring."
                else ->
                    "Aniq firibgarlik belgisi topilmadi. Baribir kod yoki karta ma'lumotini hech kimga bermang."
            }
        }
        val isFile = !installed && r.sha256 != null
        return when {
            isFile && hot ->
                "Nima qilish kerak: bu faylni O'RNATMANG va o'chiring. Yuboruvchiga ishonmang, agar o'rnatgan bo'lsangiz, darhol ilovani o'chiring."
            isFile && r.level == Level.MEDIUM ->
                "Nima qilish kerak: ishonchli manbadan bo'lmasa, o'rnatmang. Yuboruvchidan fayl nima ekanini so'rang."
            isFile ->
                "Aniq xavf belgisi topilmadi. Baribir faqat ishonchli manbadan o'rnating."
            installed && hot ->
                "Nima qilish kerak: ilovani tanimasangiz, darhol o'chiring. Bank va Telegram parollarini boshqa qurilmadan almashtirishni o'ylab ko'ring."
            installed && r.level == Level.MEDIUM ->
                "Nima qilish kerak: ilovani taniysizmi? Tanimasangiz, o'chiring yoki ruxsatlarini cheklang."
            installed ->
                "Hozircha xavfli belgi yo'q. Ilovani yangilab turing."
            hot ->
                "Nima qilish kerak: havolani OCHMANG va hech kimga yubormang. Bank ma'lumotlarini kiritmang."
            r.level == Level.MEDIUM ->
                "Nima qilish kerak: havolani ochishdan oldin manzilini rasmiy sayt bilan solishtiring."
            else ->
                "Aniq xavf belgisi topilmadi, lekin shubhali xabar bo'lsa, ehtiyot bo'ling."
        }
    }

    private fun showReport(r: Report, installed: Boolean, index: Int = -1): View {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = shape(pal.card, 18, pal.line)
            clipToOutline = true
            layoutParams = lp(12)
        }
        val bar = View(this).apply {
            setBackgroundColor(r.level.color)
            layoutParams = LinearLayout.LayoutParams(dp(6), MATCH)
        }
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        }
        wrap.addView(bar)
        wrap.addView(c)

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val name = tv(r.label, 16f, true)
        name.layoutParams = LinearLayout.LayoutParams(0, WRAP, 1f)
        val chip = TextView(this).apply {
            text = "${r.score}"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(4), dp(12), dp(4))
            background = shape(r.level.color, 12)
        }
        top.addView(name)
        top.addView(chip)
        c.addView(top)
        c.addView(tv(r.pkg, 12f, false, pal.sub))
        c.addView(tv("${r.level.title}  •  ${r.score}/100", 14f, true, r.level.color))
        c.addView(tv(adviceFor(r, installed), 13f, false, pal.ink).apply {
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = shape(pal.field, 10, r.level.color)
            layoutParams = lp(6)
        })
        r.findings.forEach {
            c.addView(tv((if (it.points > 0) "⚠  " else "✔  ") + it.text, 13f))
        }
        r.cert?.let { c.addView(tv("Imzo SHA-256: ${it.take(32)}…", 11f, false, pal.sub)) }
        r.sha256?.let { c.addView(tv("Fayl SHA-256: $it", 11f, false, pal.sub)) }

        val vtView = tv(r.vt?.let { "VirusTotal: $it" } ?: "", 13f, true)
        c.addView(vtView)

        if (installed) {
            val row1 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = lp(8)
            }
            row1.addView(smallBtn("Sozlamalar") {
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${r.pkg}"))
                )
            })
            row1.addView(smallBtn("O'chirish") {
                startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${r.pkg}")))
            })
            row1.addView(smallBtn("VirusTotal") { vtForInstalled(r, vtView) })
            c.addView(row1)

            val row2 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = lp(6)
            }
            row2.addView(smallBtn("Chuqur tahlil") { deepForInstalled(r, wrap) })
            row2.addView(smallBtn("Ishonaman") {
                Trust.add(this, r.pkg)
                results.removeView(wrap)
                toast("Ishonchli ro'yxatga qo'shildi")
            })
            row2.addView(smallBtn("Ulashish") { share(r) })
            c.addView(row2)

            val row3 = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = lp(6)
            }
            row3.addView(smallBtn("Karantin") {
                Quarantine.add(this, r.pkg)
                toast("Karantinga qo'shildi")
            })
            c.addView(row3)
        } else {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = lp(8)
            }
            row.addView(smallBtn("Ulashish") { share(r) })
            if (r.score >= 25) row.addView(smallBtn("Xabar berish") { reportThreat(r) })
            c.addView(row)
        }
        wrap.alpha = 0f
        results.addView(wrap, index)
        wrap.animate().alpha(1f).setDuration(250).start()
        return wrap
    }

    // ---------- Amallar ----------

    private fun scanInstalled() {
        results.removeAllViews()
        status.text = ""
        status.setTextColor(pal.ink)
        showScanProgress()
        val t0 = SystemClock.elapsedRealtime()
        Thread {
            val list = try {
                val trust = Trust.all(this)
                Scanner.scanInstalled(this) { i, n, name ->
                    runOnUiThread { updateScanProgress(i, n, name) }
                }.filter { it.pkg !in trust }
            } catch (e: Exception) {
                null
            }
            runOnUiThread {
                // Animatsiya kamida 2,6 soniya ko'rinsin: tekshiruv sezilib tursin
                val wait = (2600L - (SystemClock.elapsedRealtime() - t0)).coerceAtLeast(0L)
                summaryBox.postDelayed({ finishScan(list) }, wait)
            }
        }.start()
    }

    private fun finishScan(list: List<Report>?) {
        if (list == null) {
            refreshSummary()
            status.text = "Ilovalar ro'yxatini olib bo'lmadi."
            return
        }
        val risky = list.filter { it.score >= 25 }
        prefs.edit()
            .putLong("lastScan", System.currentTimeMillis())
            .putInt("lastTotal", list.size)
            .putInt("lastRisky", risky.size)
            .putInt("lastDanger", list.count { it.score >= 50 })
            .putInt("lastSusp", list.count { it.score in 25..49 })
            .apply()
        refreshSummary()
        status.text = "${list.size} ta ilova tekshirildi: ${risky.size} tasi e'tibor talab qiladi."
        val show = if (risky.isEmpty()) list.take(5) else risky.take(40)
        show.forEach { showReport(it, true) }
    }

    private fun pickFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(i, 11)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 21) {
            refreshCallUi()
            return
        }
        if (requestCode == 61) {
            if (resultCode == RESULT_OK) data?.data?.let { readTrusted(it) }
            return
        }
        if (requestCode == 11 && resultCode == RESULT_OK) {
            data?.data?.let { scanUri(it) }
        }
    }

    @Suppress("DEPRECATION")
    private fun streamOf(i: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else i.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri

    private fun urlIn(t: String): String? =
        Regex("(https?://\\S+|www\\.\\S+)", RegexOption.IGNORE_CASE).find(t)?.value

    private fun checkClipboard() {
        try {
            val cm = getSystemService(ClipboardManager::class.java) ?: return
            val clip = cm.primaryClip ?: return
            if (clip.itemCount == 0) return
            val t = clip.getItemAt(0).coerceToText(this)?.toString() ?: return
            val url = urlIn(t) ?: return
            if (url == prefs.getString("lastClip", "")) return
            prefs.edit().putString("lastClip", url).apply()
            val r = linkReport(url)
            clipBox.removeAllViews()
            val c = card()
            c.addView(tv("📋  Nusxalangan havola tekshirildi", 14f, true))
            c.addView(tv(url.take(80), 12f, false, pal.sub))
            c.addView(tv("${r.level.title}  •  ${r.score}/100", 14f, true, r.level.color))
            r.findings.filter { it.points > 0 }.take(3).forEach { c.addView(tv("⚠  " + it.text, 12f)) }
            clipBox.addView(c)
        } catch (e: Exception) {
            // bufer o'qilmasa, e'tibor bermaymiz
        }
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        if (i.action == Intent.ACTION_SEND && i.type?.startsWith("text/") == true) {
            val t = i.getStringExtra(Intent.EXTRA_TEXT)
            if (t != null && t.trim().isNotEmpty()) {
                setIntent(Intent())
                selectTab(1, false)
                val found = urlIn(t)
                results.removeAllViews()
                status.text = ""
                if (found != null && t.trim().length <= found.length + 25) {
                    linkInput.setText(found)
                    showLink(found)
                } else if (found == null && t.trim().length < 25 && !t.contains(' ')) {
                    linkInput.setText(t.trim())
                    showLink(t.trim())
                } else {
                    msgInput.setText(t.trim())
                    lastText = t.trim()
                    showReport(ScamText.analyze(t, this, null), false)
                }
                scrollToResults()
            }
            return
        }
        val uri: Uri? = when (i.action) {
            Intent.ACTION_VIEW -> i.data
            Intent.ACTION_SEND -> streamOf(i)
            else -> null
        }
        if (uri != null) {
            setIntent(Intent())
            scanUri(uri)
        }
    }

    /** Fayl qaysi ilovadan kelganini Uri egasidan (authority) aniqlaydi. Yuboruvchi shaxsni Android bermaydi. */
    private fun sourceOf(uri: Uri): String {
        val a = (uri.authority ?: "").lowercase()
        return when {
            a.contains("telegram") -> "Telegram"
            a.contains("whatsapp") -> "WhatsApp"
            a.contains("chrome") || a.contains("browser") -> "Brauzer"
            a.contains("downloads") -> "Yuklamalar (brauzer yoki boshqa ilovadan yuklangan)"
            a.contains("documentsui") || a.contains("externalstorage") -> "Telefon xotirasidan qo'lda tanlandi"
            a.isEmpty() -> "Noma'lum"
            else -> a
        }
    }

    private fun scanUri(uri: Uri) {
        val src = sourceOf(uri)
        results.removeAllViews()
        status.text = "APK tekshirilmoqda…"
        status.setTextColor(pal.ink)
        Thread {
            val tmp = File(cacheDir, "scan.apk")
            var rep: Report? = null
            var err: String? = null
            try {
                val md = MessageDigest.getInstance("SHA-256")
                var total = 0L
                val ins = contentResolver.openInputStream(uri) ?: throw Exception("fayl ochilmadi")
                ins.use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(65536)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            md.update(buf, 0, n)
                            out.write(buf, 0, n)
                            total += n
                            if (total > 400L * 1024 * 1024) throw Exception("fayl juda katta")
                        }
                    }
                }
                val sha = md.digest().joinToString("") { "%02x".format(it) }
                rep = Scanner.scanArchive(this, tmp, sha)
                val cur = rep
                if (cur == null) {
                    err = "Bu to'g'ri APK emas (XAPK/APKS arxiv yoki buzilgan fayl bo'lishi mumkin)."
                } else {
                    val deep0 = DeepScan.apply(cur, tmp.absolutePath)
                    val senderNote = if (src == "Telegram" || src == "WhatsApp") {
                        listOf(Finding(0, "Yuboruvchi kimligini Android ilovaga bermaydi. Chatni ochib, yuboruvchi profili (nomi, raqami) va xabarni skrinshot qilib saqlang"))
                    } else emptyList()
                    val deep1 = deep0.copy(
                        source = src,
                        findings = listOf(Finding(0, "Fayl manbasi: $src")) + senderNote + deep0.findings
                    )
                    val deep = if (Blocklist.hasHash(this, sha)) {
                        deep1.copy(
                            score = 100,
                            findings = listOf(Finding(80, "Umumiy xavf bazasida bor: bu fayl xavfli deb belgilangan")) + deep1.findings
                        )
                    } else deep1
                    rep = deep
                    val key = prefs.getString("vt", "") ?: ""
                    if (key.isNotBlank()) rep = applyVt(deep, key, sha)
                }
            } catch (e: Exception) {
                err = "Faylni o'qib bo'lmadi: ${e.message}"
            } finally {
                tmp.delete()
            }
            val finalRep = rep
            val finalErr = err
            if (finalRep != null) {
                try {
                    val why = finalRep.findings.filter { it.points > 0 }.maxByOrNull { it.points }?.text
                        ?: "Xavfli belgilar topilmadi"
                    Store.add(this, "Fayl: ${finalRep.level.title}, ${finalRep.label}", why, finalRep.score)
                } catch (e: Exception) {
                    // tarixga yozilmasa ham natija ko'rsatilaveradi
                }
            }
            runOnUiThread {
                if (finalRep == null) {
                    status.text = finalErr ?: "Xatolik"
                } else {
                    status.text = ""
                    showReport(finalRep, false)
                    refreshEvents()
                }
            }
        }.start()
    }

    private fun vtForInstalled(r: Report, view: TextView) {
        val key = prefs.getString("vt", "") ?: ""
        val path = r.apkPath
        if (key.isBlank()) {
            toast("Avval VirusTotal kalitini kiriting")
            return
        }
        if (path == null) {
            toast("Ilova fayli topilmadi")
            return
        }
        view.text = "VirusTotal tekshirmoqda…"
        Thread {
            val msg = try {
                val sha = Scanner.sha256File(File(path))
                VT.lookup(key, sha).first
            } catch (e: Exception) {
                "Xatolik: ${e.message}"
            }
            runOnUiThread { view.text = "VirusTotal: $msg" }
        }.start()
    }

    private fun checkLink() {
        val s = linkInput.text.toString().trim()
        if (s.isEmpty()) {
            toast("Havolani kiriting")
            return
        }
        results.removeAllViews()
        status.text = ""
        showLink(s)
    }
}

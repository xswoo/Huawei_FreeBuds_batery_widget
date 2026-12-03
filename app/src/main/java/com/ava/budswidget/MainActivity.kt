package com.ava.budswidget

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothDeviceFilter
import android.companion.CompanionDeviceManager
import android.content.ComponentName
import android.content.IntentSender
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import java.text.DateFormat
import java.util.Date
import java.util.regex.Pattern

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var logView: TextView
    private lateinit var preview: FrameLayout
    /** App preview only: show the widget as it looks with no earbud connected. */
    private var previewIdle = false
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        runOnUiThread { refreshUi() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dp = resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(20), px(48), px(20), px(20))
            setBackgroundColor(Color.parseColor("#1C141B"))
        }
        root.addView(TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 24f
            setTextColor(Color.WHITE)
        })

        preview = FrameLayout(this).apply {
            // pink "wallpaper" so the widget transparency is visible
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#D78BC9"), Color.parseColor("#9B5A95"), Color.parseColor("#4B2A55")),
            ).apply { cornerRadius = 20 * dp }
        }
        root.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(200)).apply {
            gravity = Gravity.CENTER_HORIZONTAL; topMargin = px(16); bottomMargin = px(16)
        })

        status = TextView(this).apply { setTextColor(Color.parseColor("#E9DDE7")); textSize = 15f }
        root.addView(status)

        fun button(label: String, onClick: () -> Unit) = root.addView(Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = px(8)
        })

        button("1. Дозволи (Bluetooth, сповіщення)") { requestPerms() }
        button("2. Обрати навушники") { pickEarbuds() }
        button("3. Додати віджет на екран") { pinWidget() }
        button("Оновити заряд зараз") { BatteryService.start(this, BatteryService.ACTION_REFRESH) }

        fun header(parent: LinearLayout, title: String) = parent.addView(TextView(this).apply {
            text = title
            setTextColor(Color.parseColor("#E9DDE7"))
            textSize = 16f
            setPadding(0, px(18), 0, px(6))
        })
        fun hint(parent: LinearLayout, t: String) = parent.addView(TextView(this).apply {
            text = t
            setTextColor(Color.parseColor("#9C8E9A"))
            textSize = 12f
        })
        /** A row of buttons, one of them chosen. */
        fun <T> choices(parent: LinearLayout, options: List<Pair<String, T>>, get: () -> T, set: (T) -> Unit) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val buttons = mutableListOf<Pair<Button, T>>()
            fun mark() { val cur = get(); for ((b, v) in buttons) b.alpha = if (v == cur) 1f else 0.5f }
            for ((label, v) in options) {
                val b = Button(this).apply {
                    text = label
                    isAllCaps = false
                    setOnClickListener { set(v); mark(); refreshUi() }
                }
                buttons += b to v
                row.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            mark()
            parent.addView(row)
        }

        // ---- widget shape: each shape has its own tab of settings
        header(root, "Форма віджета")
        val squareBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val roundBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun showShapeTab() {
            val round = Look.round(this)
            squareBox.visibility = if (round) View.GONE else View.VISIBLE
            roundBox.visibility = if (round) View.VISIBLE else View.GONE
        }
        choices(root, listOf("Квадрат" to false, "Круг" to true), { Look.round(this) }) {
            Look.setRound(this, it); showShapeTab()
        }
        root.addView(squareBox)
        root.addView(roundBox)
        showShapeTab()

        // round tab
        header(roundBox, "Навушники")
        choices(roundBox, listOf("Великі" to true, "Маленькі" to false), { Look.roundBig(this) }) { Look.setRoundBig(this, it) }
        header(roundBox, "Відсотки")
        choices(roundBox, listOf("Без цифр" to Look.NUM_NONE, "Під кожним" to Look.NUM_EACH, "Один спільний" to Look.NUM_SINGLE),
            { Look.roundNumbers(this) }) { Look.setRoundNumbers(this, it) }
        hint(roundBox, "Один спільний: показується менший заряд, і лише коли обидва навушники заряджені майже однаково (поріг нижче)")
        header(roundBox, "Колір заряду")
        val colorRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val colorViews = mutableListOf<Pair<TextView, Int>>()
        fun paintColors() {
            val cur = Look.roundColor(this)
            for ((v, c) in colorViews) {
                val fillColor = if (c == Look.SYSTEM_COLOR) getColor(android.R.color.system_accent1_200) else c
                v.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(fillColor)
                    setStroke(px(if (c == cur) 3 else 1), Color.parseColor(if (c == cur) "#FFFFFF" else "#55FFFFFF"))
                }
            }
        }
        for (c in BUD_COLORS) {
            val v = TextView(this).apply {
                gravity = Gravity.CENTER
                textSize = 10f
                setTextColor(Color.parseColor("#3A2A38"))
                if (c == Look.SYSTEM_COLOR) text = "Sys"
                setOnClickListener { Look.setRoundColor(this@MainActivity, c); paintColors(); refreshUi() }
            }
            colorRow.addView(v, LinearLayout.LayoutParams(px(38), px(38)).apply { marginEnd = px(10) })
            colorViews += v to c
        }
        paintColors()
        roundBox.addView(HorizontalScrollView(this).apply { addView(colorRow) })
        hint(roundBox, "Sys — системний колір теми (Material You)")
        roundBox.addView(Switch(this).apply {
            text = "Блискітки на фоні"
            setTextColor(Color.parseColor("#E9DDE7"))
            textSize = 15f
            setPadding(0, px(14), 0, 0)
            isChecked = Look.roundTwinkles(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Look.setRoundTwinkles(this@MainActivity, on); refreshUi() }
        })
        hint(roundBox, "Мерехтіння трохи витрачає батарею; в енергозбереженні його немає")

        // ---- behaviour
        root.addView(TextView(this).apply {
            text = "Поведінка"
            setTextColor(Color.parseColor("#E9DDE7"))
            textSize = 16f
            setPadding(0, px(18), 0, px(6))
        })
        root.addView(Switch(this).apply {
            text = "Енергозбереження"
            setTextColor(Color.parseColor("#E9DDE7"))
            textSize = 15f
            isChecked = Look.powerSave(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Look.setPowerSave(this@MainActivity, on); refreshUi() }
        })
        root.addView(TextView(this).apply {
            text = "Без анімації у віджеті; заряд опитується не частіше ніж раз на 5 хв"
            setTextColor(Color.parseColor("#9C8E9A"))
            textSize = 12f
        })
        val thrLabel = TextView(this).apply {
            setTextColor(Color.parseColor("#E9DDE7"))
            setPadding(0, px(14), 0, 0)
        }
        fun thrText(v: Int) { thrLabel.text = "Показувати як один, якщо різниця заряду ≤ $v%" }
        thrText(Look.sameThreshold(this))
        root.addView(thrLabel)
        root.addView(SeekBar(this).apply {
            max = 20
            progress = Look.sameThreshold(this@MainActivity)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) { thrText(value); Look.setSameThreshold(this@MainActivity, value); refreshUi() }
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        })

        fun slider(title: (Int) -> String, max: Int, value: Int, offset: Int = 0, parent: LinearLayout = root, onChange: (Int) -> Unit) {
            val label = TextView(this).apply {
                setTextColor(Color.parseColor("#E9DDE7"))
                setPadding(0, px(14), 0, 0)
                text = title(value)
            }
            parent.addView(label)
            parent.addView(SeekBar(this).apply {
                this.max = max - offset
                progress = value - offset
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                        if (fromUser) { label.text = title(p + offset); onChange(p + offset); refreshUi() }
                    }
                    override fun onStartTrackingTouch(sb: SeekBar) {}
                    override fun onStopTrackingTouch(sb: SeekBar) {}
                })
            })
        }
        val speedNames = listOf("дуже повільно", "повільніше", "повільніше", "трохи повільніше", "як було",
            "трохи швидше", "швидше", "швидше", "дуже швидко")
        slider({ "Швидкість зірочок: ${speedNames.getOrElse(it) { "$it" }}" }, WidgetSizes.SPEED_MAX, Look.speed(this), parent = squareBox) {
            Look.setSpeed(this, it)
        }

        fun minutes(n: Int) = when (n) { 1 -> "щохвилини"; in 2..4 -> "раз на $n хвилини"; else -> "раз на $n хвилин" }
        slider({ "Оновлення заряду: ${minutes(it)}" }, 10, Look.pollMinutes(this), offset = 1) {
            Look.setPollMinutes(this, it)
        }
        root.addView(TextView(this).apply {
            text = "Навушники й самі повідомляють, коли заряд змінюється, тож рідше опитування майже не впливає на точність"
            setTextColor(Color.parseColor("#9C8E9A"))
            textSize = 12f
        })

        // ---- lone logo (no earbud connected)
        root.addView(TextView(this).apply {
            text = "Логотип, коли навушники не підключені"
            setTextColor(Color.parseColor("#E9DDE7"))
            textSize = 16f
            setPadding(0, px(18), 0, 0)
        })
        slider({ "Розмір: $it" }, WidgetSizes.BIG_LOGO_MAX, Look.bigLogo(this), offset = WidgetSizes.BIG_LOGO_MIN) {
            Look.setBigLogo(this, it)
        }
        val glowNames = listOf("без світіння", "ледь помітне", "звичайне", "сильне", "дуже сильне")
        slider({ "Світіння: ${glowNames.getOrElse(it) { "$it" }}" }, WidgetSizes.GLOW_STEPS - 1, Look.glow(this)) {
            Look.setGlow(this, it)
        }
        root.addView(Button(this).apply {
            text = "Показати, як виглядає без навушників"
            isAllCaps = false
            setOnClickListener { previewIdle = !previewIdle; refreshUi() }
        })

        // ---- earbud style (square)
        squareBox.addView(TextView(this).apply {
            text = "Навушники"
            setTextColor(Color.parseColor("#E9DDE7"))
            textSize = 16f
            setPadding(0, px(18), 0, px(6))
        })
        val styleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val styleButtons = mutableListOf<Pair<Button, Boolean>>()
        fun markStyle() { for ((b, o) in styleButtons) b.alpha = if (o == Look.budOutline(this)) 1f else 0.5f }
        for ((label, o) in listOf("Білі" to false, "Контур" to true)) {
            val b = Button(this).apply {
                text = label
                isAllCaps = false
                setOnClickListener { Look.setBudOutline(this@MainActivity, o); markStyle(); refreshUi() }
            }
            styleButtons += b to o
            styleRow.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        markStyle()
        squareBox.addView(styleRow)

        // ---- number font
        root.addView(TextView(this).apply {
            text = "Шрифт цифр"
            setTextColor(Color.parseColor("#E9DDE7"))
            textSize = 16f
            setPadding(0, px(18), 0, px(6))
        })
        val fontButtons = mutableListOf<Pair<Button, String>>()
        fun markFonts() {
            val cur = Look.font(this)
            for ((b, id) in fontButtons) b.alpha = if (id == cur) 1f else 0.5f
        }
        for (f in WidgetFonts.available) {
            val b = Button(this).apply {
                text = "92%   ${f.label}"
                isAllCaps = false
                textSize = 17f
                WidgetFonts.typeface(f)?.let { typeface = it }
                setOnClickListener { Look.setFont(this@MainActivity, f.id); markFonts(); refreshUi() }
            }
            fontButtons += b to f.id
            root.addView(b)
        }
        markFonts()

        // ---- widget background: colour + opacity
        root.addView(TextView(this).apply {
            text = "Фон віджета"
            setTextColor(Color.parseColor("#E9DDE7"))
            textSize = 16f
            setPadding(0, px(18), 0, px(6))
        })
        val swatches = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val swatchViews = mutableListOf<Pair<View, Int>>()
        fun paintSwatches() {
            val cur = Look.bgColor(this)
            for ((v, c) in swatchViews) {
                v.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    if (c == Look.GRADIENT) {
                        colors = intArrayOf(Color.parseColor("#6A4565"), Color.parseColor("#462E45"))
                    } else setColor(c)
                    setStroke(px(if (c == cur) 3 else 1), Color.parseColor(if (c == cur) "#FFFFFF" else "#55FFFFFF"))
                }
            }
        }
        for (c in BG_COLORS) {
            val v = View(this)
            v.setOnClickListener { Look.setBgColor(this, c); paintSwatches(); refreshUi() }
            swatches.addView(v, LinearLayout.LayoutParams(px(38), px(38)).apply { marginEnd = px(10) })
            swatchViews += v to c
        }
        paintSwatches()
        root.addView(HorizontalScrollView(this).apply { addView(swatches) })

        val alphaBar = SeekBar(this).apply {
            max = 255
            progress = Look.bgAlpha(this@MainActivity)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, value: Int, fromUser: Boolean) {
                    if (fromUser) { Look.setBgAlpha(this@MainActivity, value); refreshUi() }
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
        }
        val opts = listOf("Прозорий" to 0, "Напівпрозорий" to 120, "Як зараз" to 190, "Непрозорий" to 255)
        for (row in opts.chunked(2)) {
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for ((label, a) in row) {
                line.addView(Button(this).apply {
                    text = label
                    isAllCaps = false
                    setOnClickListener { Look.setBgAlpha(this@MainActivity, a); alphaBar.progress = a; refreshUi() }
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            root.addView(line)
        }
        root.addView(TextView(this).apply {
            text = "Непрозорість"
            setTextColor(Color.parseColor("#9C8E9A"))
            setPadding(0, px(8), 0, 0)
        })
        root.addView(alphaBar)

        root.addView(TextView(this).apply {
            text = "Журнал (для налагодження)"
            setTextColor(Color.parseColor("#9C8E9A"))
            setPadding(0, px(16), 0, px(4))
        })
        logView = TextView(this).apply {
            typeface = Typeface.MONOSPACE
            textSize = 10f
            setTextColor(Color.parseColor("#B9ADB7"))
            setTextIsSelectable(true)
        }
        root.addView(logView)

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        for (name in listOf("buds_state", "debug_log", "device")) {
            getSharedPreferences(name, MODE_PRIVATE).registerOnSharedPreferenceChangeListener(prefsListener)
        }
        refreshUi()
    }

    override fun onPause() {
        for (name in listOf("buds_state", "debug_log", "device")) {
            getSharedPreferences(name, MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefsListener)
        }
        super.onPause()
    }

    private fun refreshUi() {
        val s = BudsState.load(this)
        val perm = checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        val addr = DeviceStore.address(this)
        status.text = buildString {
            appendLine("Дозвіл Bluetooth: " + if (perm) "так" else "НІ")
            appendLine("Навушники: " + (addr ?: "не обрано (шукатиму FreeBuds серед спарених)"))
            appendLine("Стан: " + if (s.connected) "підключено" else "не підключено")
            fun f(v: Int) = if (v >= 0) "$v%" else "—"
            appendLine("Лівий ${f(s.left)}   Правий ${f(s.right)}   Кейс ${f(s.case)}")
            if (s.updatedAt > 0) append("Оновлено: " + DateFormat.getTimeInstance().format(Date(s.updatedAt)))
        }
        logView.text = DebugLog.read(this).lines().reversed().joinToString("\n")

        preview.removeAllViews()
        val shown = if (previewIdle) s.copy(connected = false) else s
        preview.addView(BudsWidgetProvider.build(this, shown).apply(this, preview))
    }

    private fun requestPerms() {
        requestPermissions(
            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS), 1
        )
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshUi()
    }

    private fun pickEarbuds() {
        val cdm = getSystemService(CompanionDeviceManager::class.java)
        val filter = BluetoothDeviceFilter.Builder()
            .setNamePattern(Pattern.compile(".*FreeBuds.*", Pattern.CASE_INSENSITIVE))
            .build()
        val request = AssociationRequest.Builder().addDeviceFilter(filter).setSingleDevice(false).build()
        cdm.associate(request, mainExecutor, object : CompanionDeviceManager.Callback() {
            override fun onAssociationPending(intentSender: IntentSender) {
                startIntentSenderForResult(intentSender, 2, null, 0, 0, 0)
            }

            override fun onAssociationCreated(info: AssociationInfo) {
                val mac = info.deviceMacAddress?.toString()?.uppercase()
                if (mac != null) {
                    DeviceStore.setAddress(this@MainActivity, mac)
                    DebugLog.add(this@MainActivity, "Earbuds chosen: $mac")
                    BatteryService.start(this@MainActivity)
                }
            }

            override fun onFailure(error: CharSequence?) {
                DebugLog.add(this@MainActivity, "Pick failed: $error")
            }
        })
    }

    private fun pinWidget() {
        val mgr = AppWidgetManager.getInstance(this)
        if (mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(ComponentName(this, BudsWidgetProvider::class.java), null, null)
        } else {
            DebugLog.add(this, "Launcher can't pin widgets: add it from the widget list")
        }
    }
}

/** Round version: gauge fill colours (white, the logo/star pink, the system accent, a few soft tones). */
private val BUD_COLORS = intArrayOf(
    Color.WHITE, Color.parseColor("#F2A9E8"), Look.SYSTEM_COLOR,
    Color.parseColor("#C9B6F2"), Color.parseColor("#9CCBF2"), Color.parseColor("#A8E6CF"),
    Color.parseColor("#F7D59A"), Color.parseColor("#F7B3A3"),
)

/** Background choices: the original gradient first, then flat colours. */
private val BG_COLORS = intArrayOf(
    Look.GRADIENT,
    Color.parseColor("#000000"), Color.parseColor("#1E1B22"), Color.parseColor("#3B2A3A"),
    Color.parseColor("#6A4565"), Color.parseColor("#B86FA8"), Color.parseColor("#F2A9E8"),
    Color.parseColor("#2A2F4F"), Color.parseColor("#3D5A6C"), Color.parseColor("#2F4A3E"),
    Color.parseColor("#D9CBB8"), Color.parseColor("#FFFFFF"),
)

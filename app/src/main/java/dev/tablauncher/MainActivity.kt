package dev.tablauncher

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.app.NotificationManager
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.Settings
import android.text.Editable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** ფერები (კოდის რედაქტორის პალიტრა) */
object C {
    val BG = Color.parseColor("#0C0E12")
    val FG = Color.parseColor("#D7DAE0")
    val MUTED = Color.parseColor("#7D8590")
    val BLUE = Color.parseColor("#79C0FF")
    val LBLUE = Color.parseColor("#A5D6FF")
    val ORANGE = Color.parseColor("#FFA657")
    val PURPLE = Color.parseColor("#D2A8FF")
    val ACCENT = Color.parseColor(Config.ACCENT)
}

/** ტექსტის ნაწილის გაფერადება */
fun SpannableStringBuilder.c(text: String, color: Int): SpannableStringBuilder {
    val start = length
    append(text)
    setSpan(ForegroundColorSpan(color), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    return this
}

class MainActivity : Activity() {

    data class App(val label: String, val pkg: String, val cls: String)

    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var prefs: SharedPreferences

    private var apps: List<App> = emptyList()
    private var lastWeatherAt = 0L

    private lateinit var top: LinearLayout
    private lateinit var clockCol: LinearLayout
    private lateinit var rightPane: FrameLayout
    private lateinit var grid: LinearLayout
    private lateinit var results: ListView
    private lateinit var search: EditText
    private lateinit var favRow: LinearLayout
    private lateinit var dateText: TextView
    private lateinit var sysInfo: TextView
    private lateinit var weatherText: TextView
    private lateinit var calText: TextView
    private lateinit var musicTitle: TextView
    private lateinit var playBtn: TextView
    private lateinit var batBar: ProgressBar
    private lateinit var batVal: TextView
    private lateinit var stoBar: ProgressBar
    private lateinit var stoVal: TextView
    private lateinit var ramBar: ProgressBar
    private lateinit var ramVal: TextView

    private val adapter = ResultAdapter()

    private val ticker = object : Runnable {
        override fun run() {
            refreshStats()
            ui.postDelayed(this, 30_000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = getSharedPreferences("launcher", Context.MODE_PRIVATE)

        top = findViewById(R.id.top)
        clockCol = findViewById(R.id.clockCol)
        rightPane = findViewById(R.id.rightPane)
        grid = findViewById(R.id.grid)
        results = findViewById(R.id.results)
        search = findViewById(R.id.search)
        favRow = findViewById(R.id.favRow)
        dateText = findViewById(R.id.dateText)
        sysInfo = findViewById(R.id.sysInfo)
        weatherText = findViewById(R.id.weatherText)
        calText = findViewById(R.id.calText)
        musicTitle = findViewById(R.id.musicTitle)
        playBtn = findViewById(R.id.btnPlay)
        batBar = findViewById(R.id.batBar)
        batVal = findViewById(R.id.batVal)
        stoBar = findViewById(R.id.stoBar)
        stoVal = findViewById(R.id.stoVal)
        ramBar = findViewById(R.id.ramBar)
        ramVal = findViewById(R.id.ramVal)

        findViewById<TextView>(R.id.promptLine).text = SpannableStringBuilder()
            .c("${Config.USER}@${Config.HOST}", C.ACCENT)
            .c(" ~ ", C.BLUE)
            .c("$ date", C.MUTED)
        findViewById<TextView>(R.id.promptGlyph).setTextColor(C.ACCENT)
        weatherText.text = SpannableStringBuilder().c("loading...", C.MUTED)

        results.adapter = adapter
        results.setOnItemClickListener { _, _, pos, _ -> launch(adapter.items[pos]) }
        results.setOnItemLongClickListener { _, _, pos, _ ->
            toggleFavorite(adapter.items[pos].pkg)
            true
        }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                filter(s?.toString().orEmpty())
            }
        })
        search.setOnEditorActionListener { _, actionId, event ->
            val enter = event != null && event.keyCode == KeyEvent.KEYCODE_ENTER &&
                event.action == KeyEvent.ACTION_DOWN
            if (actionId == EditorInfo.IME_ACTION_GO || enter) {
                adapter.items.firstOrNull()?.let { launch(it) }
                true
            } else {
                false
            }
        }

        findViewById<View>(R.id.btnPrev).setOnClickListener { media(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        playBtn.setOnClickListener { media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        findViewById<View>(R.id.btnNext).setOnClickListener { media(KeyEvent.KEYCODE_MEDIA_NEXT) }

        findViewById<View>(R.id.cardWeather).setOnClickListener { loadWeather() }
        findViewById<View>(R.id.cardCal).setOnClickListener {
            if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQ_CALENDAR)
            } else {
                openCalendar()
            }
        }
        findViewById<View>(R.id.cardSys).setOnClickListener {
            safeStart(Intent(Settings.ACTION_SETTINGS))
        }

        applyOrientation()

        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED &&
            !prefs.getBoolean("askedCalendar", false)
        ) {
            prefs.edit().putBoolean("askedCalendar", true).apply()
            requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), REQ_CALENDAR)
        }
    }

    override fun onResume() {
        super.onResume()
        clearSearch()
        loadApps()
        ui.removeCallbacks(ticker)
        ui.post(ticker)
        if (System.currentTimeMillis() - lastWeatherAt > 30 * 60 * 1000L) loadWeather()
    }

    override fun onPause() {
        super.onPause()
        ui.removeCallbacks(ticker)
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // launcher-იდან „უკან" გასასვლელი არ არის: მხოლოდ ძებნას ასუფთავებს
        if (search.text.isNotEmpty()) clearSearch()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CALENDAR) refreshCalendar()
    }

    // ---------- განლაგება ----------

    /** ჰორიზონტალურად: საათი მარცხნივ, ბარათები მარჯვნივ. ვერტიკალურად: ერთმანეთის ქვეშ */
    private fun applyOrientation() {
        val land = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val match = LinearLayout.LayoutParams.MATCH_PARENT
        top.orientation = if (land) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        clockCol.layoutParams = if (land) {
            LinearLayout.LayoutParams(0, match, 0.42f)
        } else {
            LinearLayout.LayoutParams(match, 0, 0.34f)
        }
        val rp = if (land) LinearLayout.LayoutParams(0, match, 0.58f) else LinearLayout.LayoutParams(match, 0, 0.66f)
        if (land) rp.marginStart = dp(32) else rp.topMargin = dp(20)
        rightPane.layoutParams = rp
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    // ---------- აპები და ძებნა ----------

    private fun loadApps() {
        io.execute {
            val pm = packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            @Suppress("DEPRECATION")
            val list = pm.queryIntentActivities(intent, 0)
                .filter { it.activityInfo.packageName != packageName }
                .map { App(it.loadLabel(pm).toString(), it.activityInfo.packageName, it.activityInfo.name) }
                .sortedBy { it.label.lowercase(Locale.ROOT) }
            ui.post {
                apps = list
                renderFavorites()
                filter(search.text.toString())
            }
        }
    }

    private fun filter(q: String) {
        val query = q.trim().lowercase(Locale.ROOT)
        if (query.isEmpty()) {
            adapter.update(emptyList())
            results.visibility = View.GONE
            grid.visibility = View.VISIBLE
            return
        }
        adapter.update(apps.filter {
            it.label.lowercase(Locale.ROOT).contains(query) || it.pkg.contains(query)
        })
        grid.visibility = View.GONE
        results.visibility = View.VISIBLE
    }

    private fun clearSearch() {
        if (search.text.isNotEmpty()) search.setText("")
        search.clearFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(search.windowToken, 0)
    }

    private fun launch(app: App) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClassName(app.pkg, app.cls)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        if (!safeStart(intent)) toast("ვერ გაიხსნა: ${app.label}")
    }

    private fun safeStart(intent: Intent): Boolean = try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        false
    }

    // ---------- ქვედა რიგი (დამაგრებული აპები) ----------

    private fun favorites(): MutableList<String> {
        val saved = prefs.getString("favs", null)
        if (saved != null) return saved.split(",").filter { it.isNotBlank() }.toMutableList()
        val installed = apps.map { it.pkg }.toSet()
        return Config.DEFAULT_FAVORITES
            .filter { it in installed }
            .distinctBy { Config.SHORT_NAMES[it] ?: it }
            .take(MAX_FAVS)
            .toMutableList()
    }

    private fun toggleFavorite(pkg: String) {
        val f = favorites()
        when {
            pkg in f -> {
                f.remove(pkg)
                toast("ამოღებულია ქვედა რიგიდან")
            }
            f.size >= MAX_FAVS -> {
                toast("მაქსიმუმ $MAX_FAVS აპი. ჯერ ერთი ამოიღეთ (ხანგრძლივი შეხებით)")
                return
            }
            else -> {
                f.add(pkg)
                toast("დამაგრებულია ქვედა რიგში")
            }
        }
        prefs.edit().putString("favs", f.joinToString(",")).apply()
        renderFavorites()
    }

    private fun renderFavorites() {
        favRow.removeAllViews()
        val byPkg = apps.associateBy { it.pkg }
        favorites().mapNotNull { byPkg[it] }.forEachIndexed { i, app ->
            val tv = TextView(this).apply {
                text = Config.SHORT_NAMES[app.pkg] ?: app.label.lowercase(Locale.ROOT)
                typeface = Typeface.MONOSPACE
                textSize = 14f
                setTextColor(C.FG)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setBackgroundResource(R.drawable.btn_outline)
                setPadding(dp(8), 0, dp(8), 0)
                contentDescription = app.label
                setOnClickListener { launch(app) }
                setOnLongClickListener {
                    toggleFavorite(app.pkg)
                    true
                }
            }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            if (i > 0) lp.marginStart = dp(10)
            favRow.addView(tv, lp)
        }
    }

    // ---------- ბარათები ----------

    private fun refreshStats() {
        val dateLocale = Locale.forLanguageTag(Config.DATE_LOCALE)
        dateText.text = SimpleDateFormat("EEEE, d MMMM", dateLocale).format(Date())

        // ბატარეა
        val b = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val bat = if (level >= 0 && scale > 0) level * 100 / scale else 0
        val status = b?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        setBar(batBar, batVal, bat, C.ACCENT, if (charging) "$bat% chg" else "$bat%")

        // მეხსიერება
        val st = StatFs(Environment.getDataDirectory().path)
        val total = st.totalBytes
        val sto = if (total > 0) ((total - st.availableBytes) * 100 / total).toInt() else 0
        setBar(stoBar, stoVal, sto, C.BLUE, "$sto%")

        // RAM
        val mi = ActivityManager.MemoryInfo()
        (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        val ram = if (mi.totalMem > 0) ((mi.totalMem - mi.availMem) * 100 / mi.totalMem).toInt() else 0
        setBar(ramBar, ramVal, ram, C.PURPLE, "$ram%")

        // uptime და ფოკუსის რეჟიმი
        val mins = SystemClock.elapsedRealtime() / 60_000
        val d = mins / 1440
        val h = (mins % 1440) / 60
        val m = mins % 60
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val focus = nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
        sysInfo.text = SpannableStringBuilder()
            .c("uptime  ", C.PURPLE).c("${d}d ${h}h ${m}m\n", C.MUTED)
            .c("focus   ", C.PURPLE).c(if (focus) "on" else "off", if (focus) C.ACCENT else C.MUTED)

        // მუსიკა
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val playing = am.isMusicActive
        musicTitle.text = if (playing) "მუსიკა უკრავს" else "მუსიკა გაჩერებულია"
        playBtn.text = if (playing) "pause" else "play"

        refreshCalendar()
    }

    private fun setBar(bar: ProgressBar, label: TextView, pct: Int, color: Int, text: String) {
        bar.progress = pct.coerceIn(0, 100)
        bar.progressTintList = ColorStateList.valueOf(color)
        label.text = text
        label.setTextColor(color)
    }

    private fun media(code: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        ui.postDelayed({ refreshStats() }, 500)
    }

    private fun refreshCalendar() {
        if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            calText.text = SpannableStringBuilder()
                .c("permission denied\n", C.ORANGE)
                .c("შეეხეთ, რომ კალენდარზე წვდომა მისცეთ", C.MUTED)
            return
        }
        io.execute {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            val end = start + 24 * 60 * 60 * 1000L
            val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
            ContentUris.appendId(builder, start)
            ContentUris.appendId(builder, end)
            val rows = mutableListOf<Pair<String, String>>()
            try {
                contentResolver.query(
                    builder.build(),
                    arrayOf(
                        CalendarContract.Instances.TITLE,
                        CalendarContract.Instances.BEGIN,
                        CalendarContract.Instances.ALL_DAY,
                    ),
                    null, null,
                    "${CalendarContract.Instances.BEGIN} ASC",
                )?.use { cur ->
                    val fmt = SimpleDateFormat("HH:mm", Locale.ROOT)
                    while (cur.moveToNext() && rows.size < 5) {
                        val title = cur.getString(0) ?: "(უსათაურო)"
                        val time = if (cur.getInt(2) == 1) "all-d" else fmt.format(Date(cur.getLong(1)))
                        rows.add(time to title)
                    }
                }
            } catch (e: Exception) {
                // კალენდარი მიუწვდომელია: ცარიელ სიას ვაჩვენებთ
            }
            ui.post {
                val sb = SpannableStringBuilder()
                if (rows.isEmpty()) sb.c("nothing to commit,\nworking tree clean", C.MUTED)
                rows.forEachIndexed { i, (t, title) ->
                    if (i > 0) sb.append("\n")
                    sb.c(t.padEnd(7), C.ORANGE).c(title, C.FG)
                }
                calText.text = sb
            }
        }
    }

    private fun openCalendar() {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
        if (!safeStart(i)) toast("კალენდრის აპი ვერ მოიძებნა")
    }

    private fun loadWeather() {
        io.execute {
            try {
                val url = URL(
                    "https://api.open-meteo.com/v1/forecast?latitude=${Config.LAT}&longitude=${Config.LON}" +
                        "&current=temperature_2m,weather_code" +
                        "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
                )
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val j = JSONObject(body)
                val cur = j.getJSONObject("current")
                val daily = j.getJSONObject("daily")
                val temp = cur.getDouble("temperature_2m").roundToInt()
                val sky = sky(cur.getInt("weather_code"))
                val lo = daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt()
                val hi = daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt()

                val sb = SpannableStringBuilder()
                    .c("{\n", C.MUTED)
                    .c("  \"city\"", C.BLUE).c(": ", C.FG).c("\"${Config.CITY}\"", C.LBLUE).c(",\n", C.FG)
                    .c("  \"temp\"", C.BLUE).c(": ", C.FG).c("$temp", C.ORANGE).c(",\n", C.FG)
                    .c("  \"sky\"", C.BLUE).c(": ", C.FG).c("\"$sky\"", C.LBLUE).c(",\n", C.FG)
                    .c("  \"range\"", C.BLUE).c(": [", C.FG).c("$lo", C.ORANGE).c(", ", C.FG)
                    .c("$hi", C.ORANGE).c("]\n", C.FG)
                    .c("}", C.MUTED)
                ui.post {
                    weatherText.text = sb
                    lastWeatherAt = System.currentTimeMillis()
                }
            } catch (e: Exception) {
                ui.post {
                    weatherText.text = SpannableStringBuilder()
                        .c("{\n", C.MUTED)
                        .c("  \"error\"", C.BLUE).c(": ", C.FG).c("\"offline\"", C.LBLUE).c("\n", C.FG)
                        .c("}\n", C.MUTED)
                        .c("შეეხეთ განსაახლებლად", C.MUTED)
                }
            }
        }
    }

    private fun sky(code: Int): String = when (code) {
        0 -> "მოწმენდილი"
        1, 2 -> "ნაწილობრივ ღრუბლიანი"
        3 -> "ღრუბლიანი"
        45, 48 -> "ნისლი"
        in 51..57 -> "ჟინჟღილი"
        in 61..67, in 80..82 -> "წვიმა"
        in 71..77, 85, 86 -> "თოვლი"
        in 95..99 -> "ჭექა-ქუხილი"
        else -> "უცნობი"
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    // ---------- ძებნის შედეგები ----------

    inner class ResultAdapter : BaseAdapter() {
        var items: List<App> = emptyList()
            private set

        fun update(list: List<App>) {
            items = list
            notifyDataSetChanged()
        }

        override fun getCount(): Int = items.size
        override fun getItem(position: Int): Any = items[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val tv = (convertView ?: layoutInflater.inflate(R.layout.item_app, parent, false)) as TextView
            val a = items[position]
            tv.text = SpannableStringBuilder()
                .c("> ", C.ACCENT)
                .c(a.label, C.FG)
                .c("   ${a.pkg}", C.MUTED)
            return tv
        }
    }

    companion object {
        private const val REQ_CALENDAR = 1
        private const val MAX_FAVS = 8
    }
}

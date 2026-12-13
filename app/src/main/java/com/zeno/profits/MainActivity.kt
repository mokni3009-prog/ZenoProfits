package com.zeno.profits

import android.app.Activity
import android.content.pm.ActivityInfo
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private lateinit var root: LinearLayout
    private lateinit var statusView: TextView
    private val handler = Handler(Looper.getMainLooper())
    private val poller = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, POLL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        enterImmersive()

        val scroll = ScrollView(this).apply {
            setBackgroundColor(color(R.color.bg))
            isFillViewport = true
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(16)
            setPadding(pad, pad, pad, pad)
        }
        scroll.addView(
            root,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        setContentView(scroll)

        render(loadBundledOrCache(), "قاعد نحدث الأرقام…")
        refresh()
    }

    override fun onResume() {
        super.onResume()
        enterImmersive()
        handler.removeCallbacks(poller)
        handler.postDelayed(poller, POLL_MS)
        refresh()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(poller)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersive()
    }

    private fun enterImmersive() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                )
        }
    }

    private fun refresh() {
        thread {
            try {
                val url = URL(DATA_URL + "?t=" + System.currentTimeMillis())
                val conn = url.openConnection() as HttpURLConnection
                conn.connectTimeout = 15000
                conn.readTimeout = 15000
                conn.setRequestProperty("User-Agent", "ZenoProfits/1.0.0")
                val text = conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
                conn.disconnect()
                val json = JSONObject(text)
                File(filesDir, CACHE_FILE).writeText(text, Charsets.UTF_8)
                runOnUiThread { render(json, null) }
            } catch (e: Exception) {
                runOnUiThread {
                    if (::statusView.isInitialized) {
                        statusView.text = "ما فماش اتصال توة — هاذي آخر أرقام محفوظة"
                    }
                }
            }
        }
    }

    private fun loadBundledOrCache(): JSONObject {
        val cache = File(filesDir, CACHE_FILE)
        if (cache.exists()) {
            try {
                return JSONObject(cache.readText(Charsets.UTF_8))
            } catch (_: Exception) {
            }
        }
        return try {
            JSONObject(assets.open("data.json").bufferedReader(Charsets.UTF_8).readText())
        } catch (_: Exception) {
            JSONObject("""{"updated":"","days":[]}""")
        }
    }

    private data class Day(
        val date: String,
        val decor: Double,
        val recipes: Double,
        val workout: Double,
        val whopSales: Int,
        val whopNet: Double
    ) {
        val monetag: Double get() = decor + recipes + workout
        val total: Double get() = monetag + whopNet
    }

    private fun parseDays(json: JSONObject): List<Day> {
        val days = mutableListOf<Day>()
        val arr = json.optJSONArray("days") ?: return days
        for (i in 0 until arr.length()) {
            val d = arr.optJSONObject(i) ?: continue
            val m = d.optJSONObject("monetag") ?: JSONObject()
            val w = d.optJSONObject("whop") ?: JSONObject()
            days.add(
                Day(
                    date = d.optString("date"),
                    decor = m.optDouble("decor", 0.0),
                    recipes = m.optDouble("recipes", 0.0),
                    workout = m.optDouble("workout", 0.0),
                    whopSales = w.optInt("sales", 0),
                    whopNet = w.optDouble("net", 0.0)
                )
            )
        }
        return days.sortedByDescending { it.date }
    }

    private fun render(json: JSONObject, status: String?) {
        root.removeAllViews()
        val days = parseDays(json)
        val updated = json.optString("updated")

        root.addView(text("أرباح Zeno — Monetag + Whop", 26f, R.color.accent, true, Gravity.CENTER))
        statusView = text(
            status ?: if (updated.isNotBlank()) "آخر تحديث: $updated" else "",
            14f, R.color.muted, false, Gravity.CENTER
        )
        root.addView(statusView)

        val grandMonetag = days.sumOf { it.monetag }
        val grandWhop = days.sumOf { it.whopNet }
        val grandTotal = days.sumOf { it.total }
        val today = days.firstOrNull()
        val currentMonth = today?.date?.take(7) ?: ""
        val monthDays = days.filter { it.date.startsWith(currentMonth) }
        val monthTotal = monthDays.sumOf { it.total }

        val cards = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            weightSum = 4f
        }
        cards.addView(card("المجموع اليومي", money(today?.total ?: 0.0)))
        cards.addView(card("المجموع الشهري", money(monthTotal)))
        cards.addView(card("Monetag الكل", money(grandMonetag)))
        cards.addView(card("Whop الصافي الكل", money(grandWhop)))
        root.addView(cards)
        root.addView(
            text("المجموع العام: ${money(grandTotal)}", 20f, R.color.positive, true, Gravity.CENTER)
                .apply { setPadding(0, dp(8), 0, dp(8)) }
        )

        root.addView(text("المجموع الشهري", 19f, R.color.text, true, Gravity.START))
        root.addView(monthlyTable(days))

        root.addView(
            text("الأرقام اليومية", 19f, R.color.text, true, Gravity.START)
                .apply { setPadding(0, dp(14), 0, dp(4)) }
        )
        root.addView(dailyTable(days))

        root.addView(
            text(
                "الأرقام تتحدث وحدها كل يوم من عند صحبوش. انت تشوف برك كوتش 🙂",
                13f, R.color.muted, false, Gravity.CENTER
            ).apply { setPadding(0, dp(14), 0, 0) }
        )
    }

    private fun monthlyTable(days: List<Day>): View {
        val months = days.groupBy { it.date.take(7) }.toSortedMap(compareByDescending { it })
        val table = table()
        table.addView(
            headerRow(
                listOf("الشهر", "Monetag ديكور", "Monetag وصفات", "Monetag فيتنس",
                    "مجموع Monetag", "مبيعات Whop", "Whop الصافي", "المجموع الشهري")
            )
        )
        if (months.isEmpty()) {
            table.addView(bodyRow(listOf("ما فماش أرقام بعد"), false))
        }
        for ((month, list) in months) {
            table.addView(
                bodyRow(
                    listOf(
                        month,
                        money(list.sumOf { it.decor }),
                        money(list.sumOf { it.recipes }),
                        money(list.sumOf { it.workout }),
                        money(list.sumOf { it.monetag }),
                        list.sumOf { it.whopSales }.toString(),
                        money(list.sumOf { it.whopNet }),
                        money(list.sumOf { it.total })
                    ), true
                )
            )
        }
        return horizontal(table)
    }

    private fun dailyTable(days: List<Day>): View {
        val table = table()
        table.addView(
            headerRow(
                listOf("التاريخ", "Monetag ديكور", "Monetag وصفات", "Monetag فيتنس",
                    "مجموع Monetag", "مبيعات Whop", "Whop الصافي", "المجموع اليومي")
            )
        )
        if (days.isEmpty()) {
            table.addView(bodyRow(listOf("ما فماش أرقام بعد"), false))
        }
        for (d in days) {
            table.addView(
                bodyRow(
                    listOf(
                        d.date, money(d.decor), money(d.recipes), money(d.workout),
                        money(d.monetag), d.whopSales.toString(),
                        money(d.whopNet), money(d.total)
                    ), false
                )
            )
        }
        return horizontal(table)
    }

    private fun table(): TableLayout = TableLayout(this).apply {
        isStretchAllColumns = true
        setBackgroundColor(color(R.color.surface))
    }

    private fun horizontal(view: View): HorizontalScrollView =
        HorizontalScrollView(this).apply {
            isFillViewport = true
            addView(
                view,
                HorizontalFrameLayout.LayoutParams(
                    HorizontalFrameLayout.LayoutParams.MATCH_PARENT,
                    HorizontalFrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

    private fun headerRow(cells: List<String>): TableRow {
        val row = TableRow(this)
        row.setBackgroundColor(color(R.color.header_bg))
        for (c in cells) row.addView(cell(c, R.color.header_text, true))
        return row
    }

    private fun bodyRow(cells: List<String>, bold: Boolean): TableRow {
        val row = TableRow(this)
        for ((index, c) in cells.withIndex()) {
            val isTotal = index == cells.lastIndex && cells.size > 1
            row.addView(cell(c, if (isTotal) R.color.positive else R.color.text, bold || isTotal))
        }
        return row
    }

    private fun cell(value: String, colorRes: Int, bold: Boolean): TextView =
        text(value, 15f, colorRes, bold, Gravity.CENTER).apply {
            val p = dp(8)
            setPadding(p, p, p, p)
            layoutParams = TableRow.LayoutParams(
                TableRow.LayoutParams.WRAP_CONTENT,
                TableRow.LayoutParams.WRAP_CONTENT,
                1f
            )
        }

    private fun card(label: String, value: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(R.color.surface_alt))
            val p = dp(10)
            setPadding(p, p, p, p)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                .apply { setMargins(dp(4), dp(8), dp(4), dp(4)) }
        }
        box.addView(text(label, 13f, R.color.muted, false, Gravity.CENTER))
        box.addView(text(value, 21f, R.color.accent, true, Gravity.CENTER))
        return box
    }

    private fun text(value: String, sizeSp: Float, colorRes: Int, bold: Boolean, gravity: Int): TextView =
        TextView(this).apply {
            text = value
            textSize = sizeSp
            setTextColor(color(colorRes))
            this.gravity = gravity
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun money(v: Double): String = String.format(Locale.US, "$%.2f", v)

    private fun color(res: Int): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) getColor(res)
        else @Suppress("DEPRECATION") resources.getColor(res)

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    companion object {
        private const val DATA_URL =
            "https://raw.githubusercontent.com/mokni3009-prog/ZenoProfits/main/data.json"
        private const val CACHE_FILE = "data-cache.json"
        private const val POLL_MS = 30_000L
    }
}

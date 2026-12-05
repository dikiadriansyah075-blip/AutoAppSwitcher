package com.autoappswitcher

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import com.autoappswitcher.SwitcherState.Status

class MainActivity : Activity() {

    private val S = SwitcherState
    private val apps = mutableListOf<String>()

    private lateinit var tvStatus: TextView
    private lateinit var tvCurrent: TextView
    private lateinit var tvNext: TextView
    private lateinit var tvRound: TextView
    private lateinit var tvCountdown: TextView
    private lateinit var tvCount: TextView
    private lateinit var tvA11y: TextView
    private lateinit var btnA11y: Button
    private lateinit var listBox: LinearLayout
    private lateinit var btnAdd: Button
    private lateinit var etD1: EditText
    private lateinit var etD2: EditText
    private lateinit var etCycles: EditText
    private lateinit var bStart: Button
    private lateinit var bPause: Button
    private lateinit var bResume: Button
    private lateinit var bStop: Button

    private val refresher = Runnable { refresh() }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        apps.addAll(Prefs.apps(this))
        buildUi()
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onStart() { super.onStart(); S.addListener(refresher); refresh() }
    override fun onStop() { S.removeListener(refresher); super.onStop() }
    override fun onResume() { super.onResume(); refresh() }

    // ---------------- UI ----------------
    private fun text(t: String, size: Float = 15f, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size
        if (bold) setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#212121"))
    }

    private fun btn(t: String, click: () -> Unit) = Button(this).apply {
        text = t; setOnClickListener { click() }
    }

    private fun section(root: LinearLayout, title: String) {
        root.addView(text(title, 18f, true).apply { setPadding(0, dp(18), 0, dp(6)) })
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        setContentView(ScrollView(this).apply { addView(root) })

        root.addView(text("Auto App Switcher", 24f, true))

        // Dashboard
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#E3F2FD"))
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        tvStatus = text("", 16f, true)
        tvRound = text("")
        tvCurrent = text("")
        tvNext = text("")
        tvCount = text("")
        tvCountdown = text("--", 44f, true).apply { gravity = Gravity.CENTER }
        listOf(tvStatus, tvRound, tvCountdown, tvCurrent, tvNext, tvCount).forEach { card.addView(it) }
        section(root, "Dashboard")
        root.addView(card)

        tvA11y = text("Izin Accessibility belum aktif. Diperlukan agar aplikasi dapat berpindah antar aplikasi dari background.", 14f)
            .apply { setTextColor(Color.parseColor("#C62828")); setPadding(0, dp(10), 0, 0) }
        btnA11y = btn("Aktifkan Accessibility Service") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        root.addView(tvA11y); root.addView(btnA11y)

        // Kontrol
        section(root, "Kontrol")
        val row = LinearLayout(this)
        bStart = btn("START") { onStart2() }
        bPause = btn("PAUSE") { SwitcherService.send(this, SwitcherService.ACTION_PAUSE) }
        bResume = btn("RESUME") { SwitcherService.send(this, SwitcherService.ACTION_RESUME) }
        bStop = btn("STOP") { SwitcherService.send(this, SwitcherService.ACTION_STOP) }
        listOf(bStart, bPause, bResume, bStop).forEach {
            it.textSize = 12f
            row.addView(it, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        root.addView(row)

        // Pengaturan durasi
        section(root, "Pengaturan Durasi (detik)")
        etD1 = num(Prefs.d1(this)); etD2 = num(Prefs.d2(this)); etCycles = num(Prefs.maxCycles(this))
        root.addView(text("Putaran 1 — durasi per aplikasi")); root.addView(etD1)
        root.addView(text("Putaran 2 — durasi per aplikasi")); root.addView(etD2)
        root.addView(text("Batas siklus (Putaran 1+2 = 1 siklus). 0 = tanpa batas, jalan sampai STOP"))
        root.addView(etCycles)

        // Daftar aplikasi
        section(root, "Aplikasi Pilihan (1–10)")
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listBox)
        btnAdd = btn("+ Tambah Aplikasi") {
            if (apps.size >= 10) toast("Maksimal 10 aplikasi")
            else pickApp(apps.toSet()) { apps.add(it); saveApps(); refresh() }
        }
        root.addView(btnAdd)
    }

    private fun num(v: Int) = EditText(this).apply {
        inputType = InputType.TYPE_CLASS_NUMBER
        setText(v.toString())
    }

    // ---------------- Logika ----------------
    private fun toast(m: String) = Toast.makeText(this, m, Toast.LENGTH_SHORT).show()

    private fun saveApps() = Prefs.saveApps(this, apps)

    private fun label(pkg: String?): String = try {
        if (pkg == null) "-" else packageManager.getApplicationInfo(pkg, 0).loadLabel(packageManager).toString()
    } catch (_: Exception) { pkg ?: "-" }

    private fun a11yEnabled(): Boolean {
        if (AutoSwitchAccessibilityService.instance != null) return true
        val flat = ComponentName(this, AutoSwitchAccessibilityService::class.java).flattenToString()
        val s = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return s.split(":").any { it.equals(flat, true) }
    }

    private fun onStart2() {
        if (apps.isEmpty()) { toast("Pilih minimal 1 aplikasi"); return }
        if (!a11yEnabled()) {
            AlertDialog.Builder(this)
                .setTitle("Izin diperlukan")
                .setMessage("Aktifkan 'Auto App Switcher' di pengaturan Accessibility agar dapat berpindah aplikasi otomatis.")
                .setPositiveButton("Buka Pengaturan") { _, _ ->
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                .setNegativeButton("Batal", null).show()
            return
        }
        val d1 = etD1.text.toString().toIntOrNull()?.coerceAtLeast(1) ?: 15
        val d2 = etD2.text.toString().toIntOrNull()?.coerceAtLeast(1) ?: 10
        val c = etCycles.text.toString().toIntOrNull()?.coerceAtLeast(0) ?: 0
        etD1.setText(d1.toString()); etD2.setText(d2.toString()); etCycles.setText(c.toString())
        Prefs.saveSettings(this, d1, d2, c)
        SwitcherService.send(this, SwitcherService.ACTION_START)
    }

    private fun pickApp(exclude: Set<String>, onPick: (String) -> Unit) {
        val pm = packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val list = pm.queryIntentActivities(q, 0)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName && it.first !in exclude }
            .sortedBy { it.second.lowercase() }
        val adapter = object : ArrayAdapter<Pair<String, String>>(this, android.R.layout.simple_list_item_1, list) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val tv = super.getView(position, convertView, parent) as TextView
                val item = getItem(position)!!
                tv.text = item.second
                val d = try { pm.getApplicationIcon(item.first) } catch (_: Exception) { null }
                d?.setBounds(0, 0, dp(40), dp(40))
                tv.setCompoundDrawables(d, null, null, null)
                tv.compoundDrawablePadding = dp(12)
                return tv
            }
        }
        AlertDialog.Builder(this).setTitle("Pilih aplikasi")
            .setAdapter(adapter) { _, which -> onPick(list[which].first) }
            .setNegativeButton("Batal", null).show()
    }

    private fun refresh() {
        val st = S.status
        val idle = st == Status.IDLE

        tvStatus.text = "Status: " + when {
            st == Status.RUNNING -> "Berjalan otomatis"
            st == Status.PAUSED -> "Dijeda"
            S.finished -> "Selesai (batas siklus tercapai)"
            else -> "Tidak aktif"
        }
        tvCount.text = "Jumlah aplikasi dipilih: ${apps.size}"
        if (idle) {
            tvRound.text = "Putaran: -"
            tvCurrent.text = "Aplikasi aktif: -"
            tvNext.text = "Aplikasi berikutnya: " + (apps.firstOrNull()?.let { label(it) } ?: "-")
            tvCountdown.text = "--"
        } else {
            val total = etCycles.text.toString().toIntOrNull() ?: 0
            tvRound.text = "Putaran: ${S.round}" + (if (total > 0) "  (siklus ${S.cycle}/$total)" else "  (siklus ${S.cycle})")
            tvCurrent.text = "Aplikasi aktif: ${label(S.current)}"
            tvNext.text = "Aplikasi berikutnya: ${label(S.next)} (Putaran ${S.nextRound})"
            tvCountdown.text = "${(S.remainingMs + 999) / 1000} dtk"
        }

        val ok = a11yEnabled()
        tvA11y.visibility = if (ok) View.GONE else View.VISIBLE
        btnA11y.visibility = if (ok) View.GONE else View.VISIBLE

        bStart.isEnabled = idle
        bPause.isEnabled = st == Status.RUNNING
        bResume.isEnabled = st == Status.PAUSED
        bStop.isEnabled = !idle
        etD1.isEnabled = idle; etD2.isEnabled = idle; etCycles.isEnabled = idle
        btnAdd.isEnabled = idle

        // Daftar aplikasi
        listBox.removeAllViews()
        apps.forEachIndexed { i, pkg ->
            val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            val icon = ImageView(this).apply {
                try { setImageDrawable(packageManager.getApplicationIcon(pkg)) } catch (_: Exception) {}
            }
            r.addView(icon, LinearLayout.LayoutParams(dp(36), dp(36)))
            r.addView(text("${i + 1}. ${label(pkg)}").apply { setPadding(dp(8), 0, 0, 0) },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            fun small(t: String, c: () -> Unit) = btn(t, c).apply {
                minWidth = 0; minimumWidth = 0; isEnabled = idle
                setPadding(dp(6), 0, dp(6), 0)
            }.also { r.addView(it, LinearLayout.LayoutParams(dp(44), dp(44))) }
            small("↑") { if (i > 0) { apps.add(i - 1, apps.removeAt(i)); saveApps(); refresh() } }
            small("↓") { if (i < apps.size - 1) { apps.add(i + 1, apps.removeAt(i)); saveApps(); refresh() } }
            small("⇄") { pickApp(apps.toSet()) { apps[i] = it; saveApps(); refresh() } }
            small("✕") { apps.removeAt(i); saveApps(); refresh() }
            listBox.addView(r)
        }
        if (apps.isEmpty()) listBox.addView(text("Belum ada aplikasi dipilih."))
    }
}

package ru.example.taskcloser

import android.app.Activity
import android.app.ActivityManager
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.app.usage.UsageStatsManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

data class AppItem(
    val pkg: String,
    val label: String,
    val icon: Drawable,
    val lastUsed: Long
)

class MainActivity : Activity() {

    private lateinit var list: RecyclerView
    private lateinit var message: TextView
    private lateinit var btnCloseAll: Button
    private lateinit var btnAccess: Button
    private lateinit var adapter: AppAdapter
    private val items = mutableListOf<AppItem>()

    // Когда мы закрыли приложение. Скрываем его, пока им снова не пользовались.
    private val prefs by lazy { getSharedPreferences("closed", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        list = findViewById(R.id.list)
        message = findViewById(R.id.message)
        btnCloseAll = findViewById(R.id.btn_close_all)
        btnAccess = findViewById(R.id.btn_access)

        adapter = AppAdapter(items, ::openApp, ::closeAt)
        list.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        list.adapter = adapter

        btnCloseAll.setOnClickListener { closeAll() }
        btnAccess.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            } catch (e: Exception) {
                Toast.makeText(this, R.string.no_settings, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun homePackages(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return packageManager.queryIntentActivities(home, 0)
            .map { it.activityInfo.packageName }.toSet()
    }

    private fun reload() {
        items.clear()

        if (!hasUsageAccess()) {
            message.setText(R.string.need_access)
            message.visibility = View.VISIBLE
            btnAccess.visibility = View.VISIBLE
            btnCloseAll.visibility = View.GONE
            adapter.notifyDataSetChanged()
            btnAccess.requestFocus()
            return
        }
        btnAccess.visibility = View.GONE

        val pm = packageManager
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val skip = homePackages() + packageName

        val found = usm.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY, now - 24 * 3600_000L, now
        ).orEmpty()
            .filter { it.lastTimeUsed > 0 && it.packageName !in skip }
            .filter { it.lastTimeUsed > prefs.getLong(it.packageName, 0L) }
            .sortedByDescending { it.lastTimeUsed }
            .mapNotNull { s ->
                val launch = pm.getLeanbackLaunchIntentForPackage(s.packageName)
                    ?: pm.getLaunchIntentForPackage(s.packageName)
                if (launch == null) return@mapNotNull null
                try {
                    val info = pm.getApplicationInfo(s.packageName, 0)
                    AppItem(
                        s.packageName,
                        pm.getApplicationLabel(info).toString(),
                        pm.getApplicationIcon(info),
                        s.lastTimeUsed
                    )
                } catch (e: PackageManager.NameNotFoundException) {
                    null
                }
            }
            .take(30)

        items.addAll(found)
        adapter.notifyDataSetChanged()
        updateEmptyState()

        if (items.isNotEmpty()) {
            list.post { list.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
        }
    }

    private fun updateEmptyState() {
        val empty = items.isEmpty()
        message.setText(R.string.empty)
        message.visibility = if (empty) View.VISIBLE else View.GONE
        btnCloseAll.visibility = if (empty) View.GONE else View.VISIBLE
    }

    private fun kill(pkg: String) {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        am.killBackgroundProcesses(pkg)
        prefs.edit().putLong(pkg, System.currentTimeMillis()).apply()
    }

    private fun closeAt(position: Int) {
        if (position !in items.indices) return
        kill(items[position].pkg)
        items.removeAt(position)
        adapter.notifyItemRemoved(position)
        updateEmptyState()

        if (items.isEmpty()) {
            btnCloseAll.visibility = View.GONE
        } else {
            val next = minOf(position, items.size - 1)
            list.post { list.findViewHolderForAdapterPosition(next)?.itemView?.requestFocus() }
        }
    }

    private fun closeAll() {
        val n = items.size
        items.forEach { kill(it.pkg) }
        items.clear()
        adapter.notifyDataSetChanged()
        updateEmptyState()
        Toast.makeText(this, getString(R.string.closed_n, n), Toast.LENGTH_SHORT).show()
    }

    private fun openApp(item: AppItem) {
        val pm = packageManager
        val intent = pm.getLeanbackLaunchIntentForPackage(item.pkg)
            ?: pm.getLaunchIntentForPackage(item.pkg)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // Кнопка меню/красная на пульте: закрыть всё
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_PROG_RED) {
            if (items.isNotEmpty()) closeAll()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

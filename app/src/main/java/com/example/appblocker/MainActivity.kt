package com.example.appblocker

import android.Manifest
import android.app.AppOpsManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.appblocker.data.BlockedAppsRepository
import com.example.appblocker.data.PinManager
import com.example.appblocker.databinding.ActivityMainBinding
import com.example.appblocker.ui.AppItem
import com.example.appblocker.ui.InstalledAppAdapter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var pinManager: PinManager
    private lateinit var repo: BlockedAppsRepository
    private lateinit var adapter: InstalledAppAdapter

    private var allApps: List<AppItem> = emptyList()

    // ── Lifecycle ────────────────────────────────────────────────────────────

    override fun onCreate(savedInstanceState: Bundle?) {
        // installSplashScreen() must be called BEFORE super.onCreate().
        // The androidx-splashscreen library backports the Android 12 splash
        // screen behaviour to API 23+, preventing the jarring white flash
        // that Android 12 forces on apps targeting API 31+.
        installSplashScreen()

        super.onCreate(savedInstanceState)

        pinManager = PinManager(this)

        // First run: redirect to PIN setup
        if (!pinManager.isPinSet) {
            startActivity(Intent(this, SetupActivity::class.java))
            finish()
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        repo = BlockedAppsRepository(this)
        setupRecyclerView()
        setupSearch()
    }

    override fun onResume() {
        super.onResume()
        // Always reload the list so toggle states stay in sync
        loadInstalledApps()
        // Check & request permissions, then start the service.
        // Doing this from onResume (a foreground context) is required on
        // Android 12, which prohibits starting foreground services from
        // background contexts (FGS launch restriction, API 31).
        checkAndRequestPermissions()
    }

    // ── Options menu ─────────────────────────────────────────────────────────

    override fun onCreateOptionsMenu(menu: android.view.Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: android.view.MenuItem): Boolean =
        when (item.itemId) {
            R.id.action_change_pin -> { showChangePinDialog(); true }
            else -> super.onOptionsItemSelected(item)
        }

    // ── Change-PIN dialog ────────────────────────────────────────────────────

    private fun showChangePinDialog() {
        var attempts = 0
        val dialogView = layoutInflater.inflate(R.layout.dialog_pin_input, null)
        val et = dialogView.findViewById<android.widget.EditText>(R.id.et_pin_dialog)

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.change_pin_title)
            .setMessage(R.string.change_pin_enter_current)
            .setView(dialogView)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (pinManager.verifyPin(et.text.toString())) {
                    dialog.dismiss()
                    pinManager.clearPin()
                    startActivity(Intent(this, SetupActivity::class.java))
                } else {
                    attempts++
                    et.error = getString(R.string.wrong_pin_message, attempts)
                }
            }
        }
        dialog.show()
    }

    // ── RecyclerView ─────────────────────────────────────────────────────────

    private fun setupRecyclerView() {
        adapter = InstalledAppAdapter { item, isBlocked ->
            if (isBlocked) repo.blockApp(item.packageName)
            else repo.unblockApp(item.packageName)
        }
        binding.recyclerView.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
        }
    }

    private fun loadInstalledApps() {
        CoroutineScope(Dispatchers.IO).launch {
            val pm = packageManager

            // Query by CATEGORY_LAUNCHER: returns every app with a launcher icon,
            // regardless of FLAG_SYSTEM. Reliable on all Android 12 devices,
            // including those where user apps still carry system flags.
            val launchIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }

            @Suppress("DEPRECATION")
            val resolvedApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    launchIntent,
                    PackageManager.ResolveInfoFlags.of(0L)
                )
            } else {
                pm.queryIntentActivities(launchIntent, 0)
            }

            val apps = resolvedApps
                .map { it.activityInfo.applicationInfo }
                .distinctBy { it.packageName }
                .filter { it.packageName != packageName }
                .map { info ->
                    AppItem(
                        packageName = info.packageName,
                        label       = pm.getApplicationLabel(info).toString(),
                        isBlocked   = repo.isBlocked(info.packageName),
                        appInfo     = info
                    )
                }
                .sortedBy { it.label.lowercase() }

            allApps = apps
            withContext(Dispatchers.Main) {
                filterAndSubmit(binding.etSearch.text?.toString().orEmpty())
            }
        }
    }

    // ── Search ───────────────────────────────────────────────────────────────

    private fun setupSearch() {
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) =
                filterAndSubmit(s?.toString().orEmpty())
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        })
    }

    private fun filterAndSubmit(query: String) {
        val list = if (query.isBlank()) allApps
        else allApps.filter {
            it.label.contains(query, ignoreCase = true) ||
            it.packageName.contains(query, ignoreCase = true)
        }
        adapter.submitList(list)
    }

    // ── Permission handling ───────────────────────────────────────────────────

    /**
     * Checks required special permissions in order.
     * Each missing permission shows a dialog pointing to the correct Settings page.
     * Only after all are granted is the service started.
     *
     * Android 12 notes:
     *  - POST_NOTIFICATIONS does not exist on API 31/32; the runtime request is
     *    skipped via the Build.VERSION_CODES.TIRAMISU (API 33) guard.
     *  - The service is started here (from a visible Activity) to satisfy the
     *    API 31 foreground-service launch restriction.
     */
    private fun checkAndRequestPermissions() {
        when {
            !hasUsageStatsPermission() -> showUsageStatsRationale()
            !hasOverlayPermission()    -> showOverlayRationale()
            needsNotificationPermission() ->
                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    RC_NOTIFICATIONS
                )
            else -> startBlockerService()
        }
    }

    private fun hasUsageStatsPermission(): Boolean {
        val ops = getSystemService(APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),
            packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun hasOverlayPermission(): Boolean = Settings.canDrawOverlays(this)

    /** POST_NOTIFICATIONS runtime request only needed on API 33+. */
    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PERMISSION_GRANTED

    private fun showUsageStatsRationale() {
        AlertDialog.Builder(this)
            .setTitle(R.string.permission_usage_stats_title)
            .setMessage(R.string.permission_usage_stats_message)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                Toast.makeText(this, R.string.permission_required_toast, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showOverlayRationale() {
        AlertDialog.Builder(this)
            .setTitle(R.string.permission_overlay_title)
            .setMessage(R.string.permission_overlay_message)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                Toast.makeText(this, R.string.permission_required_toast, Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun startBlockerService() {
        ContextCompat.startForegroundService(
            this,
            Intent(this, AppBlockerService::class.java)
        )
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == RC_NOTIFICATIONS) startBlockerService()
    }

    companion object {
        private const val RC_NOTIFICATIONS = 100
    }
}

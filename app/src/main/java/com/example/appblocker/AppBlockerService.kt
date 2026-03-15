package com.example.appblocker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.example.appblocker.data.BlockedAppsRepository

/**
 * Foreground service that polls [UsageStatsManager] every second to detect
 * when a blocked app moves to the foreground.
 *
 * Re-block logic (session-based)
 * ─────────────────────────────────────────────────────────────────────────────
 * The old timer-based grace period (5 s) caused repeated PIN prompts because
 * once the timer expired the service saw the blocked app still in the
 * foreground and re-fired the block screen — over and over.
 *
 * The correct model is session-based:
 *
 *   1. Blocked app comes to foreground → show block screen (new session).
 *   2. User enters correct PIN          → mark package as "unlocked this session".
 *   3. Blocked app stays in foreground  → do NOT re-block (same session).
 *   4. User leaves the blocked app      → session ends, remove from unlocked set.
 *   5. User re-opens the blocked app    → new session → show block screen again.
 *
 * State is tracked in two sets:
 *   [activelyBlocking] — package currently showing a block screen (prevents
 *                        duplicate launches while screen is visible).
 *   [unlockedPackages] — packages whose current foreground session was already
 *                        unlocked by PIN; cleared when that package leaves the
 *                        foreground.
 *
 * The previous foreground package is stored in [lastForegroundPackage] so we
 * can detect the "left foreground" transition.
 */
class AppBlockerService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var usageStats: UsageStatsManager
    private lateinit var repo: BlockedAppsRepository

    /** Package currently showing a block screen. Empty = none. */
    private var activelyBlocking = ""

    /**
     * Set of packages whose current foreground session has already been
     * unlocked via PIN.  Entries are removed as soon as that package is no
     * longer the foreground app (user navigated away).
     */
    private val unlockedPackages = mutableSetOf<String>()

    /** Foreground package observed on the previous poll tick. */
    private var lastForegroundPackage = ""

    // ── Polling runnable ─────────────────────────────────────────────────────

    private val pollRunnable = object : Runnable {
        override fun run() {
            checkForegroundApp()
            handler.postDelayed(this, POLL_INTERVAL_MS)
        }
    }

    // ── Lifecycle ────────────────────────────────────────────────────────────

    override fun onCreate() {
        super.onCreate()
        usageStats = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        repo = BlockedAppsRepository(this)
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        handler.post(pollRunnable)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_APP_UNBLOCKED) {
            val pkg = intent.getStringExtra(EXTRA_UNLOCKED_PACKAGE).orEmpty()
            // Mark this package as unlocked for its current foreground session.
            // It stays in [unlockedPackages] until it leaves the foreground.
            if (pkg.isNotEmpty()) unlockedPackages.add(pkg)
            activelyBlocking = ""
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(pollRunnable)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ── Core logic ───────────────────────────────────────────────────────────

    private fun checkForegroundApp() {
        val foreground = getForegroundPackage() ?: return
        if (foreground == packageName) return   // never block our own UI

        // ── Transition: a different app came to the foreground ────────────────
        if (foreground != lastForegroundPackage) {
            // The previous foreground app has gone to the background.
            // Its unlock is only valid for that session, so remove it.
            if (lastForegroundPackage.isNotEmpty()) {
                unlockedPackages.remove(lastForegroundPackage)
                // If the block screen was for the previous app, reset it too.
                if (activelyBlocking == lastForegroundPackage) {
                    activelyBlocking = ""
                }
            }
            lastForegroundPackage = foreground
        }

        // ── Should we block this package? ─────────────────────────────────────
        if (!repo.isBlocked(foreground)) return

        // Already unlocked in this session → let the user use the app freely
        if (foreground in unlockedPackages) return

        // Block screen is already showing for this package → don't re-launch
        if (activelyBlocking == foreground) return

        // New block session: show the block screen
        activelyBlocking = foreground
        launchBlockScreen(foreground)
    }

    private fun getForegroundPackage(): String? {
        val now = System.currentTimeMillis()
        return usageStats
            .queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY,
                now - USAGE_STATS_WINDOW_MS,
                now
            )
            ?.filter { it.lastTimeUsed > 0 }
            ?.maxByOrNull { it.lastTimeUsed }
            ?.packageName
    }

    private fun launchBlockScreen(blockedPackage: String) {
        val intent = Intent(this, BlockScreenActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(BlockScreenActivity.EXTRA_BLOCKED_PACKAGE, blockedPackage)
        }
        startActivity(intent)
    }

    // ── Notification ─────────────────────────────────────────────────────────

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "App Blocker",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Monitors foreground apps to enforce PIN lock"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setContentTitle(getString(R.string.notification_title))
        .setContentText(getString(R.string.notification_text))
        .setSmallIcon(android.R.drawable.ic_lock_lock)
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    // ── Constants ────────────────────────────────────────────────────────────

    companion object {
        const val ACTION_APP_UNBLOCKED   = "com.example.appblocker.ACTION_APP_UNBLOCKED"
        const val EXTRA_UNLOCKED_PACKAGE = "unlocked_package"

        private const val NOTIFICATION_ID       = 1001
        private const val CHANNEL_ID            = "app_blocker_channel"
        private const val POLL_INTERVAL_MS      = 1_000L
        private const val USAGE_STATS_WINDOW_MS = 10_000L
    }
}

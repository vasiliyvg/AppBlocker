package com.example.appblocker.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Unit tests for [BlockedAppsRepository].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class BlockedAppsRepositoryTest {

    private lateinit var repo: BlockedAppsRepository

    companion object {
        private const val PKG_INSTAGRAM  = "com.instagram.android"
        private const val PKG_YOUTUBE    = "com.google.android.youtube"
        private const val PKG_TIKTOK     = "com.zhiliaoapp.musically"
    }

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        repo = BlockedAppsRepository(context)
        // Clear state between tests
        repo.setBlockedApps(emptySet())
    }

    // ── Initial state ─────────────────────────────────────────────────────────

    @Test
    fun `getBlockedApps returns empty set initially`() {
        assertTrue(repo.getBlockedApps().isEmpty())
    }

    @Test
    fun `isBlocked returns false for any package when list is empty`() {
        assertFalse(repo.isBlocked(PKG_INSTAGRAM))
    }

    // ── blockApp ─────────────────────────────────────────────────────────────

    @Test
    fun `blockApp adds package to the blocked set`() {
        repo.blockApp(PKG_INSTAGRAM)
        assertTrue(repo.isBlocked(PKG_INSTAGRAM))
    }

    @Test
    fun `blockApp does not affect other packages`() {
        repo.blockApp(PKG_INSTAGRAM)
        assertFalse(repo.isBlocked(PKG_YOUTUBE))
    }

    @Test
    fun `blockApp is idempotent — blocking the same app twice does not duplicate`() {
        repo.blockApp(PKG_INSTAGRAM)
        repo.blockApp(PKG_INSTAGRAM)
        assertEquals(1, repo.getBlockedApps().size)
    }

    @Test
    fun `blockApp can add multiple different packages`() {
        repo.blockApp(PKG_INSTAGRAM)
        repo.blockApp(PKG_YOUTUBE)
        repo.blockApp(PKG_TIKTOK)
        val blocked = repo.getBlockedApps()
        assertEquals(3, blocked.size)
        assertTrue(blocked.containsAll(listOf(PKG_INSTAGRAM, PKG_YOUTUBE, PKG_TIKTOK)))
    }

    // ── unblockApp ───────────────────────────────────────────────────────────

    @Test
    fun `unblockApp removes a previously blocked package`() {
        repo.blockApp(PKG_INSTAGRAM)
        repo.unblockApp(PKG_INSTAGRAM)
        assertFalse(repo.isBlocked(PKG_INSTAGRAM))
    }

    @Test
    fun `unblockApp does not affect other blocked packages`() {
        repo.blockApp(PKG_INSTAGRAM)
        repo.blockApp(PKG_YOUTUBE)
        repo.unblockApp(PKG_INSTAGRAM)
        assertTrue(repo.isBlocked(PKG_YOUTUBE))
    }

    @Test
    fun `unblockApp on a non-blocked package does not throw`() {
        try {
            repo.unblockApp(PKG_INSTAGRAM)  // never blocked
        } catch (e: Exception) {
            fail("Expected no exception: ${e.message}")
        }
    }

    @Test
    fun `unblockApp results in an empty set when the last package is removed`() {
        repo.blockApp(PKG_INSTAGRAM)
        repo.unblockApp(PKG_INSTAGRAM)
        assertTrue(repo.getBlockedApps().isEmpty())
    }

    // ── block → unblock → block cycle ────────────────────────────────────────

    @Test
    fun `re-blocking a previously unblocked package works correctly`() {
        repo.blockApp(PKG_INSTAGRAM)
        repo.unblockApp(PKG_INSTAGRAM)
        repo.blockApp(PKG_INSTAGRAM)
        assertTrue(repo.isBlocked(PKG_INSTAGRAM))
    }

    // ── setBlockedApps ───────────────────────────────────────────────────────

    @Test
    fun `setBlockedApps replaces the entire set`() {
        repo.blockApp(PKG_INSTAGRAM)
        repo.setBlockedApps(setOf(PKG_YOUTUBE, PKG_TIKTOK))
        assertFalse(repo.isBlocked(PKG_INSTAGRAM))
        assertTrue(repo.isBlocked(PKG_YOUTUBE))
        assertTrue(repo.isBlocked(PKG_TIKTOK))
    }

    @Test
    fun `setBlockedApps with empty set clears all`() {
        repo.blockApp(PKG_INSTAGRAM)
        repo.blockApp(PKG_YOUTUBE)
        repo.setBlockedApps(emptySet())
        assertTrue(repo.getBlockedApps().isEmpty())
    }

    // ── Persistence (same repo instance, re-read) ─────────────────────────────

    @Test
    fun `getBlockedApps returns a snapshot — mutations do not affect internal state`() {
        repo.blockApp(PKG_INSTAGRAM)
        val snapshot = repo.getBlockedApps().toMutableSet()
        snapshot.add(PKG_YOUTUBE)          // mutate the returned copy
        // Internal state must be unchanged
        assertFalse(repo.isBlocked(PKG_YOUTUBE))
    }
}

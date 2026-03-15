# App Blocker

An Android application that lets you lock any installed app behind a 4-digit PIN.
When a blocked app comes to the foreground, a full-screen PIN gate appears on top of it.
The user must enter the correct PIN to access the app.

---

## Features

- **Block any user-installed app** via a simple toggle switch
- **4-digit PIN gate** with SHA-256 hashed storage — PIN is never stored in plaintext
- **Session-based unlocking** — once unlocked, the app stays accessible until you leave it; re-opening requires the PIN again
- **Persistent foreground service** — monitoring continues while the screen is on, even when App Blocker itself is not visible
- **First-run PIN setup** with a confirm step
- **Change PIN** via the toolbar overflow menu
- **Search** to quickly find apps in the list
- Android 12+ compatible (API 31+)

---

## Architecture

```
app/src/main/java/com/example/appblocker/
├── MainActivity.kt              # App list, permission checks, service start
├── SetupActivity.kt             # First-run PIN creation (enter + confirm)
├── BlockScreenActivity.kt       # Full-screen PIN gate shown over blocked apps
├── AppBlockerService.kt         # Foreground service — polls UsageStatsManager
├── data/
│   ├── PinManager.kt            # PIN hashing (SHA-256) and verification
│   └── BlockedAppsRepository.kt # Persists blocked package names (SharedPreferences)
└── ui/
    └── InstalledAppAdapter.kt   # RecyclerView adapter for the app list
```

### How it works end-to-end

```
1. First launch → SetupActivity (create 4-digit PIN)
2. MainActivity checks two special permissions:
     • PACKAGE_USAGE_STATS  — detect which app is in the foreground
     • SYSTEM_ALERT_WINDOW  — draw the PIN gate over other apps
3. Permissions granted → AppBlockerService starts (sticky foreground service)
4. Service polls UsageStatsManager every second
5. Blocked app detected → BlockScreenActivity launches as a new task on top
6. User enters correct PIN:
     ✓ Correct → service enters unlock session, overlay finishes
     ✗ Wrong   → shake animation, error counter increments
7. User leaves blocked app → session ends, next open requires PIN again
```

---

## Requirements

| Tool | Version |
|---|---|
| Android Studio | Hedgehog (2023.1.1) or newer |
| JDK | 17 (bundled with Android Studio) |
| Android SDK | API 31 (compile target: API 35) |
| Gradle | 8.7 (downloaded automatically via wrapper) |
| Physical device | Android 8.0+ (API 26+); Android 12 recommended |

> **Note:** A physical device is strongly recommended.
> The emulator does not expose `UsageStatsManager` reliably, so foreground detection may not work correctly.

---

## Setup

### 1. Clone the repository

```bash
git clone https://github.com/your-username/app-blocker.git
cd app-blocker
```

### 2. Open in Android Studio

**File → Open** → select the `app-blocker/` folder → wait for Gradle sync to finish.

### 3. Grant special permissions (first run)

App Blocker requires two permissions that cannot be granted at runtime via a standard dialog —
the user must enable them manually:

| Permission | Why | Where |
|---|---|---|
| **Usage Access** | Detect which app is in the foreground | Settings → Apps → Special app access → Usage access |
| **Display over other apps** | Show the PIN gate on top of blocked apps | Settings → Apps → Special app access → Display over other apps |

The app will open the correct Settings screen automatically on first launch.

### 4. Build & run

**Option A — Run directly on device (recommended):**
```
Connect device via USB → enable USB Debugging → press Run ▶ (Shift+F10)
```

**Option B — Build APK:**
```
Build → Build Bundle(s) / APK(s) → Build APK(s)
Output: app/build/outputs/apk/debug/app-debug.apk
```

---

## Permissions

| Permission | Purpose |
|---|---|
| `PACKAGE_USAGE_STATS` | Detect the foreground app via `UsageStatsManager` |
| `SYSTEM_ALERT_WINDOW` | Overlay the PIN gate on top of blocked apps |
| `FOREGROUND_SERVICE` | Keep the monitor service alive |
| `FOREGROUND_SERVICE_DATA_SYNC` | Required foreground service type on API 34+ |
| `QUERY_ALL_PACKAGES` | List all installed apps |
| `POST_NOTIFICATIONS` | Show the persistent "App Blocker active" notification (API 33+) |

---

## Running Tests

### Unit tests (JVM — no device needed)

```bash
./gradlew test
```

Results: `app/build/reports/tests/testDebugUnitTest/index.html`

| Test class | Coverage |
|---|---|
| `PinManagerTest` | PIN hashing, verification, SHA-256 storage, edge cases |
| `BlockedAppsRepositoryTest` | block/unblock/persist, idempotency, snapshot isolation |
| `SessionUnlockLogicTest` | Full session state machine: block → unlock → leave → re-block |

### Instrumented tests (requires connected device or emulator)

```bash
./gradlew connectedAndroidTest
```

Results: `app/build/reports/androidTests/connected/index.html`

| Test class | Coverage |
|---|---|
| `BlockScreenActivityTest` | Numpad UI, dot indicators, wrong PIN error, correct PIN dismisses |
| `SetupActivityTest` | Enter → Confirm flow, mismatch error, delete button, PIN saved |

---

## Android 12 Compatibility Notes

| Change | Details |
|---|---|
| `android:exported` | Explicitly set on every `<activity>` and `<service>` |
| `PendingIntent` flags | All intents use `FLAG_IMMUTABLE` (required on API 31+) |
| Foreground service type | `dataSync` — `specialUse` is API 34+ only |
| `POST_NOTIFICATIONS` | Requested at runtime only on API 33+ |
| FGS launch restriction | Service is only started from `onResume()` (a foreground context) |
| Splash screen | `androidx-splashscreen` library fixes the forced white flash on API 31+ |

---

## Security

- The PIN is stored as a **SHA-256 hash** in `SharedPreferences` — the raw PIN is never persisted
- Hashing is deterministic and constant-time comparison is used for verification
- The `BlockedAppsRepository` returns an immutable snapshot — external mutations do not affect internal state
- Keystores and signing configs are excluded from version control via `.gitignore`

---

## License

MIT License — see [LICENSE](LICENSE) for details.

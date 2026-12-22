# SwipeClean

<p align="left">
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Android%2011%E2%80%9316%20(API%2030%E2%80%9336)-3DDC84?logo=android&logoColor=white" />
  <img alt="Language" src="https://img.shields.io/badge/Kotlin-2.1.10-7F52FF?logo=kotlin&logoColor=white" />
  <img alt="UI" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" />
  <img alt="Offline" src="https://img.shields.io/badge/100%25%20Offline-Zero%20Internet%20Permission-0F172A" />
</p>

**SwipeClean** is a 100% offline, native Android storage cleaner built with **Kotlin** and **Jetpack Compose**. Browse any folder on your phone—including standard storage (`DCIM`, `Downloads`, `Documents`), `Android/media`, and restricted system folders (`Android/data`, `Android/obb`) via **Shizuku**—and clean files **in place** with fast previews: swipe right to keep, swipe left to stage for deletion.

---

## Download APK

> **Latest Build (v1.0.0 — Ready to Sideload):**  
> **[Download SwipeClean-v1.0.0-debug.apk](https://github.com/JeswinSaidhu/swipeClean/raw/main/releases/SwipeClean-v1.0.0-debug.apk)**  
> *(Also located in this repository at [`releases/SwipeClean-v1.0.0-debug.apk`](releases/SwipeClean-v1.0.0-debug.apk))*

### Sideloading Instructions
1. Download [`SwipeClean-v1.0.0-debug.apk`](releases/SwipeClean-v1.0.0-debug.apk) onto your Android phone (Android 11 / API 30 or higher).
2. Tap the APK to install (enable **Install unknown apps** if prompted).
3. Open **SwipeClean** and grant **All Files Access** for standard folders (`DCIM`, `Downloads`, `Documents`, `Android/media`).
4. *(Optional, for `Android/data` & `Android/obb`)* Start [Shizuku](https://shizuku.rikka.app/), open the top-right menu (`⋮`) → **Access & Shizuku**, and grant Shizuku permission.

---

## Safety & Design Guarantees

- **In-Place Only:** Swiping right (**Keep**) leaves the file completely untouched in its exact original folder—never moved, copied, or renamed.
- **Zero Instant Deletion on Swipe:** Swiping left only stages the file into a **Pending Delete** queue. Files are only removed from disk after you inspect the Review screen and confirm **Delete Permanently**.
- **App Binary Protection by Default:** Subdirectories are always excluded from the swipe deck. System/app database files (`.obb`, `.nomedia`, `.db`, `.db-wal`, `.db-shm`, `.db-journal`, `.sqlite`, `.sqlite3`) are hidden behind a locked off-by-default filter toggle.
- **No Shell Command Hacks:** Inside the privileged Shizuku service (`UID 2000`), all I/O uses pure Java/Kotlin `File`, `ParcelFileDescriptor`, and `MessageDigest` APIs—never `Runtime.exec("ls")` or `rm`.
- **Zero File Descriptor Leaks (`EMFILE`-Safe):** Every `ParcelFileDescriptor` is closed deterministically when cards decode or leave the active preload window, allowing smooth sessions across 1,000+ files.
- **100% Offline:** Zero analytics, zero telemetry, and `android.permission.INTERNET` is explicitly stripped from the merged manifest.

---

## Key Features & Technical Specs

### 1. Dual Storage Access Architecture
A unified `StorageRepository` (`RoutingStorageRepository`) automatically selects the right backend based on the target path:

| Folder Scope | Backend | Access Mechanism |
|---|---|---|
| `DCIM`, `Downloads`, `Documents`, `Android/media`, and general storage | `DirectStorageBackend` | `MANAGE_EXTERNAL_STORAGE` + `java.io.File` |
| `Android/data` & `Android/obb` | `ShizukuStorageBackend` | `Shizuku.UserService` over `IPrivilegedFileService.aidl` (`UID 2000`) |

**AIDL Contract (`IPrivilegedFileService.aidl`):**
- `listEntries(String dirPath)` → returns `List<FileNodeParcelable>` (`name`, `path`, `sizeBytes`, `lastModified`, `isDirectory`)
- `openReadOnly(String filePath)` → returns `ParcelFileDescriptor`
- `deleteFile(String filePath)` → deletes files only (explicitly refuses directories)
- `exists(String filePath)`
- `computeSha256(String filePath)`

Includes sticky binder received/dead listeners, automatic reconnect handling, and a fallback banner if Shizuku stops after a device reboot.

### 2. Multi-Format In-Place Preview Engine
Preloads the active card plus the next 2 cards (`PreviewPreloader`) for responsive 60/120fps swiping without copying restricted folders out of `Android/data` or `Android/obb`:

- **Photos / GIFs / WebP / HEIC / AVIF:** Full-bleed preview via custom **Coil** `StorageFileFetcher` + `ImageDecoderDecoder`, supporting pinch-to-zoom, double-tap zoom, and tap-to-toggle metadata overlay.
- **Videos (`.mp4`, `.mkv`, `.mov`, `.webm`, `.3gp`, `.m4v`):** Auto-playing muted loop on the active card via **Media3 ExoPlayer** backed by a custom seekable `PfdDataSource` (`FileChannel.position`), with mute/unmute toggle, duration badge, and immediate release on swipe. Preloaded cards display static frames via `MediaMetadataRetriever`.
- **PDFs (`.pdf`):** Sharp on-card rendering via Android's `PdfRenderer` directly from `ParcelFileDescriptor`, with `Page X / N` badge and Previous/Next page controls.
- **Text / Code / Logs / CSV / JSON:** Reads strictly the first **4 KB** and displays a scrollable monospace preview.
- **Office Docs, APKs, Archives & Other Files:** Clean metadata card with file type badge, parent path, size, last-modified timestamp, and **Tap to Open** (streams a single temporary copy into `cacheDir/external_open/` for Shizuku files, launches via `FileProvider`, and auto-purges temp copies).

### 3. Smart Session Controls & Duplicate Detection
- **Room Kept-File Tracking:** Persists kept decisions in SQLite keyed by `(absolutePath, lastModified, sizeBytes)` so already-reviewed files stay hidden across sessions and automatically reappear if modified on disk. Includes per-folder kept history reset.
- **Auto-Queue Exact Duplicates:** Available from the top menu bar—groups files by identical byte size first, computes SHA-256 only on size collisions, preserves the oldest original untouched in place, and stages exact duplicates into the Review screen.
- **Clean Menu-Driven UI:** Minimalist OLED-dark and grouped-light Material 3 interface with quick-jump folder pills, interactive breadcrumbs, deck filter/sort options (`Largest First`, `Oldest First`, `Newest First`, `Name A–Z`), full folder back-gesture navigation, and a Review screen with Grid/List toggle, tap-to-rescue, Rescue All, confirmation dialog, live deletion progress bar, and freed-space report.

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language & UI | Kotlin 2.1.10, Jetpack Compose (BOM 2025.02.00), Material 3 |
| SDK Targets | `minSdk = 30` (Android 11), `compileSdk = 36`, `targetSdk = 36` (Android 16) |
| Async & State | Kotlin Coroutines, `StateFlow`, Compose Navigation |
| Local Database | Room 2.7.1 (KSP) |
| Privileged Storage | Shizuku API & Provider `13.1.5` + AIDL |
| Media Previews | Coil `2.7.0` (`coil-compose`, `coil-gif`), Media3 ExoPlayer `1.5.1`, Android `PdfRenderer` |
| Testing | JUnit 4, Coroutines Test, Robolectric `4.14.1`, Room Testing |

---

## Project Structure

```text
app/src/main/
├── aidl/com/local/swipeclean/shizuku/   # FileNodeParcelable & IPrivilegedFileService AIDL
└── java/com/local/swipeclean/
    ├── domain/                          # FileSafetyFilter, DuplicateFinder, SwipeDeckStateMachine
    ├── data/
    │   ├── db/                          # Room KeptFileEntity, KeptFileDao, KeptFileRepository
    │   ├── prefs/                       # System / Dark / Light theme preferences
    │   └── storage/                     # Direct & Shizuku backends, RoutingStorageRepository, TempFileOpener
    ├── shizuku/                         # PrivilegedFileService (UID 2000) & ShizukuConnectionManager
    ├── preview/                         # Coil Fetcher, PfdDataSource, PdfPreviewEngine, TextSnippetLoader, PreviewPreloader
    └── ui/                              # HomeScreen, SwipeDeckScreen, ReviewDeleteScreen, Theme & Navigation
```

---

## Building & Testing Locally

Requires **JDK 21** (standard OpenJDK / Oracle JDK 21) and **Android SDK API 36**:

```bash
git clone https://github.com/JeswinSaidhu/swipeClean.git
cd swipeClean

# Run all unit tests (state machine, safety filter, duplicate finder, Room DAO)
./gradlew testDebugUnitTest

# Assemble debug APK
./gradlew assembleDebug
```

The built APK will be output to `app/build/outputs/apk/debug/app-debug.apk`.

---

## Author & Contact

Built by **Jeswin Saidhu**

Have a suggestion, feature idea, or bug report? Feel free to reach out or open an issue!

- **Email:** [ambati.jeswin@gmail.com](mailto:ambati.jeswin@gmail.com)
- **GitHub:** [@JeswinSaidhu](https://github.com/JeswinSaidhu)
- **Issues & Suggestions:** [Open an Issue on GitHub](https://github.com/JeswinSaidhu/swipeClean/issues)

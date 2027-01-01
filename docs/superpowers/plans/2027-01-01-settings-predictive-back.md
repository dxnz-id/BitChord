# Predictive Back Settings Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Geser dari tepi kiri pada halaman Settings mengikuti jari lewat predictive back sistem Android, dengan halaman sebelumnya terlihat, commit mem-pop sekali, cancel kembali tanpa pop, dan Back button tetap bekerja.

**Architecture:** Transisi halaman utama diubah dari `AnimatedContent` otomatis menjadi `Transition.AnimatedContent` dengan `SeekableTransitionState`; handler predictive back hanya men-seek transisi saat gesture tepi kiri berjalan dan `LaunchedEffect` tetap menggerakkan transisi normal. Pure helper untuk pemetaan progress dan langkah back dipisahkan agar bisa diuji tanpa device.

**Tech Stack:** Kotlin, Jetpack Compose Animation 1.10.5 (`SeekableTransitionState`, `Transition.AnimatedContent`), `androidx.activity.compose.PredictiveBackHandler` / `BackEventCompat`, JUnit4.

**Spec:** `docs/superpowers/specs/2027-01-01-settings-predictive-back-design.md`

## Global Constraints

- Target SDK 36, Compose Animation 1.10.5, `activity-compose` 1.9.3.
- Pertahankan kurva `CubicBezierEasing(0.32f, 0.72f, 0f, 1f)` dan durasi 380ms untuk slide Settings.
- Jangan menambah komentar baru di kode.
- Jangan commit atau push; semua perubahan tetap di working tree.
- Jangan mengubah scroll horizontal baris App Icon, scroll vertikal Settings, slider, atau transisi non-Settings (fade 180ms).
- Hanya swipe dari tepi kiri yang di-scrub; tepi kanan memakai pop biasa.

## Review Focus

- Cancel setelah drag sebagian harus mengembalikan halaman ke posisi semula tanpa mengubah stack.
- Commit harus mem-pop tepat satu langkah, tidak dua kali, termasuk saat gesture cepat atau Back button ditekan.
- Scroll horizontal App Icon dan scroll vertikal/slider Settings harus tetap bekerja; gesture hanya dimiliki sistem di zona tepi layar.
- Dialog, sheet, dan alert yang terbuka di atas Settings harus tetap menangkap Back sebelum handler halaman.
- Perangkat tanpa predictive back (3-tombol/Android lama) dan swipe dari tepi kanan harus tetap bisa back dengan animasi pop normal.

---

### Task 1: Helper murni dan test unit

**Files:**
- Create: `app/src/main/java/com/music/bitchord/SettingsBackMotion.kt`
- Create: `app/src/test/java/com/music/bitchord/SettingsBackMotionTest.kt`
- Modify: `app/src/main/java/com/music/bitchord/MainActivity.kt` (hapus deklarasi `private val SettingsSlideEasing` di bagian bawah file)
- Modify: `app/src/main/java/com/music/bitchord/ui/navigation/AppNavigator.kt`
- Modify: `app/src/test/java/com/music/bitchord/AppNavigatorTest.kt`

**Interfaces:**
- Consumes: `CubicBezierEasing`, `AppDestination`, `AppRoute`, `RouteEntry`.
- Produces:
  - `internal val SettingsSlideEasing: CubicBezierEasing`
  - `internal fun settingsSeekFraction(progress: Float): Float`
  - `internal fun isSettingsPageTransition(initial: AppDestination, target: AppDestination, settingsOnStack: Boolean): Boolean`
  - `fun AppNavigator.peekEntryAfterPop(depth: Int = detailDepth()): RouteEntry?`

- [ ] **Step 1: Tulis test helper yang gagal**

Di `SettingsBackMotionTest.kt`, uji:
- `settingsSeekFraction(0f) == 0f`, `settingsSeekFraction(1f) == 1f`.
- Untuk progress `0.25f`, `0.5f`, `0.75f`: `SettingsSlideEasing.transform(settingsSeekFraction(progress))` sama dengan `progress` dalam toleransi `0.001f`.
- Nilai naik monoton di `0f, 0.25f, 0.5f, 0.75f, 1f`, dan progress di luar `0..1` di-clamp.

Di `AppNavigatorTest.kt`, tambah test:
- `settingsSlideOnlyWhenEitherPageIsSettings`: Tab→Settings, Settings→AccountScrobbling, Settings→Tab bernilai true; Release→Settings, Tab→Spotify bernilai false.
- `peekEntryAfterPopFindsPreviousVisibleRoute`: stack `[Settings, SettingsSection]` mengembalikan entry Settings; stack satu route mengembalikan null; stack `[History(depth 0), Settings(depth 1)]` dengan depth 1 mengembalikan null karena route sebelumnya tertutup detail.

- [ ] **Step 2: Jalankan test untuk memastikan gagal**

Run: `.\gradlew.bat :app:testDevDebugUnitTest --tests "com.music.bitchord.SettingsBackMotionTest" --tests "com.music.bitchord.AppNavigatorTest" --console=plain`

Expected: FAIL karena `settingsSeekFraction`, `isSettingsPageTransition`, dan `peekEntryAfterPop` belum ada.

- [ ] **Step 3: Implementasikan helper**

Di `SettingsBackMotion.kt` (package `com.music.bitchord`):
- `internal val SettingsSlideEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)`.
- `settingsSeekFraction(progress)` clamp progress ke `0f..1f`, lalu binary search 24 iterasi pada input `x` di `0f..1f` sampai `SettingsSlideEasing.transform(x) >= progress`, kembalikan titik tengah. Tujuannya offset visual linear terhadap jari meskipun transisi memakai easing.

Di `AppNavigator.kt`:
- `isSettingsPageTransition` memakai definisi `pagePair` yang sekarang ada di `MainActivity` (`initial` dan `target` masing-masing Tab atau Route) lalu `pagePair && (initial.isSettingsPage(settingsOnStack) || target.isSettingsPage(settingsOnStack))`.
- `peekEntryAfterPop(depth)` mengembalikan `null` kalau stack kosong atau `depth > top.detailDepth` (pop akan mem-pop detail, bukan route); selain itu ambil entry kedua dari belakang yang `depth <= entry.detailDepth`.

Di `MainActivity.kt`, hapus `private val SettingsSlideEasing = ...` agar memakai milik `SettingsBackMotion.kt`.

- [ ] **Step 4: Jalankan test sampai lulus**

Run: perintah yang sama dengan Step 2.

Expected: PASS untuk `SettingsBackMotionTest` dan `AppNavigatorTest`.

---

### Task 2: Transisi halaman memakai `Transition.AnimatedContent`

**Files:**
- Modify: `app/src/main/java/com/music/bitchord/MainActivity.kt`

**Interfaces:**
- Consumes: `SettingsSlideEasing`, `isSettingsPageTransition`, `SettingsSlideEasing` dari Task 1.
- Produces: `pageDestination`, `pageTransitionState: SeekableTransitionState<AppDestination>`, `pageTransition: Transition<AppDestination>` yang dipakai Task 3.

- [ ] **Step 1: Tambahkan state transisi dan destinasi halaman**

Di dekat state navigasi (sekitar `visibleEntry`/`detail`), definisikan:
```kotlin
val pageDestination = when {
    visibleEntry != null -> AppDestination.Route(visibleEntry)
    detail != null -> AppDestination.Release(detail.browseId)
    else -> AppDestination.Tab(selectedTab)
}
```
Tambahkan import `androidx.compose.animation.core.SeekableTransitionState` dan `androidx.compose.animation.core.rememberTransition`. Sebelum handler back, buat:
```kotlin
val pageTransitionState = remember { SeekableTransitionState(pageDestination) }
val pageTransition = rememberTransition(pageTransitionState, label = "content")
LaunchedEffect(pageDestination) {
    if (pageTransitionState.currentState != pageDestination ||
        pageTransitionState.targetState != pageDestination
    ) {
        pageTransitionState.animateTo(pageDestination)
    }
}
```
Efek ini menggerakkan transisi normal; jangan mengubah target saat gesture predictive kecuali lewat handler Task 3.

- [ ] **Step 2: Ganti `AnimatedContent` menjadi `pageTransition.AnimatedContent`**

Di dalam `Isolated` → `Row` → `Box`, ganti:
```kotlin
AnimatedContent(
    targetState = when { ... },
    ...
)
```
menjadi `pageTransition.AnimatedContent(...)` dengan parameter `contentKey`, `transitionSpec`, `modifier`, `label`, dan isi yang sama; hapus argumen `targetState` dan pakai `pageDestination` yang sudah dihitung.

Di `transitionSpec`, ganti perhitungan `pagePair`/`settingsTransition` dengan:
```kotlin
val settingsOnStack = navigator.entries.any { it.route == AppRoute.Settings }
if (isSettingsPageTransition(initialState, targetState, settingsOnStack)) {
    ...
}
```
Pertahankan `forward`, `targetZIndex`, slide `it` / `-it / 3`, dan fade `tween(180)` persis seperti sekarang.

- [ ] **Step 3: Compile dan cek transisi normal**

Run: `.\gradlew.bat :app:compileDevDebugKotlin --console=plain`

Expected: BUILD SUCCESSFUL. Pastikan push/pop Settings masih memakai slide 380ms dan transisi non-Settings masih fade 180ms.

---

### Task 3: Predictive back handler, opt-in manifest, dan verifikasi

**Files:**
- Modify: `app/src/main/java/com/music/bitchord/MainActivity.kt`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: `pageDestination`, `pageTransitionState`, `pageDestination`, `goBack`, `scope`, `isSettingsPageTransition`, `settingsSeekFraction`, `SettingsSlideEasing`.
- Produces: `PredictiveBackHandler` untuk back Settings; `BackHandler` fallback tetap untuk kasus lain.

- [ ] **Step 1: Hitung langkah back Settings**

Sebelum handler back, setelah `goBack` didefinisikan, hitung:
```kotlin
val settingsOnStack = navigator.entries.any { it.route == AppRoute.Settings }
val previousEntry = navigator.peekEntryAfterPop(detailStack.size)
    ?.takeIf { it.route !is AppRoute.ArtistShelf }
val backDestination = when {
    previousEntry != null -> AppDestination.Route(previousEntry)
    topDetail != null -> AppDestination.Release(topDetail.browseId)
    else -> AppDestination.Tab(selectedTab)
}
val predictiveSettingsBack = canGoBack &&
    isSettingsPageTransition(pageDestination, backDestination, settingsOnStack)
```

- [ ] **Step 2: Ganti handler back halaman**

Ganti `BackHandler(enabled = canGoBack, onBack = goBack)` menjadi:
```kotlin
PredictiveBackHandler(enabled = predictiveSettingsBack) { progress ->
    var seeking = false
    try {
        progress.collect { event ->
            if (event.swipeEdge == BackEventCompat.EDGE_LEFT) {
                seeking = true
                pageTransitionState.seekTo(
                    fraction = settingsSeekFraction(event.progress),
                    targetState = backDestination,
                )
            }
        }
        goBack()
    } catch (cancelled: CancellationException) {
        if (seeking) {
            scope.launch { pageTransitionState.animateTo(pageDestination) }
        }
        throw cancelled
    }
}
BackHandler(enabled = canGoBack && !predictiveSettingsBack, onBack = goBack)
```
Import `androidx.activity.BackEventCompat`, `androidx.activity.compose.PredictiveBackHandler`, `kotlinx.coroutines.CancellationException`. Posisi handler tetap sama sehingga dialog/sheet/alert yang mendaftar setelahnya tetap menang.

- [ ] **Step 3: Tambahkan opt-in manifest**

Di `<application>` `app/src/main/AndroidManifest.xml`, tambahkan `android:enableOnBackInvokedCallback="true"`.

- [ ] **Step 4: Jalankan unit test dan build**

Run:
```powershell
.\gradlew.bat :app:testDevDebugUnitTest --tests "com.music.bitchord.SettingsBackMotionTest" --tests "com.music.bitchord.AppNavigatorTest" --console=plain
.\gradlew.bat :app:assembleDevBenchmark --console=plain
```
Expected: unit test PASS, build `devBenchmark` SUCCESSFUL.

- [ ] **Step 5: Verifikasi manual bila ada emulator/device**

Cek dengan gesture navigation Android 13+:
- Swipe tepi kiri di Settings → SettingsSection → SettingsChoice: halaman atas mengikuti jari, halaman bawah terlihat, cancel kembali tanpa pop, commit pop sekali.
- Tombol Back tetap mem-pop Settings dengan animasi slide 380ms.
- Swipe tepi kanan mem-pop dengan animasi pop biasa, bukan scrub.
- Dialog/sheet di atas Settings menutup lebih dulu saat Back.
- Baris App Icon masih bisa digeser horizontal; scroll vertikal dan slider tetap normal.
- Mode 3-tombol/tanpa predictive back: Back button tetap berfungsi.

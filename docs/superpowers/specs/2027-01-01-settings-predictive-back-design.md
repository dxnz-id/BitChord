# Predictive back untuk halaman Settings

## Tujuan

Swipe kembali dari tepi kiri di Settings terasa seperti iOS: halaman atas mengikuti jari, halaman sebelumnya sudah terlihat di belakangnya, lepas jari melanjutkan pop kalau cukup jauh/cepat, dan batal membuat halaman kembali ke posisi semula. Tombol Back dan tombol back sistem tetap bekerja seperti sekarang.

## Bukan tujuan

- Tidak membuat gesture pointer kustom untuk tepi layar.
- Tidak mengubah scroll vertikal Settings, slider, atau baris App Icon yang bisa digeser horizontal.
- Tidak menambah animasi predictive back untuk halaman di luar Settings; transisi non-Settings tetap fade 180ms.
- Tidak mengubah paket aplikasi atau cara build APK.

## Keputusan yang sudah diambil

- **A dipilih: `PredictiveBackHandler` + transisi yang bisa di-seek.** Sistem Android yang memiliki gesture tepi, jadi aplikasi tidak berebut touch dengan scroll horizontal. Efek interaktif mengikuti `progress` dari sistem.
- **B ditolak: pointer gesture kustom di tepi kiri.** Konsisten di Android lama, tetapi bisa bentrok dengan gesture back sistem dan dengan baris App Icon; menangani konsumsi event serta scroll di dalamnya jauh lebih rapuh.

## Batasan

- Target SDK 36, Compose Animation 1.10.5 sudah punya `SeekableTransitionState` dan `Transition.AnimatedContent`.
- Kurva dan durasi slide Settings yang sekarang dipertahankan: `CubicBezierEasing(0.32f, 0.72f, 0f, 1f)`, 380ms.
- Urutan prioritas back yang sekarang harus tetap: dialog/sheet yang dibuka belakangan tetap menang atas navigasi halaman.
- Tidak ada komentar baru di kode; jangan commit atau push tanpa instruksi.

## Desain

### Transisi halaman

Ganti `AnimatedContent` halaman utama dengan `Transition.AnimatedContent` yang dipakai bersama sebuah `SeekableTransitionState<AppDestination>`. Isi, `contentKey`, modifier, aturan z-index, dan `transitionSpec` yang sekarang dipindahkan apa adanya supaya transisi normal tetap sama.

Untuk perubahan navigasi biasa, target transisi diperbarui dan dianimasikan ke destinasi baru. Saat predictive back sedang berjalan, handler menjadi satu-satunya pemilik target transisi: target diarahkan ke destinasi setelah satu langkah back tanpa mem-pop stack, lalu `fraction` di-seek mengikuti progress sistem.

Karena `fraction` transisi melewati easing, progress 0..1 dari sistem dipetakan lewat kebalikan `SettingsSlideEasing` sebelum di-seek. Hasilnya offset halaman mengikuti jari secara linear, bukan melompat karena kurva. Saat commit, stack di-pop sekali dan transisi diselesaikan ke destinasi sebelumnya dengan kurva 380ms. Saat cancel, target dikembalikan ke halaman sekarang dan transisi balik ke `fraction` 0.

`PredictiveBackHandler` hanya aktif kalau langkah back berikutnya memang akan memakai slide Settings. Handler dipasang di posisi prioritas yang sama dengan `BackHandler` halaman sekarang; handler back lain yang didaftarkan setelahnya tetap menang. Kalau predictive back tidak tersedia (Android lama atau gesture nav dimatikan), `BackHandler` yang sudah ada tetap menangani tombol Back dengan `goBack` yang sama.

Scrub hanya dilakukan untuk gesture dari tepi kiri, sesuai perilaku Settings ala iOS. Swipe dari tepi kanan tetap memicu back, tetapi memakai animasi pop biasa; arah slide tidak dibalik.

### Kontrak gesture

- Mulai: simpan destinasi sekarang, hitung destinasi tujuan tanpa mengubah navigator, arahkan transisi ke tujuan dengan progress 0.
- Bergerak: petakan progress sistem ke offset visual, tanpa menyentuh navigator atau state scroll halaman.
- Lepas/commit: pop satu langkah lewat jalur `goBack` yang sama, selesaikan transisi, jangan memanggil pop dua kali.
- Batal: tidak ada perubahan stack; transisi kembali ke halaman semula.
- Back button fisik/3-tombol: alur kosong dari handler langsung memanggil `goBack`; animasi normal tetap berjalan.

### Kompatibilitas sistem

Tambahkan opt-in `android:enableOnBackInvokedCallback="true"` di manifest kalau belum ada, supaya predictive back juga aktif di Android 13/14. Verifikasi bahwa dialog, sheet, dan tombol Back di layar lain tidak berubah di luar Settings.

## Berkas yang kemungkinan tersentuh

- `app/src/main/java/com/music/bitchord/MainActivity.kt` untuk handler dan transisi halaman.
- `app/src/main/AndroidManifest.xml` untuk opt-in predictive back.
- Helper kecil yang bisa diuji untuk pemetaan progress dan penentuan langkah back Settings, plus test unitnya (di dekat `AppNavigatorTest` atau file test baru).

## Verifikasi

- Unit test: pemetaan progress 0 -> 0, 1 -> 1, monotonik; hanya langkah back Settings yang memakai predictive; destinasi setelah back benar untuk Settings, SettingsSection, SettingsChoice, dan Settings yang berada di atas tab.
- Di perangkat/emulator gesture nav: swipe tepi kiri mengikuti jari, halaman sebelumnya terlihat, batal kembali tanpa pop, commit pop sekali; tombol Back tetap berfungsi; dialog di atas Settings tetap ditutup lebih dulu.
- Regresi Settings: baris App Icon masih bisa digeser horizontal, scroll vertikal dan slider tetap normal.
- Build `devBenchmark` tetap menghasilkan APK dengan paket `com.dev.bitchord.benchmark`.

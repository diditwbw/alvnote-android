# alvnote-android

Klien Android (Kotlin + Jetpack Compose) untuk alvnote. Zero-knowledge E2EE, offline-first.

## Modul dan arah dependensi

    app  ->  core-data  ->  core-crypto

| Modul | Isi | Aturan |
|---|---|---|
| `core-crypto` | KDF (Argon2id + HKDF), AES-GCM, wrap/unwrap DEK, `VaultSession` | Tanpa UI, tanpa jaringan. Satu-satunya tempat kunci berada. |
| `core-data` | Room (ciphertext), repository, sinkronisasi (WorkManager), klien API, cache blob | Hanya menyimpan ciphertext + metadata minimal. |
| `app` | Compose UI, navigasi, DI, kunci aplikasi/biometrik | UI tidak pernah memegang DEK; minta lewat `VaultSession.withDek`. |

## Langkah pertama
1. Buka folder ini di Android Studio, lalu sync. Jalankan `gradle wrapper` sekali jika `gradlew` belum ada.
2. Verifikasi versi di `gradle/libs.versions.toml` (titik awal, bukan jaminan terbaru).
3. Salin `kdf-test-vectors.json` ke `core-crypto/src/androidTest/assets/`.
4. Jalankan `./gradlew :core-crypto:connectedAndroidTest` (merah dulu), implementasikan `Kdf.deriveKeys` sampai hijau.
5. Lanjut: `AesGcm`, `KeyWrap`, lalu repository dan sinkronisasi.

## Aturan keamanan proyek
- Jangan log password, kunci, atau plaintext catatan.
- Jangan simpan DEK/plaintext di SharedPreferences, file, atau Room.
- Batasi parameter KDF dari server (`KdfParams.requireWithinBounds`).
- Backup dimatikan (`allowBackup=false` + `data_extraction_rules.xml`).
- `FLAG_SECURE` aktif di `MainActivity`.
- Release: HTTPS saja; HTTP lokal hanya di `src/debug`.

## Menjalankan secara manual (CLI / Emulator)

1. **Jalankan emulator** (lihat daftar AVD dengan `D:\dev\Android\emulator\emulator.exe -list-avds`):
   ```powershell
   D:\dev\Android\emulator\emulator.exe -avd medium_phone
   ```
   Jika emulator tersangkut di status `offline` atau snapshot bermasalah, lakukan *cold boot* sekali:
   ```powershell
   D:\dev\Android\emulator\emulator.exe -avd medium_phone -no-snapshot-load
   ```
   Tunggu hingga layar home Android tampil dan `adb devices` menunjukkan status `device` (bukan `offline`).

2. **Build dan instal APK debug** dari root proyek `alvnote-android`:
   ```powershell
   .\gradlew.bat :app:installDebug
   ```

3. **Luncurkan aplikasi** di emulator:
   ```powershell
   adb -s emulator-5554 shell monkey -p com.alvnote.app -c android.intent.category.LAUNCHER 1
   ```
4. Kill Emulator
```
adb -s emulator-5554 emu kill
```

> Tutup emulator secara normal saat selesai agar *Quick Boot snapshot* tersimpan dan proses start berikutnya jauh lebih cepat.

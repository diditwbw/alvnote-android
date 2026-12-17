# Panduan Build & Deploy Android (`alvnote-android`)

Aplikasi Android memisahkan 3 *product flavor* (`local`, `dev`, `prod`) pada [app/build.gradle.kts](./app/build.gradle.kts) sehingga ketiganya dapat terpasang berdampingan di emulator maupun perangkat fisik.

| Flavor | `applicationId` | `BASE_URL` | File Konfigurasi | Keamanan Jaringan |
| :--- | :--- | :--- | :--- | :--- |
| **`local`** | `com.alvnote.app.local` | `http://10.0.2.2:8080` | [src/local/.../BackendConfig.kt](./app/src/local/kotlin/com/alvnote/app/di/BackendConfig.kt) | HTTP lokal (`10.0.2.2`, `localhost`, `127.0.0.1`) |
| **`dev`** | `com.alvnote.app.dev` | `http://172.17.42.235:8090` | [src/dev/.../BackendConfig.kt](./app/src/dev/kotlin/com/alvnote/app/di/BackendConfig.kt) | HTTP dev (`172.17.42.235`, `10.0.2.2`, `localhost`) |
| **`prod`** | `com.alvnote.app` | `https://api.alvnote.com` | [src/prod/.../BackendConfig.kt](./app/src/prod/kotlin/com/alvnote/app/di/BackendConfig.kt) | **HTTPS saja** (`cleartextTrafficPermitted="false"`) |

---

## 1. Build & Install per Lingkungan

Jalankan perintah dari folder `D:\dev\py\5.2\Antigravity\alvnote-android`:

### A. `local` (Emulator ↔ Backend Lokal Laptop `go run . server`)
```powershell
# Build APK
.\gradlew.bat :app:assembleLocalDebug

# Atau langsung instal ke emulator/HP
.\gradlew.bat :app:installLocalDebug

# Luncurkan di emulator
adb -s emulator-5554 shell monkey -p com.alvnote.app.local -c android.intent.category.LAUNCHER 1
```
Output APK: `app\build\outputs\apk\local\debug\app-local-debug.apk`

### B. `dev` (Emulator / HP ↔ Server Dev `172.17.42.235:8090`)
```powershell
# Build APK
.\gradlew.bat :app:assembleDevDebug

# Atau langsung instal ke emulator/HP
.\gradlew.bat :app:installDevDebug

# Luncurkan di emulator
adb -s emulator-5554 shell monkey -p com.alvnote.app.dev -c android.intent.category.LAUNCHER 1
```
Output APK: `app\build\outputs\apk\dev\debug\app-dev-debug.apk`

### C. `prod` (Rilis Produksi ↔ `https://api.alvnote.com`)

#### Langkah 1: Siapkan Release Keystore (cukup 1x)
```powershell
cd D:\dev\py\5.2\Antigravity\alvnote-android
keytool -genkey -v -keystore alvnote-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias alvnote
```
- Masukkan password keystore saat diminta *"Enter keystore password:"*.
- Saat diminta *"Enter key password for \<alvnote\>"*, tekan **Enter** jika ingin disamakan dengan password keystore.
- **Penting**: Simpan file `alvnote-release.jks` dan password-nya di tempat aman (di luar repo Git). Jika keystore dibuat ulang, APK lama di HP pengguna tidak bisa di-update langsung dan harus di-uninstall terlebih dahulu.

*(Jika perlu membuat ulang keystore sebelum rilis publik: hapus `alvnote-release.jks`, jalankan `keytool` lagi, lalu perbarui `keystore.properties`.)*

#### Langkah 2: Buat & Isi `keystore.properties`
```powershell
Copy-Item keystore.properties.example keystore.properties
```
Isi `keystore.properties`:
- `storeFile=alvnote-release.jks`
- `storePassword=<password keystore>`
- `keyAlias=alvnote`
- `keyPassword=<password key, samakan dengan storePassword jika tadi menekan Enter>`

*(File `*.jks` dan `keystore.properties` sudah di-ignore di `.gitignore` agar tidak ikut ter-commit ke Git.)*

#### Langkah 3: Naikkan Versi (saat rilis pembaruan)
Naikkan `versionCode` (bilangan bulat, mis. `1` → `2`) dan `versionName` (mis. `"0.1.0"` → `"0.1.1"`) di [app/build.gradle.kts](./app/build.gradle.kts) agar perangkat pengguna dapat menimpa versi sebelumnya.

#### Langkah 4: Build APK / AAB Production
```powershell
# APK Release (sudah ditandatangani jika keystore.properties ada)
.\gradlew.bat :app:assembleProdRelease

# App Bundle (.aab) untuk Google Play Store
.\gradlew.bat :app:bundleProdRelease
```
Output:
- APK: `app\build\outputs\apk\prod\release\app-prod-release.apk`
- AAB: `app\build\outputs\bundle\prodRelease\app-prod-release.aab`

#### Langkah 5: Publikasikan APK ke `notes-landing` (opsional)
```powershell
Copy-Item .\app\build\outputs\apk\prod\release\app-prod-release.apk D:\dev\py\5.2\Antigravity\notes-landing\static\downloads\alvnote-android.apk -Force
```
*(Catatan: Cloudflare Workers Static Assets membatasi **25 MiB per file**; jika APK melebihi 25 MiB, host di Cloudflare R2 / GitHub Releases lalu perbarui `downloadAndroidURL` di `notes-landing/hugo.toml`.)*

---

## 2. Verifikasi & Pengujian Sebelum Rilis
```powershell
# Unit test JVM (core-crypto + core-data)
.\gradlew.bat testDebugUnitTest

# Instrumented test di emulator (golden vector Argon2 + migrasi Room 1->2)
.\gradlew.bat :core-crypto:connectedAndroidTest :core-data:connectedAndroidTest
```

---

## 3. Catatan Rilis Production
- Pastikan **release keystore** sudah dikonfigurasi di `signingConfigs` sebelum menjalankan `assembleProdRelease` / `bundleProdRelease`.
- Pertimbangkan penambahan **StrongBox** (`BiometricVaultStore`) dan **Certificate Pinning** untuk domain `api.alvnote.com` (lihat [PENGEMBANGAN-ANDROID.md](./PENGEMBANGAN-ANDROID.md)).


---
name: cross-platform-parity
description: Menjaga hasil kripto identik di semua platform (Go, web, Tauri/Rust, Android/Kotlin) lewat golden test vectors. Gunakan saat mengubah KDF, enkripsi, format payload, atau menambah klien baru.
---

# Cross-Platform Parity

Catatan yang dibuat di satu platform harus terbuka di platform lain. Satu perbedaan satu bit saja membuat data tidak bisa dibuka. Karena itu setiap implementasi diuji dengan **vektor uji yang sama**.

## Platform dan tempat uji
| Platform | Stack | Cara uji vektor |
|---|---|---|
| Backend | Go (`internal/pkg/crypto`) | `go test ./...` (mis. `kdf_vectors_test.go`) |
| Web | Vue + hash-wasm + WebCrypto | skrip Node (mis. `test-kdf-vectors.mjs`) |
| Desktop | Rust (Tauri) | `cargo test --release` (mis. `kdf_golden_vectors`) |
| Android | Kotlin (argon2kt + javax.crypto) | instrumented test (butuh device/emulator) |

## Yang harus identik antar platform
- Normalisasi password (NFKC) sebelum KDF.
- Parameter Argon2id dan panjang output.
- Label dan urutan HKDF, serta panjang kunci hasil.
- Format ciphertext: urutan nonce, ciphertext, tag, dan encoding (hex/Base64).
- Konstruksi AAD (catatan: `note.id`; lampiran: blobId huruf kecil, UTF-8).

## Alur kerja saat kontrak berubah
1. Ubah spesifikasi dan buat/perbarui vektor uji (input tetap, output yang diharapkan).
2. Implementasikan di satu platform sampai vektor lulus.
3. Jalankan vektor yang sama di **semua** platform. Laporkan hasil per platform (lulus/gagal/belum dijalankan).
4. Platform yang belum bisa diuji (mis. Android tanpa emulator) dicatat sebagai **belum terverifikasi**, bukan dianggap lulus.
5. Perbarui changelog spec dan `ENCRYPT-NOTES.md`.

## Menambah klien baru
- Tulis vektor uji lebih dulu, baru implementasi.
- Uji lintas arah: ciphertext dari klien baru harus terbuka di Go/web, dan sebaliknya.

## Jebakan umum
- Perbedaan encoding string (UTF-8 vs UTF-16) dan normalisasi Unicode.
- Endianness atau panjang integer pada parameter.
- Library yang diam-diam memakai default berbeda (iterasi, paralelisme, panjang hash).
- Base64 standar vs URL-safe, dengan atau tanpa padding.

## Laporan
```
Vektor: <versi/identitas>
Go: lulus | Web: lulus | Tauri: lulus | Android: belum dijalankan (alasan)
```
Jangan menyatakan "kompatibel di semua platform" jika ada platform yang belum menjalankan vektor.

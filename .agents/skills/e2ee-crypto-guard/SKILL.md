---
name: e2ee-crypto-guard
description: Penjaga invariant kriptografi dan zero-knowledge di proyek catatan E2EE. Gunakan saat menyentuh kode KDF, key wrapping (DEK/KEK), recovery key, enkripsi catatan/lampiran, login, atau penyimpanan lokal.
---

# E2EE Crypto Guard

Proyek ini zero-knowledge: **server tidak pernah bisa membaca isi catatan**. Setiap perubahan yang menyentuh kripto harus lolos pemeriksaan di bawah sebelum dinyatakan selesai.

Sumber kebenaran adalah spec proyek dan `ENCRYPT-NOTES.md`. Angka di bawah mengikuti spec terakhir; jika spec berubah, ikuti spec dan sarankan user memperbarui skill ini.

## Invariant (tidak boleh dilanggar)
1. **Server tidak pernah menerima atau menyimpan**: master password, DEK/vault key mentah, master KEK, recovery key, atau plaintext catatan/lampiran. Server hanya melihat auth_key (di-hash lagi), ciphertext, dan wrapped key.
2. **DEK acak 256-bit** mengenkripsi data. DEK tidak pernah disimpan mentah di server maupun disk lokal; hanya dalam bentuk wrapped (`vault_wrapped_key` + nonce, dan versi recovery).
3. **Pemisahan kunci**: auth key dan encryption key diturunkan dengan HKDF-SHA256 dengan label berbeda. Jangan memakai satu kunci untuk dua tujuan.
4. **AES-256-GCM**: IV/nonce 12 byte acak dan unik per enkripsi. Tidak ada IV tetap atau counter yang bisa berulang.
5. **AAD wajib**: catatan memakai `note.id`; lampiran memakai blobId huruf kecil. Tanpa AAD yang cocok, dekripsi harus gagal.
6. **KDF**: Argon2id (RFC 9106), parameter dan output sesuai spec (saat ini m=64 MB, t=3, p=1, 64 byte, password dinormalisasi NFKC). Parameter disimpan per akun dan dibaca klien saat pre-login.
7. **Recovery key** berformat `JN-XXXX-...` dengan entropi 120 bit, ditampilkan sekali, tidak dikirim ke server.
8. Perubahan password atau recovery harus **me-rewrap DEK**, bukan mengenkripsi ulang semua catatan.

## Larangan
- Mencetak atau menulis ke log: password, kunci, salt, nonce beserta plaintext, token, isi catatan.
- Membuat algoritma kripto sendiri atau mengganti library standar tanpa alasan kuat.
- Membandingkan MAC/hash dengan `==` biasa. Pakai constant-time compare.
- Fallback diam-diam ke KDF/algoritma lebih lemah. Jika parameter tidak dikenal, gagal dengan error jelas.
- Menyimpan plaintext di IndexedDB, cache, atau file sementara. Data lokal dibersihkan saat logout.

## Saat mengubah kontrak kripto
- Naikkan versi (spec/skema payload) dan sediakan jalur baca untuk data lama (tolerant reader).
- Perbarui **golden test vectors** dan jalankan di semua platform (lihat skill `cross-platform-parity`).
- Catat perubahan di changelog spec.

## Format laporan
```
Invariant diperiksa: <nomor yang relevan> -> lolos/gagal
Risiko: <jika ada>
Vector/test: <yang dijalankan + hasil>
```
Jika ragu apakah suatu perubahan melemahkan keamanan, **berhenti dan tanya user**, jangan menebak.

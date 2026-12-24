# Ransa POS untuk Android

Aplikasi kasir tablet untuk Ransapos. Data dan aturan bisnis tetap di server; aplikasi memakai API `pos/native-api` (lihat `routes/native-pos.php`).

## Sebelum dipakai

1. Server harus sudah berisi API native dan migrasinya (`add_native_token_to_pos_device_user_logins`).
2. Admin membuat kode pairing di menu Perangkat POS. Kode ini diisi sekali di tablet, bersama email dan password kasir.
3. Printer Bluetooth dipasangkan dulu lewat Pengaturan Android, lalu dipilih di tombol Struk dalam aplikasi.

## Membuat APK

Butuh Android Studio (JDK 17 ke atas dan Android SDK 35).

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

| Versi | Perintah | Nama di tablet | Server |
|---|---|---|---|
| Uji | `assembleDebug` | Ransa POS (Uji) | Boleh HTTP, untuk server lokal |
| Resmi | `assembleRelease` | Ransa POS | Hanya HTTPS |

Versi resmi perlu kunci tanda tangan di `keystore.properties` (tidak ikut ke git). Simpan kunci itu baik-baik: tanpa kunci yang sama, aplikasi di tablet tidak bisa diperbarui dan harus dipasang ulang.

Naikkan `versionCode` di `app/build.gradle.kts` setiap merilis versi baru.

## Yang sengaja tidak ada

- Open bill, cetak dapur, dan checklist pesanan: belum ada di Ransapos.
- Diskon bebas per item: diskon hanya lewat promo atau voucher.
- Ubah modal awal: terkunci mengikuti modal yang disisakan shift sebelumnya, kecuali pengguna berizin.

# Ganxie POS untuk Android

Aplikasi kasir tablet untuk Ransapos. Data dan aturan bisnis tetap di server; aplikasi memakai API `pos/native-api` (lihat `routes/native-pos.php`).

## Sebelum dipakai

1. Server harus sudah berisi API native dan migrasinya (`add_native_token_to_pos_device_user_logins`).
2. Kalau "Kontrol Fitur Perangkat" di menu Perangkat POS aktif, admin membuat kode pairing di sana. Kode ini diisi sekali di tablet, bersama email dan password kasir. Kalau nonaktif, kasir cukup login dengan email dan password.
3. Printer Bluetooth dipasangkan dulu lewat Pengaturan Android, lalu dipilih di tombol Struk dalam aplikasi.

## Membuat APK

Butuh Android Studio (JDK 17 ke atas dan Android SDK 35).

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

| Versi | Perintah | Nama di tablet | Server |
|---|---|---|---|
| Uji | `assembleDebug` | Ganxie POS (Uji) | Boleh HTTP, untuk server lokal |
| Resmi | `assembleRelease` | Ganxie POS | Hanya HTTPS |

Versi resmi perlu kunci tanda tangan di `keystore.properties` (tidak ikut ke git). Simpan kunci itu baik-baik: tanpa kunci yang sama, aplikasi di tablet tidak bisa diperbarui dan harus dipasang ulang.

## Membagikan versi baru ke tablet

APK dibagikan dari server sendiri. Pasang pertama kali lewat `https://ransapos.web.id/pos/apk` (tautannya juga ada di halaman login dan menu Perangkat POS). Setelah itu aplikasi mengecek versi baru saat dibuka dan setiap 30 menit, lalu menawarkan pembaruan. Tawaran ditahan selama ada pesanan, cetakan, atau tutup shift.

1. Naikkan `versionCode` dan `versionName` di `app/build.gradle.kts`.
2. Tulis perubahannya untuk kasir di `release-notes.txt`.
3. Jalankan `.\gradlew.bat :app:publishRelease`. Hasilnya `ransa-pos.apk` dan `version.json` di `resources/android`.
4. Commit kedua berkas itu, push, lalu `git pull` di server.

Tablet hanya menerima APK yang sidik jarinya sama dengan `version.json` dan ditandatangani kunci yang sama. Versi uji tidak pernah diperbarui dari rilis resmi.

## Yang sengaja tidak ada

- Open bill, cetak dapur, dan checklist pesanan: belum ada di Ransapos.
- Diskon bebas per item: diskon hanya lewat promo atau voucher.
- Ubah modal awal: terkunci mengikuti modal yang disisakan shift sebelumnya, kecuali pengguna berizin.

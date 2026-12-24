package id.ransapos.pos

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Kegagalan yang pesannya aman ditampilkan ke kasir. */
class UpdateException(message: String) : Exception(message)

object ApkUpdater {
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Unduh, cocokkan sidik jari, lalu serahkan ke pemasang Android. Dipanggil dari thread jaringan. */
    fun downloadAndInstall(
        context: Context,
        serverUrl: String,
        release: AppRelease,
        isCancelled: () -> Boolean,
        onProgress: (Int) -> Unit
    ) {
        val installer = context.packageManager.packageInstaller
        // Sisa unduhan yang terputus (misalnya aplikasi ditutup paksa) memakan memori tablet.
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }

        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(release.size)
        }
        val sessionId = installer.createSession(params)
        var committed = false
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("ransa-pos.apk", 0, release.size).use { out ->
                    download(serverUrl.trimEnd('/') + release.downloadPath, release, out, isCancelled, onProgress)
                    session.fsync(out)
                }
                if (isCancelled()) throw UpdateException("Pembaruan dibatalkan.")
                session.commit(statusIntent(context, sessionId).intentSender)
                committed = true
            }
        } catch (e: IOException) {
            throw UpdateException("Unduhan terputus. Periksa internet dan sisa memori tablet, lalu coba lagi.")
        } finally {
            if (!committed) runCatching { installer.abandonSession(sessionId) }
        }
    }

    private fun download(
        url: String,
        release: AppRelease,
        out: OutputStream,
        isCancelled: () -> Boolean,
        onProgress: (Int) -> Unit
    ) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "RansaPOS-Android/${BuildConfig.VERSION_NAME}")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw UpdateException("Server belum bisa mengirim pembaruan (HTTP ${conn.responseCode}).")
            }
            conn.inputStream.use { copyVerified(it, out, release, isCancelled, onProgress) }
        } finally {
            conn.disconnect()
        }
    }

    /** Menyalin sambil menghitung sidik jari; gagal bila isinya bukan persis berkas yang diumumkan server. */
    fun copyVerified(
        input: InputStream,
        out: OutputStream,
        release: AppRelease,
        isCancelled: () -> Boolean = { false },
        onProgress: (Int) -> Unit = {}
    ) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        var lastPercent = -1
        while (true) {
            if (isCancelled()) throw UpdateException("Pembaruan dibatalkan.")
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > release.size) break
            out.write(buffer, 0, read)
            digest.update(buffer, 0, read)
            val percent = (total * 100 / release.size).toInt()
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(percent)
            }
        }
        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
        if (total != release.size || sha256 != release.sha256) {
            throw UpdateException("Berkas pembaruan tidak utuh. Coba lagi beberapa saat.")
        }
    }

    private fun statusIntent(context: Context, sessionId: Int): PendingIntent {
        // Pemasang Android mengisi hasilnya ke intent ini, jadi harus mutable.
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(
            context,
            sessionId,
            Intent(context, ApkInstallReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or mutable
        )
    }
}

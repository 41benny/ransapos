package id.ransapos.pos

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast

/** Menerima hasil dari pemasang Android dan menampilkan layar konfirmasinya. */
class ApkInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val message = when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                // CLEAR_TASK: konfirmasi lama yang ditinggal kasir jangan muncul lagi, sesinya sudah mati.
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                return
            }
            PackageInstaller.STATUS_SUCCESS -> "Ganxie POS berhasil diperbarui. Silakan buka kembali."
            PackageInstaller.STATUS_FAILURE_ABORTED -> return
            PackageInstaller.STATUS_FAILURE_STORAGE -> "Memori tablet penuh. Kosongkan sebagian, lalu coba lagi."
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "Pemasangan diblokir oleh pengaturan tablet."
            else -> "Pembaruan gagal dipasang. Hubungi admin."
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}

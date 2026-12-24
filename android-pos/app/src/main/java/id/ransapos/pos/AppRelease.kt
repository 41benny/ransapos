package id.ransapos.pos

import org.json.JSONObject
import java.util.Locale

/** Versi APK yang sedang dibagikan server (`/app-version`). */
data class AppRelease(
    val versionCode: Int,
    val versionName: String,
    val applicationId: String,
    val downloadPath: String,
    val sha256: String,
    val size: Long,
    val notes: String
) {
    /** Versi uji dan versi resmi adalah aplikasi berbeda, jadi tidak saling memperbarui. */
    fun isUpdateFor(installedApplicationId: String, installedVersionCode: Int): Boolean =
        applicationId == installedApplicationId && versionCode > installedVersionCode

    val sizeLabel: String get() = String.format(Locale("id", "ID"), "%.1f MB", size / 1048576.0)

    companion object {
        private val SHA256 = Regex("[0-9a-f]{64}")

        /** Null bila server belum punya rilis atau datanya tidak lengkap. */
        fun parse(data: JSONObject?): AppRelease? {
            val json = data?.optJSONObject("release") ?: return null
            val release = AppRelease(
                versionCode = json.optInt("version_code"),
                versionName = json.optString("version_name"),
                applicationId = json.optString("application_id"),
                downloadPath = json.optString("download_path"),
                sha256 = json.optString("sha256"),
                size = json.optLong("size"),
                notes = json.optString("notes").trim()
            )
            val pathIsLocal = release.downloadPath.startsWith("/") && !release.downloadPath.startsWith("//")
            return release.takeIf { it.versionCode > 0 && it.size > 0 && pathIsLocal && SHA256.matches(it.sha256) }
        }
    }
}

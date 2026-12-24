package id.ransapos.pos

import android.content.Context

data class SavedPrinter(val name: String, val address: String)

class PrinterStorage(context: Context) {
    private val prefs = context.getSharedPreferences("ransapos", Context.MODE_PRIVATE)

    fun getPrinter(role: String): SavedPrinter? {
        val address = prefs.getString("${role}_address", null) ?: return null
        val name = prefs.getString("${role}_name", null) ?: address
        return SavedPrinter(name, address)
    }

    fun savePrinter(role: String, name: String, address: String) {
        prefs.edit().putString("${role}_name", name).putString("${role}_address", address).apply()
    }

    fun clearPrinter(role: String) {
        prefs.edit().remove("${role}_name").remove("${role}_address").apply()
    }

    fun saveLastStatus(status: String) {
        prefs.edit().putString("last_status", status).apply()
    }

    fun getLastStatus(): String? = prefs.getString("last_status", null)

    fun getServerUrl(): String {
        return PosConfig.normalizeServerUrl(prefs.getString("server_url", null))
    }

    fun saveServerUrl(url: String) {
        prefs.edit().putString("server_url", PosConfig.normalizeServerUrl(url)).apply()
    }

    fun resetServerUrl() {
        prefs.edit().remove("server_url").apply()
    }

    fun getAuthToken(): String? = prefs.getString("auth_token", null)

    fun saveAuthToken(token: String?) {
        val editor = prefs.edit()
        if (token.isNullOrBlank()) editor.remove("auth_token") else editor.putString("auth_token", token)
        editor.apply()
    }

    fun getDeviceToken(): String? = prefs.getString("device_token", null)

    fun saveDeviceToken(token: String?) {
        val editor = prefs.edit()
        if (token.isNullOrBlank()) editor.remove("device_token") else editor.putString("device_token", token)
        editor.apply()
    }
}

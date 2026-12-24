package id.ransapos.pos

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

class AppReleaseTest {
    private val apk = ByteArray(200_000) { (it % 251).toByte() }

    private fun json(vararg changes: Pair<String, Any>) = JSONObject().put("release", JSONObject()
        .put("version_code", 3)
        .put("version_name", "1.2.0")
        .put("application_id", "id.ransapos.pos")
        .put("download_path", "/pos/apk")
        .put("sha256", MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) })
        .put("size", apk.size)
        .put("notes", "Perbaikan")
        .apply { changes.forEach { (key, value) -> put(key, value) } })

    @Test
    fun `only a newer build of the same app is an update`() {
        val release = AppRelease.parse(json())!!
        assertTrue(release.isUpdateFor("id.ransapos.pos", 2))
        assertFalse(release.isUpdateFor("id.ransapos.pos", 3))
        assertFalse(release.isUpdateFor("id.ransapos.pos", 4))
        assertFalse(release.isUpdateFor("id.ransapos.pos.uji", 2))
    }

    @Test
    fun `missing or incomplete release data is ignored`() {
        assertNull(AppRelease.parse(null))
        assertNull(AppRelease.parse(JSONObject().put("release", JSONObject.NULL)))
        assertNull(AppRelease.parse(json("version_code" to 0)))
        assertNull(AppRelease.parse(json("sha256" to "")))
        assertNull(AppRelease.parse(json("size" to 0)))
        assertNull(AppRelease.parse(json("download_path" to "https://lain.example/pos.apk")))
        assertNull(AppRelease.parse(json("download_path" to "//lain.example/pos.apk")))
        assertNotNull(AppRelease.parse(json()))
    }

    @Test
    fun `download is accepted only when it is exactly the announced file`() {
        val release = AppRelease.parse(json())!!
        val out = ByteArrayOutputStream()
        var last = 0
        ApkUpdater.copyVerified(apk.inputStream(), out, release) { last = it }
        assertArrayEquals(apk, out.toByteArray())
        assertEquals(100, last)

        val altered = apk.copyOf().also { it[1000] = 0x55 }
        for (bad in listOf(altered, apk.copyOf(1000), apk + 1, ByteArray(0))) {
            assertThrows(UpdateException::class.java) {
                ApkUpdater.copyVerified(bad.inputStream(), ByteArrayOutputStream(), release)
            }
        }
        assertThrows(UpdateException::class.java) {
            ApkUpdater.copyVerified(apk.inputStream(), ByteArrayOutputStream(), release, isCancelled = { true })
        }
    }
}

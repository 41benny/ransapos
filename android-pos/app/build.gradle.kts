import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "id.ransapos.pos"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.ransapos.pos"
        minSdk = 23
        targetSdk = 35
        versionCode = 4
        versionName = "1.1.2"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    signingConfigs {
        create("release") {
            if (keystorePropertiesFile.exists()) {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            // Bisa terpasang berdampingan dengan versi resmi.
            applicationIdSuffix = ".uji"
            versionNameSuffix = "-uji"
        }
        getByName("release") {
            isMinifyEnabled = false
            isDebuggable = false
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("io.coil-kt:coil-compose:2.7.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    // org.json bawaan Android hanya kerangka kosong di unit test.
    testImplementation("org.json:json:20240303")
}

/** Menaruh APK resmi beserta info versinya di folder yang dibagikan server (lihat App\Support\AndroidRelease). */
tasks.register("publishRelease") {
    group = "distribution"
    description = "Bangun APK resmi dan siapkan untuk diunduh dari server."
    dependsOn("testReleaseUnitTest", "assembleRelease")

    val apk = layout.buildDirectory.file("outputs/apk/release/app-release.apk")
    val target = rootProject.file("../resources/android")
    val notes = rootProject.file("release-notes.txt")
    val code = android.defaultConfig.versionCode!!
    val name = android.defaultConfig.versionName!!
    val appId = android.defaultConfig.applicationId!!
    val signed = keystorePropertiesFile.exists()
    doLast {
        check(signed) { "keystore.properties tidak ada: APK tanpa kunci resmi tidak bisa memperbarui tablet." }
        val bytes = apk.get().asFile.readBytes()
        val sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

        val info = File(target, "version.json")
        if (info.exists()) {
            val old = JsonSlurper().parse(info) as Map<*, *>
            check(code > old["version_code"] as Int || sha256 == old["sha256"]) {
                "Versi ${old["version_code"]} sudah dirilis. Naikkan versionCode dan versionName dulu."
            }
        }

        target.mkdirs()
        File(target, "ransa-pos.apk").writeBytes(bytes)
        info.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(linkedMapOf(
            "version_code" to code,
            "version_name" to name,
            "application_id" to appId,
            "sha256" to sha256,
            "size" to bytes.size,
            "notes" to notes.readText().trim(),
        ))) + "\n")
        println("Rilis $name ($code) siap di ${target.canonicalPath}")
    }
}

import java.util.Base64
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/**
 * Configuration of this instance: caroule.properties at the repository root, written by `node tools/setup.ts` and not
 * committed (each instance has its own server and Google project).
 */
val carouleProperties = Properties().apply {
    providers.fileContents(layout.projectDirectory.file("../../caroule.properties")).asText.orNull?.let { load(it.reader()) }
}

/** The Gradle property [gradleName] (`-P…`) if given, otherwise [key] of caroule.properties; null if neither, or empty. */
fun carouleProperty(gradleName: String, key: String): String? =
    (providers.gradleProperty(gradleName).orNull ?: carouleProperties.getProperty(key))?.takeIf { it.isNotBlank() }

fun quoted(value: String) = "\"$value\""

/**
 * Release signing key (US18), created by `node tools/setup.ts`: caroule.properties holds its keystore in base64,
 * written here to a file of the build directory for the signing.
 */
val releaseKeystore = carouleProperty("androidKeystoreBase64", "android.keystoreBase64")?.let { keystoreBase64 ->
    layout.buildDirectory.file("release-signing/caroule.p12").get().asFile.apply {
        parentFile.mkdirs()
        writeBytes(Base64.getMimeDecoder().decode(keystoreBase64))
    }
}

android {
    namespace = "app.caroule"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.caroule"
        minSdk = 29
        targetSdk = 37
        // Given by each deployment (tools/deploy.ts, US19): a number that always increases, and the date and commit.
        versionCode = providers.gradleProperty("versionCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("versionName").getOrElse("dev")

        // Client ID of the "Web" OAuth client of the Google Cloud project (docs/setup/google-cloud.md): Google gives
        // the app an ID token meant for the server (US14). Empty without caroule.properties: signing in then fails.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", quoted(carouleProperty("googleWebClientId", "google.webClientId") ?: ""))
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = carouleProperty("androidKeystorePassword", "android.keystorePassword")
                keyAlias = "caroule"
                keyPassword = storePassword
            }
        }
    }

    // The server the app talks to, fixed at build time (`-PserverUrl=https://…` replaces it).
    buildTypes {
        debug {
            // The local dev server, reached from the emulator through `adb reverse` (tools/emulator.sh).
            buildConfigField("String", "SERVER_URL", quoted(providers.gradleProperty("serverUrl").getOrElse("http://localhost:8787")))
            // -Pminify: shrunk like the release, to be served by the local server, which refuses files over 25 MiB
            // as Cloudflare does (tools/publish-local-app.ts). Off by default: faster builds, easier debugging.
            if (providers.gradleProperty("minify").isPresent) {
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            }
        }
        release {
            // Shrinks the APK (code and resources) under the 25 MiB a Cloudflare static file may weigh.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Always the same key: an APK signed with another one cannot update the installed app.
            signingConfig = signingConfigs.findByName("release")
            // The deployed server of this instance.
            buildConfigField("String", "SERVER_URL", quoted(carouleProperty("serverUrl", "server.url") ?: ""))
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // Robolectric tests (adapters, service, Compose screens) need the app resources.
        unitTests.isIncludeAndroidResources = true
        // Robolectric loads a native library; allow it explicitly (silences a JDK warning).
        unitTests.all { it.jvmArgs("--enable-native-access=ALL-UNNAMED") }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    implementation(libs.play.services.location)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
}

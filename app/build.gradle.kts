import java.util.Properties
import java.net.NetworkInterface
import java.net.Inet4Address

fun getLocalHostIp(): String {
    try {
        val virtualRegex = Regex("wsl|veth|docker|hyper-v|virtual|vmnet|npcap|vpn|tailscale|loopback|pseudo", RegexOption.IGNORE_CASE)
        val candidates = mutableListOf<Triple<String, String, Boolean>>() // name, ip, isVirtual

        val interfaces = NetworkInterface.getNetworkInterfaces()
        while (interfaces.hasMoreElements()) {
            val netInterface = interfaces.nextElement()
            if (netInterface.isLoopback || !netInterface.isUp) continue
            val name = netInterface.name ?: ""
            val displayName = netInterface.displayName ?: ""
            val isVirtual = virtualRegex.containsMatchIn(name) || virtualRegex.containsMatchIn(displayName)

            val addresses = netInterface.inetAddresses
            while (addresses.hasMoreElements()) {
                val addr = addresses.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    candidates.add(Triple(name, addr.hostAddress, isVirtual))
                }
            }
        }

        // 1. Physical interface with 192.168.x.x
        candidates.firstOrNull { !it.third && it.second.startsWith("192.168.") }?.let { return it.second }
        // 2. Physical interface with 10.x.x.x
        candidates.firstOrNull { !it.third && it.second.startsWith("10.") }?.let { return it.second }
        // 3. Any 192.168.x.x interface
        candidates.firstOrNull { it.second.startsWith("192.168.") }?.let { return it.second }
        // 4. Any physical interface non-172
        candidates.firstOrNull { !it.third && !it.second.startsWith("172.") }?.let { return it.second }
        // 5. Any physical interface
        candidates.firstOrNull { !it.third }?.let { return it.second }
        // 6. Fallback first candidate
        candidates.firstOrNull()?.let { return it.second }
    } catch (_: Exception) {}
    return "10.0.2.2"
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}
val configuredBaseUrl = localProperties.getProperty("BASE_URL")?.trim()
val baseUrlFromLocalProps = when {
    configuredBaseUrl.isNullOrEmpty() || configuredBaseUrl.equals("AUTO", ignoreCase = true) -> {
        "http://${getLocalHostIp()}:8000"
    }
    else -> configuredBaseUrl
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.hushroom.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.hushroom.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "DEFAULT_BASE_URL", "\"$baseUrlFromLocalProps\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)

    // Networking & Real-time Sockets
    implementation(libs.socket.io.client)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.gson)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.zxing.core)

    // Local Storage (Room) & Background Work (WorkManager)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)

    // Real-Time Audio Calling (LiveKit SFU & Media)
    implementation(libs.livekit.android)
    implementation(libs.androidx.media)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

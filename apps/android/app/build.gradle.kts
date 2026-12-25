import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

/**
 * Kunci rilis tidak pernah masuk repo ini (repo publik). Dibaca dari
 * `keystore.properties` di mesin sendiri, atau dari variabel lingkungan di CI.
 */
val kunci = Properties().apply {
    val berkas = rootProject.file("keystore.properties")
    if (berkas.exists()) berkas.inputStream().use { load(it) }
}

fun kunci(nama: String, env: String): String? =
    kunci.getProperty(nama) ?: providers.environmentVariable(env).orNull

val berkasKunci = kunci("storeFile", "PM_KEYSTORE_FILE")

/** ID contoh resmi Google: selalu mengirim iklan percobaan, aman diketuk. */
val iklanContohApp = "ca-app-pub-3940256099942544~3347511713"
val iklanContohBanner = "ca-app-pub-3940256099942544/9214589741"

/** Izin privasi (UMP) membaca ID aplikasi dari manifest, SDK iklannya dari kode. */
fun com.android.build.api.dsl.VariantDimension.iklan(app: String, banner: String) {
    manifestPlaceholders["admobApp"] = app
    buildConfigField("String", "ADMOB_APP", "\"$app\"")
    buildConfigField("String", "ADMOB_BANNER", "\"$banner\"")
}

android {
    namespace = "com.pixelmatrix.game"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.pixelmatrix.game"
        minSdk = 24
        targetSdk = 36
        versionCode = providers.gradleProperty("pmVersionCode").get().toInt()
        versionName = providers.gradleProperty("pmVersionName").get()
        buildConfigField("String", "AKUN", "\"${providers.gradleProperty("pmAkun").get()}\"")
        buildConfigField("String", "SERVER", "\"${providers.gradleProperty("pmServer").get()}\"")
        iklan(iklanContohApp, iklanContohBanner)
        // Toko bohongan: tombol beli langsung berhasil dan tidak ada uang yang
        // berpindah. Hanya untuk versi yang tidak dipasang dari Play Store.
        buildConfigField("boolean", "TOKO_UJI", "true")
    }

    androidResources {
        localeFilters += listOf("en", "in")
    }

    signingConfigs {
        if (berkasKunci != null) {
            create("rilis") {
                storeFile = rootProject.file(berkasKunci)
                storePassword = kunci("storePassword", "PM_KEYSTORE_PASSWORD")
                keyAlias = kunci("keyAlias", "PM_KEY_ALIAS")
                keyPassword = kunci("keyPassword", "PM_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            iklan(providers.gradleProperty("pmAdmobApp").get(), providers.gradleProperty("pmAdmobBanner").get())
            buildConfigField("boolean", "TOKO_UJI", "false")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("rilis")
        }
        /**
         * Untuk dicoba di HP sendiri: sama persis dengan rilis (R8 menyala), tapi
         * ditandatangani kunci debug dan namanya beda, jadi bisa terpasang
         * berdampingan dengan versi Play Store.
         */
        create("uji") {
            initWith(getByName("release"))
            iklan(iklanContohApp, iklanContohBanner)
            buildConfigField("boolean", "TOKO_UJI", "true")
            applicationIdSuffix = ".uji"
            versionNameSuffix = "-uji"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    if (providers.gradleProperty("pmAdmobApp").get().isEmpty()) {
        sourceSets.getByName("release").manifest.srcFile("src/tanpaIklan/AndroidManifest.xml")
    }

    // Bahasa bisa diganti dari dalam aplikasi, jadi dua-duanya harus selalu ikut
    // terpasang. Bawaannya Play hanya mengirim bahasa yang dipakai HP.
    bundle {
        language { enableSplit = false }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2g"
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                for (nama in listOf("pm.server", "pm.toko", "pm.tulis", "pm.akun", "pm.contoh", "pm.foto", "robolectric.dependency.repo.url", "robolectric.dependency.repo.id")) {
                    providers.systemProperty(nama).orNull?.let { nilai -> it.systemProperty(nama, nilai) }
                }
            }
        }
    }

    packaging {
        resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin", "kotlin/**", "META-INF/*.version")
    }

    // Daftar dependensi terenkripsi di dalam APK tidak dibutuhkan pemain.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = true
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi", "PluralsCandidate", "UseKtx", "UnusedTranslation", "ReportShortcutUsage", "UnsupportedChromeOsHardware")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":engine"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.activity.compose)
    implementation(libs.exifinterface)
    implementation(libs.core.ktx)
    implementation(libs.core.splash)
    implementation(libs.lifecycle.compose)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.billing)
    implementation(libs.iklan)
    implementation(libs.ump)

    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.test.ext)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.test.junit4)
    debugImplementation(libs.compose.test.manifest)
}

import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val requestedAbis = (findProperty("meloberry.abis") as String?)
    ?.split(',')
    ?.map { it.trim() }
    ?.filter { it.isNotEmpty() && !it.equals("all", ignoreCase = true) }
    .orEmpty()

val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) {
        file.inputStream().use { load(it) }
    }
}

fun signingProp(propKey: String, envKey: String): String? =
    keystoreProperties.getProperty(propKey)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }

val releaseStoreFilePath = signingProp("storeFile", "MELOBERRY_KEYSTORE_FILE")
    ?: System.getenv("MELOBERRY_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
val releaseStorePassword = signingProp("storePassword", "MELOBERRY_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingProp("keyAlias", "MELOBERRY_KEY_ALIAS")
val releaseKeyPassword = signingProp("keyPassword", "MELOBERRY_KEY_PASSWORD")
val releaseStoreFile = releaseStoreFilePath?.let { path ->
    val candidate = file(path)
    if (candidate.isFile) candidate else rootProject.file(path).takeIf { it.isFile }
}
val hasReleaseSigning = releaseStoreFile != null &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "com.meloberry.android"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.meloberry.android"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "0.1.5"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        if (requestedAbis.isNotEmpty()) {
            ndk {
                abiFilters += requestedAbis
            }
        }
    }

    sourceSets {
        getByName("main") {
            jniLibs.directories.add(
                rootProject.layout.projectDirectory.dir("artifacts/native/jniLibs").asFile.relativeTo(projectDir).path
            )
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    flavorDimensions += "distribution"

    productFlavors {
        create("direct") {
            dimension = "distribution"
            buildConfigField("String", "DISTRIBUTION_CHANNEL", "\"direct\"")
            buildConfigField("boolean", "IS_PLAY_BUILD", "false")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("String", "DISTRIBUTION_CHANNEL", "\"play\"")
            buildConfigField("boolean", "IS_PLAY_BUILD", "true")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/DEPENDENCIES",
                "org/fusesource/jansi/internal/native/**"
            )
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        allWarningsAsErrors.set(true)
    }
}

androidComponents {
    onVariants { variant ->
        variant.packaging.jniLibs.useLegacyPackaging.set(false)
    }
}

afterEvaluate {
    val packagesDir = rootProject.layout.projectDirectory.dir("artifacts/packages").asFile
    val verName = android.defaultConfig.versionName ?: "0.0.0"
    val verCode = android.defaultConfig.versionCode ?: 1
    val buildDirFile = layout.buildDirectory.get().asFile
    val taskRegex = Regex("^(assemble|bundle)(Direct|Play)(Debug|Release)$")

    tasks.configureEach {
        val match = taskRegex.matchEntire(name) ?: return@configureEach
        val kind = match.groupValues[1]
        val flavor = match.groupValues[2].lowercase()
        val variant = match.groupValues[3].lowercase()
        val variantCap = match.groupValues[3]

        doLast {
            if (!packagesDir.exists()) {
                packagesDir.mkdirs()
            }
            if (kind == "assemble") {
                val apkDir = buildDirFile.resolve("outputs/apk/$flavor/$variant")
                val apk = apkDir.listFiles()
                    ?.filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }
                    ?.sortedBy { it.name.contains("unsigned", ignoreCase = true) }
                    ?.firstOrNull()
                if (apk != null) {
                    val isUnsigned = apk.name.contains("unsigned", ignoreCase = true)
                    val suffix = if (isUnsigned) "$flavor-$variant-unsigned" else "$flavor-$variant"
                    val dest = packagesDir.resolve("Meloberry-Android-v$verName-c$verCode-$suffix.apk")
                    apk.copyTo(dest, overwrite = true)
                }
            } else {
                val bundleDir = buildDirFile.resolve("outputs/bundle/$flavor$variantCap")
                val aab = bundleDir.listFiles()
                    ?.firstOrNull { it.isFile && it.extension.equals("aab", ignoreCase = true) }
                if (aab != null) {
                    val dest = packagesDir.resolve("Meloberry-Android-v$verName-c$verCode-$flavor-$variant.aab")
                    aab.copyTo(dest, overwrite = true)
                }
            }
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.adaptive)
    implementation(libs.compose.material3.adaptive.nav)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.svg)
    implementation(libs.commonmark)
    implementation(libs.camerax.core)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
}

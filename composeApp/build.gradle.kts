import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

/** App version for the APK and desktop installers; CI passes the tag (v1.2.3 → 1.2.3) with -PappVersion. */
val appVersion = (findProperty("appVersion") as String?)?.removePrefix("v") ?: "1.7.1"

/** JavaCPP platform of the machine building the desktop app (installers are built on each OS). */
val nativePlatform: String = run {
    val os = System.getProperty("os.name").lowercase()
    val arm = System.getProperty("os.arch") == "aarch64"
    when {
        "win" in os -> "windows-x86_64"
        "mac" in os -> if (arm) "macosx-arm64" else "macosx-x86_64"
        else -> if (arm) "linux-arm64" else "linux-x86_64"
    }
}

kotlin {
    // jvmSharedMain: code for both JVM platforms (Android and desktop), e.g. HTTP downloads for updates.
    applyDefaultHierarchyTemplate {
        common {
            group("jvmShared") {
                withAndroidTarget()
                withJvm()
            }
        }
    }

    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val desktopMain by getting
        val desktopTest by getting

        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.kotlinx.coroutines.android)
            // Google's code scanner is added per build below (github, play); F-Droid uses an open-source one.
            // The code scanner pulls in androidx.fragment 1.0.0, which Play flags as outdated; force a current one.
            implementation(libs.androidx.fragment)
            // Draws the QR code that shares a controller layout.
            implementation(libs.zxing.core)
            implementation(libs.concentus)
        }
        // Halo fonts (OFL, see src/commonFonts/fonts/licenses): classpath resources on desktop, assets on Android.
        desktopMain.resources.srcDir("src/commonFonts")
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.zxing.core)
            implementation(libs.jna)
            implementation(libs.concentus)
            // Phone screen: H.264 decoding. Only this OS's native libraries are bundled.
            implementation(libs.ffmpeg)
            implementation("org.bytedeco:ffmpeg:${libs.versions.ffmpeg.get()}:$nativePlatform")
            implementation(libs.javacpp)
            implementation("org.bytedeco:javacpp:${libs.versions.javacpp.get()}:$nativePlatform")
        }
        desktopTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

compose.resources {
    packageOfResClass = "app.phoneinput.generated.resources"
}

android {
    namespace = "app.phoneinput"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "app.phoneinput"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = appVersion.split('.').fold(0) { code, part -> code * 100 + part.toInt() }
        versionName = appVersion
    }
    buildFeatures {
        buildConfig = true
    }
    // The in-app language picker can switch to a language the phone isn't set to, so the Play bundle
    // must ship every translation instead of splitting them by the phone's language.
    bundle {
        language {
            enableSplit = false
        }
    }
    // Two Android builds from the same code: "github" is the APK on GitHub Releases (updates itself
    // from there), "play" is the bundle for Google Play (Play delivers updates; no self-updater and no
    // REQUEST_INSTALL_PACKAGES, which Play doesn't allow). Same package name: Play re-signs its build
    // with Google's key, so the two can't replace each other.
    flavorDimensions += "store"
    productFlavors {
        create("github") {
            dimension = "store"
            buildConfigField("boolean", "SELF_UPDATE", "true")
            buildConfigField("String", "STORE", "\"github\"")
        }
        create("play") {
            dimension = "store"
            buildConfigField("boolean", "SELF_UPDATE", "false")
            buildConfigField("String", "STORE", "\"play\"")
        }
        // F-Droid: built from source by F-Droid, which delivers updates. No Google Play services (QR codes
        // are read with zxing-android-embedded, which needs the camera permission) and no self-updater.
        create("fdroid") {
            dimension = "store"
            buildConfigField("boolean", "SELF_UPDATE", "false")
            buildConfigField("String", "STORE", "\"fdroid\"")
        }
    }
    sourceSets.getByName("main").assets.srcDir("src/commonFonts")
    // Removes the updater's permission and receivers from the Play build's merged manifest.
    sourceSets.getByName("play").manifest.srcFile("src/androidPlay/AndroidManifest.xml")
    sourceSets.getByName("fdroid").manifest.srcFile("src/androidFdroid/AndroidManifest.xml")
    sourceSets.getByName("github").manifest.srcFile("src/androidGithub/AndroidManifest.xml")
    // Release signing comes from the environment (CI secrets); without it the release APK is unsigned.
    val keystore = System.getenv("ANDROID_KEYSTORE_PATH")?.let(::file)?.takeIf { it.exists() }
    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = keystore
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        getByName("release") {
            // R8: shrinks and obfuscates the release APK/bundle (Play flags 0% obfuscation). Keep rules: proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

tasks.withType<Test>().configureEach {
    systemProperty("phoneinput.log", "console")
}

compose.desktop {
    application {
        mainClass = "app.phoneinput.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Rpm)
            packageName = "PhoneInput"
            windows {
                // Fixed so each new MSI replaces the installed version (the value v1.0.0 shipped with).
                upgradeUuid = "2CCCE26B-1393-384B-94A2-49ED8BCB690A"
                // Start Menu entry and desktop shortcut; the .exe is jpackage's wrapper around the same MSI.
                menu = true
                menuGroup = "PhoneInput"
                shortcut = true
                // Shell icon for the .exe, shortcuts and Add/Remove Programs (the window/tray icon is drawn in code).
                iconFile.set(project.file("packaging/icon.ico"))
            }
            packageVersion = appVersion
            description = "Use your phone as a microphone"
            vendor = "Dr-At0mic"
            licenseFile.set(rootProject.file("LICENSE"))
            linux {
                packageName = "phoneinput"
                appCategory = "sound"
                menuGroup = "AudioVideo;Audio;"
                debMaintainer = "92196795+Dr-At0mic@users.noreply.github.com"
                rpmLicenseType = "GPL-3.0-only"
                iconFile.set(project.file("packaging/icon.png"))
            }
        }
    }
}

// Google's code scanner (QrScanner.kt), shared by the GitHub and Play builds; F-Droid has its own in src/androidFdroid.
kotlin.sourceSets.matching { it.name == "androidGithub" || it.name == "androidPlay" }.configureEach {
    kotlin.srcDir("src/androidGms/kotlin")
}

dependencies {
    "githubImplementation"(libs.gms.code.scanner)
    "playImplementation"(libs.gms.code.scanner)
    "fdroidImplementation"(libs.zxing.android.embedded)
}

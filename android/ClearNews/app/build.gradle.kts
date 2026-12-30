import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// The upload key for Google Play. Not in the repo: without it the release build is unsigned.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}

android {
    namespace = "com.omspark.clearnews"
    // Android 17's December update (37.2): Compose 1.13 needs 37.1 or later. The target stays 37.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.omspark.clearnews"
        manifestPlaceholders["appLabel"] = "@string/app_name"
        manifestPlaceholders["countUse"] = "true"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "2.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Installs next to the store copy instead of replacing it.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["appLabel"] = "ClearNews (test)"
            // Tests are not readers.
            manifestPlaceholders["countUse"] = "false"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (keystorePropertiesFile.exists()) signingConfigs.getByName("release") else null
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    // The made-up stories and the fake server, shared by the tests on the Mac and on the emulator.
    sourceSets {
        getByName("test").kotlin.directories.add("src/sharedTest/java")
        getByName("androidTest").kotlin.directories.add("src/sharedTest/java")
    }

    testOptions {
        // ./gradlew testDebugUnitTest -Plive=true also reads every tab from production (LiveTest).
        unitTests.all { it.systemProperty("live", providers.gradleProperty("live").getOrElse("")) }
    }
}

// Firebase's values, from the file its console gives (app/google-services.json, not in this public repo). Its Gradle
// plugin would write the same four strings. Without the file the app builds and runs, and offers no alerts.
val firebaseFile = layout.projectDirectory.file("google-services.json").asFile
androidComponents {
    onVariants { variant ->
        if (!firebaseFile.exists()) return@onVariants
        val config = groovy.json.JsonSlurper().parse(firebaseFile) as Map<*, *>
        val project = config["project_info"] as Map<*, *>
        val client = (config["client"] as List<*>).map { it as Map<*, *> }.single {
            val info = (it["client_info"] as Map<*, *>)["android_client_info"] as Map<*, *>
            info["package_name"] == variant.applicationId.get()
        }
        mapOf(
            "google_app_id" to (client["client_info"] as Map<*, *>)["mobilesdk_app_id"],
            "project_id" to project["project_id"],
            "gcm_defaultSenderId" to project["project_number"],
            "google_api_key" to ((client["api_key"] as List<*>).first() as Map<*, *>)["current_key"],
        ).forEach { (name, value) ->
            variant.resValues.put(variant.makeResValueKey("string", name), com.android.build.api.variant.ResValue(value.toString()))
        }
    }
}

// What goes to Google Play must be able to send alerts.
tasks.matching { it.name == "bundleRelease" }.configureEach {
    val hasFirebase = firebaseFile.exists()
    doFirst { check(hasFirebase) { "app/google-services.json is missing, so this bundle would have no alerts" } }
}

// The Android plugin builds Kotlin itself; the Compose and serialization plugins align it to their version.
kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// The accessibility test library brings all of Guava, which clashes with the one-class listenablefuture the app
// gets through AndroidX. The tests use Guava's copy; the app is unchanged.
configurations.matching { it.name == "debugAndroidTestRuntimeClasspath" }.configureEach {
    exclude(group = "com.google.guava", module = "listenablefuture")
}

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)
    implementation(libs.firebase.messaging)
    // How many people use the app, how often and which version. Its automatic counts only.
    implementation(libs.firebase.analytics)

    // The UI test libraries need a newer copy than AndroidX alone would settle on, and the two must match.
    constraints {
        implementation(libs.androidx.concurrent.futures)
        // One version of coroutines in the app and in the tests of its loading rules.
        implementation(libs.kotlinx.coroutines.android)
        // Firebase asks for a 2019 fragment library. Nothing here uses fragments; the pin keeps it current.
        implementation(libs.androidx.fragment)
        implementation(libs.errorprone.annotations)
        // Analytics brings Guava from 2022, older than the test libraries need.
        implementation(libs.guava)
        implementation(libs.checker.qual)
        implementation(libs.j2objc.annotations)
    }

    // Tests on the Mac (app/src/test).
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    // UI tests on ClearNews's own emulators only: android/scripts/ui-tests.sh.
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4.accessibility)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

val keystorePropertiesFile = rootProject.file("keystore.properties")

val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.isFile) {
        keystorePropertiesFile.inputStream().use { input ->
            load(input)
        }
    }
}

val hasReleaseKeystore = keystorePropertiesFile.isFile

fun requireKeystoreProperty(name: String): String {
    return keystoreProperties.getProperty(name)
        ?.takeIf { it.isNotBlank() }
        ?: throw GradleException(
            "Missing or empty property '$name' in ${keystorePropertiesFile.absolutePath}"
        )
}

android {
    namespace = "com.adskipper.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.adskipper.app"

        minSdk = 26
        targetSdk = 35

        versionCode = 1
        versionName = "1.0.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                val releaseStoreFile = rootProject.file(
                    requireKeystoreProperty("storeFile")
                )

                if (!releaseStoreFile.isFile) {
                    throw GradleException(
                        "Release keystore not found: ${releaseStoreFile.absolutePath}"
                    )
                }

                storeFile = releaseStoreFile
                storePassword = requireKeystoreProperty("storePassword")
                keyAlias = requireKeystoreProperty("keyAlias")
                keyPassword = requireKeystoreProperty("keyPassword")

                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        getByName("debug") {
            isMinifyEnabled = false
            isShrinkResources = false
            isDebuggable = true

            signingConfig = signingConfigs.getByName("debug")

            ndk {
                abiFilters += listOf(
                    "arm64-v8a",
                    "x86_64"
                )
            }
        }

        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false

            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }

            ndk {
                abiFilters += listOf(
                    "arm64-v8a"
                )
            }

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

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/LICENSE.md",
                "META-INF/LICENSE-notice.md"
            )
        }
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
}

kotlin {
    jvmToolchain(21)

    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.generateKotlin", "true")
    arg("room.schemaLocation", file("schemas").absolutePath)
    arg("room.incremental", "true")
}

dependencies {
    // AndroidX Core
    implementation("androidx.core:core-ktx:1.15.0")

    // Activity
    implementation("androidx.activity:activity-compose:1.9.3")

    // Lifecycle
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Compose BOM
    val composeBom = platform(
        "androidx.compose:compose-bom:2024.12.01"
    )

    implementation(composeBom)
    androidTestImplementation(composeBom)

    // Compose UI
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")

    // Compose Material 3
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // XML Material 3 DayNight theme resources
    implementation("com.google.android.material:material:1.12.0")

    // Compose debug tools
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Room
    val roomVersion = "2.6.1"

    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")

    ksp("androidx.room:room-compiler:$roomVersion")

    // DataStore Preferences
    implementation(
        "androidx.datastore:datastore-preferences:1.1.1"
    )

    // Kotlin Coroutines
    val coroutinesVersion = "1.9.0"

    implementation(
        "org.jetbrains.kotlinx:kotlinx-coroutines-core:$coroutinesVersion"
    )

    implementation(
        "org.jetbrains.kotlinx:kotlinx-coroutines-android:$coroutinesVersion"
    )

    // JVM unit tests
    testImplementation("junit:junit:4.13.2")

    testImplementation(
        "org.jetbrains.kotlinx:kotlinx-coroutines-test:$coroutinesVersion"
    )
}

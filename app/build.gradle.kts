import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Signing keys are never part of the source code. Each edition reads its key from a properties
// file in the folder "signing/" (excluded by .gitignore). Without that file the release build is
// simply left unsigned. Keys: storeFile (relative to signing/), storePassword, keyAlias, keyPassword.
fun signingProps(name: String) = Properties().apply {
    val file = rootProject.file("signing/$name")
    if (file.exists()) file.inputStream().use { load(it) }
}
val privatSigning = signingProps("privat-signing.properties")

// The private edition is only defined where private-flavor.properties exists (excluded by .gitignore):
// applicationId, appName and defaultLanguage of the owner's own installation. Without it the
// project builds the public "github" edition only.
val privateFlavor = Properties().apply {
    val file = rootProject.file("private-flavor.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val githubSigning = signingProps("github-signing.properties")

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "lu.govjobs.monitor"
    compileSdk = 36

    defaultConfig {
        applicationId = "lu.govjobs.monitor"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "5.0"
    }

    signingConfigs {
        fun Properties.into(name: String) {
            if (isEmpty) return
            val props = this
            create(name) {
                storeFile = rootProject.file("signing/" + props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
        privatSigning.into("privat")
        githubSigning.into("github")
    }

    // Editions of the same version: "github" starts in English with a language picker; the
    // optional private edition (see private-flavor.properties) keeps the id of an existing
    // installation so it updates in place.
    flavorDimensions += "edition"
    productFlavors {
        if (!privateFlavor.isEmpty) {
            create("privat") {
                dimension = "edition"
                applicationId = privateFlavor.getProperty("applicationId")
                resValue("string", "app_name", privateFlavor.getProperty("appName"))
                buildConfigField("String", "DEFAULT_LANGUAGE", "\"${privateFlavor.getProperty("defaultLanguage", "de")}\"")
                buildConfigField("boolean", "SHOW_LANGUAGE_PICKER", "false")
                signingConfigs.findByName("privat")?.let { signingConfig = it }
            }
        }
        create("github") {
            dimension = "edition"
            applicationId = "app.govjobs.unofficial"
            resValue("string", "app_name", "GovJobs (Unofficial)")
            buildConfigField("String", "DEFAULT_LANGUAGE", "\"en\"")
            buildConfigField("boolean", "SHOW_LANGUAGE_PICKER", "true")
            signingConfigs.findByName("github")?.let { signingConfig = it }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // No code shrinking: the release build behaves exactly like the tested debug build.
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Only the eleven interface languages (also trims unused library translations).
    androidResources {
        localeFilters += listOf("de", "en", "zh", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*"
            )
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjvm-default=all")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

configurations.configureEach {
    resolutionStrategy {
        // Keep AndroidX on releases that still support compileSdk 36 (Android 16).
        force(
            "androidx.lifecycle:lifecycle-runtime-ktx:2.9.4",
            "androidx.lifecycle:lifecycle-runtime:2.9.4",
            "androidx.lifecycle:lifecycle-runtime-compose:2.9.4",
            "androidx.lifecycle:lifecycle-viewmodel:2.9.4",
            "androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4",
            "androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4",
            "androidx.lifecycle:lifecycle-viewmodel-savedstate:2.9.4",
            "androidx.lifecycle:lifecycle-common:2.9.4",
            "androidx.lifecycle:lifecycle-livedata-core:2.9.4",
            "androidx.lifecycle:lifecycle-process:2.9.4",
            "androidx.lifecycle:lifecycle-service:2.9.4"
        )
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.05.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-savedstate:2.9.4")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("androidx.work:work-runtime-ktx:2.11.2")
    implementation("androidx.documentfile:documentfile:1.1.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.23.2")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    // UI smoke tests on the JVM (Robolectric): app start, first-start language picker, all languages.
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core-ktx:1.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.jsoup:jsoup:1.23.2")
}

import com.google.devtools.ksp.gradle.KspExtension

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    // Pinned to the same Kotlin version as the compose plugin above; previously
    // this was stuck on 2.1.0 while Kotlin was 2.4.x.
    kotlin("plugin.serialization") version "2.5.20-Beta1"
}

android {
    namespace = "com.galaxybuds.client"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("standalone") {
            dimension = "distribution"
            applicationId = "com.galaxybuds.client"
        }
        // Integration experiment, not for daily use. Using Samsung's package name
        // and the stub activity/provider below makes the system treat this app as
        // the Buds companion, which currently causes two known problems:
        //
        //   * it opens on every manual earbud connection, which is disruptive;
        //   * it breaks Galaxy Watch pairing.
        //
        // Build `standalone` unless you are working on this mode.
        create("integrated") {
            dimension = "distribution"
            applicationId = "com.samsung.accessory.budsunitemgr"
            versionCode = 800002201
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

// Without room.schemaLocation, exportSchema = true only warns and writes nothing.
extensions.configure<KspExtension> {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform("androidx.compose:compose-bom-alpha:2026.12.01"))

    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.activity:activity-compose:1.14.0-alpha03")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.12.0-rc01")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.12.0-rc01")
    implementation("androidx.lifecycle:lifecycle-viewmodel-navigation3:2.12.0-rc01")
    implementation("androidx.navigation3:navigation3-runtime:1.3.0-alpha07")
    implementation("androidx.navigation3:navigation3-ui:1.3.0-alpha07")
    implementation("androidx.savedstate:savedstate-compose:1.6.0-rc01")
    implementation("androidx.compose.material3.adaptive:adaptive-layout:1.4.0-alpha03")
    implementation("androidx.compose.material3.adaptive:adaptive-navigation:1.4.0-alpha03")
    implementation("androidx.compose.material3.adaptive:adaptive-navigation3:1.4.0-alpha03")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.glance:glance-appwidget:1.3.0-alpha02")
    implementation("androidx.glance:glance-material3:1.3.0-alpha02")
    implementation("androidx.compose.remote:remote-creation-compose:latest.release")
    implementation("androidx.compose.remote:remote-core:latest.release")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.12.0-rc01")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    // Bundled on-device language identification model: no Play Services, no
    // network, no notification text leaving the device.
    implementation("com.google.mlkit:language-id:17.0.6")

    val roomVersion = "2.8.5"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}

configurations.configureEach {
    resolutionStrategy {
        // Remote Compose uses a dynamic latest.release version; don't reuse cached
        // dynamic metadata between builds so each build resolves the latest alpha.
        cacheDynamicVersionsFor(0, "seconds")
    }
}

// ---------------------------------------------------------------------------
// Bundled help content
//
// The tips and the per-model user guides are Samsung's text, so they are
// generated from their published PDFs and app rather than committed (see
// .gitignore). `-PfetchManuals=true` regenerates anything missing before the
// assets are merged; without the flag the build ships no guides at all and the
// app hides every entry that would lead to them.
//
//     ./gradlew assembleStandaloneRelease -PfetchManuals=true
//     ./gradlew assembleStandaloneRelease -PfetchManuals=true -PwearableApk=~/Buds.apk
// ---------------------------------------------------------------------------
val fetchManuals = providers.gradleProperty("fetchManuals")
    .map(String::toBoolean)
    .orElse(false)

val generateHelpAssets = tasks.register<Exec>("generateHelpAssets") {
    group = "assets"
    description = "Generates the bundled tips and user guides (needs python3 and poppler)."

    onlyIf { fetchManuals.get() }
    workingDir = rootProject.projectDir

    val command = mutableListOf("bash", "tools/make_assets.sh")
    providers.gradleProperty("wearableApk").orNull?.let { command += listOf("--apk", it) }
    commandLine(command)

    inputs.file(rootProject.file("tools/make_assets.sh"))
    inputs.file(rootProject.file("tools/manual/sources.json"))
    inputs.files(fileTree(rootProject.file("tools")) { include("**/*.py") })
    outputs.dir(file("src/main/assets/manual"))
    outputs.dir(file("src/main/assets/tips"))
}

// Hooked to the merge tasks rather than `preBuild`: AGP's asset merge is what
// reads the directory, and it must see the output whatever the flavour.
tasks.matching { it.name.matches(Regex("merge.*Assets")) }.configureEach {
    dependsOn(generateHelpAssets)
}


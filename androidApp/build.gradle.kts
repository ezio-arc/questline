import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension

plugins {
    alias(libs.plugins.questline.android.application)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.google.services) apply false
    alias(libs.plugins.firebase.crashlytics) apply false
}

// The file is not in the repository. Without it, both plugins would stop the build.
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
    apply(plugin = libs.plugins.firebase.crashlytics.get().pluginId)

    // Firebase needs the mapping to read a crash of the release app. Only a build for a phone
    // sends it: ./gradlew assembleRelease -PsendMapping
    android.buildTypes.configureEach {
        configure<CrashlyticsExtension> {
            mappingFileUploadEnabled = providers.gradleProperty("sendMapping").isPresent
        }
    }
}

android {
    namespace = "io.github.ezio4518.questline"

    defaultConfig {
        applicationId = "io.github.ezio4518.questline"
        // Each release has a number of its own, from tools/next-version.sh. Phones only take a higher one.
        val release = providers.gradleProperty("release").orNull?.toInt()
        versionCode = release ?: 1
        versionName = providers.gradleProperty("releaseName").getOrElse("1.0")

        testInstrumentationRunner = "io.github.ezio4518.questline.TestRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
            }
        }
    }
}

androidComponents {
    finalizeDsl { android ->
        // The baseline profile needs the real names of the classes. Its plugin knows only the older
        // switch for this.
        android.buildTypes.getByName("nonMinifiedRelease").optimization.enable = false
        // Phones have nothing else. The builds that are made from this one keep the others, because
        // the speed test also runs on an emulator.
        android.buildTypes.getByName("release").ndk.abiFilters += listOf("arm64-v8a", "armeabi-v7a")
    }
}

dependencies {
    implementation(project(":androidPanel"))
    implementation(project(":androidSystem"))
    implementation(project(":androidUpdate"))
    implementation(project(":feature:components"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:prompts"))
    implementation(project(":feature:rituals"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:shell"))
    implementation(project(":feature:details"))
    implementation(project(":feature:today"))
    implementation(project(":feature:upcoming"))
    implementation(project(":feature:vault"))
    implementation(project(":feature:inbox"))
    implementation(project(":core:model"))
    implementation(project(":core:rules"))
    implementation(project(":core:words"))
    implementation(project(":core:analytics"))
    implementation(project(":core:data"))
    implementation(project(":core:logging"))
    implementation(project(":core:notices"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.credentials)
    // Android 13 and older have no sign-in of their own.
    implementation(libs.androidx.credentials.play)
    implementation(libs.googleid)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.koin.android)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    implementation(libs.posthog.android)
    implementation(libs.clarity.compose)
    // Tells ScreenRecording about each new window.
    implementation(libs.curtains)
    // Puts the baseline profile in place on phones that don't get it from Google Play.
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":benchmark"))
    testImplementation(libs.junit)
    testImplementation(libs.koin.test)
    testImplementation(project(":core:testing"))
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.compose.ui.test.accessibility)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.uiautomator)
    androidTestImplementation(libs.kotlinx.serialization.json)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.leakcanary)
}

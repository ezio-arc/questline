import org.apache.tools.ant.filters.ReplaceTokens
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.Sync
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.questline.code.quality)
}

// The same as in KmpLibraryConventionPlugin, for a Mac without Xcode.
val ignoreXcodeVersion = "ignoreXcodeVersionCheck=true"

kotlin {
    macosArm64 {
        compilations.named("main") {
            listOf("hotkey", "systemlog").forEach { name ->
                cinterops.register(name) {
                    extraOpts("-Xoverride-konan-properties", ignoreXcodeVersion)
                }
            }
        }
        binaries {
            executable {
                baseName = "Questline"
                entryPoint = "io.github.ezio4518.questline.mac.main"
            }
            configureEach {
                freeCompilerArgs += "-Xoverride-konan-properties=$ignoreXcodeVersion"
            }
        }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:model"))
            implementation(project(":core:rules"))
            implementation(project(":core:words"))
            implementation(project(":core:logging"))
            implementation(project(":core:analytics"))
            implementation(project(":core:notices"))
            implementation(project(":core:data"))
            implementation(project(":core:sync"))
            implementation(project(":feature:components"))
            implementation(project(":feature:details"))
            implementation(project(":feature:onboarding"))
            implementation(project(":feature:panel"))
            implementation(project(":feature:prompts"))
            implementation(project(":feature:rituals"))
            implementation(project(":feature:settings"))
            implementation(project(":feature:shell"))
            implementation(project(":feature:today"))
            implementation(project(":feature:upcoming"))
            implementation(project(":feature:vault"))
            implementation(project(":feature:inbox"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.compose.material3)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.lifecycle.viewmodel.savedstate)
            implementation(libs.kotlinx.coroutines.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(project(":core:testing"))
        }
    }
}

tasks.withType<KotlinNativeTest>().configureEach {
    // A test opens the files of the app, which must not be the ones of whoever runs it.
    environment("CFFIXED_USER_HOME", layout.buildDirectory.dir("test-home").get().asFile.path)
}

// The framework of the language model is for Swift alone, so it has a program of its own.
val titleProgram = layout.buildDirectory.file("swift/title")

fun outputOf(vararg command: String) =
    providers.exec { commandLine(*command) }.standardOutput.asText

val compileTitle = tasks.register<Exec>("compileTitle") {
    val source = file("src/title/Title.swift")
    inputs.file(source)
    // An SDK without the framework builds a program that never answers.
    inputs.property("compiler", outputOf("swiftc", "--version"))
    inputs.property("sdk", outputOf("xcrun", "--show-sdk-version"))
    outputs.file(titleProgram)
    commandLine(
        "swiftc",
        "-O",
        "-parse-as-library",
        "-target",
        "arm64-apple-macosx12.0",
        source.path,
        "-o",
        titleProgram.get().asFile.path
    )
}

val macFont = configurations.create("macFont") { isCanBeConsumed = false }
dependencies { macFont(project(path = ":feature:components", configuration = macFont.name)) }

// The program, its font and its description, in the folder that macOS calls an app.
val contents = layout.buildDirectory.dir("Questline.app/Contents")
val layOutApp = tasks.register<Sync>("layOutApp") {
    into(contents)
    // The same number as the phone app of a release, from tools/next-version.sh.
    val release = providers.gradleProperty("release").orNull
    val tokens = mapOf(
        "version" to providers.gradleProperty("releaseName").getOrElse("1.0"),
        "build" to (release ?: "1")
    )
    inputs.property("tokens", tokens)
    from("src/bundle/Info.plist") { filter<ReplaceTokens>("tokens" to tokens) }
    from("src/bundle/Questline.icns") { into("Resources") }
    from(macFont) { into("Resources") }
    from(tasks.named("linkReleaseExecutableMacosArm64")) {
        include("Questline.kexe")
        rename { "Questline" }
        into("MacOS")
    }
    from(compileTitle) { into("MacOS") }
}

// macOS starts no program on Apple silicon without a signature. This one names nobody.
tasks.register<Exec>("bundleApp") {
    group = "build"
    description = "Makes build/Questline.app"
    dependsOn(layOutApp)
    commandLine("codesign", "--force", "--sign", "-", contents.get().asFile.parent)
}

plugins {
    alias(libs.plugins.questline.kmp.feature)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:model"))
            implementation(project(":core:rules"))
            implementation(project(":core:words"))
            implementation(libs.reorderable)
        }
        commonTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
        macosTest.dependencies {
            implementation(libs.compose.ui.test)
        }
    }
}

val font = file("src/androidMain/res/font/space_grotesk.ttf")
val macFont = configurations.consumable("macFont")
artifacts { add(macFont.name, font) }

// An app for the Mac brings the font in its bundle. A test has no bundle, and macOS then looks next
// to the program.
val copyFontForMacTest = tasks.register<Copy>("copyFontForMacTest") {
    from(font)
    into(layout.buildDirectory.dir("bin/macosArm64/debugTest"))
    mustRunAfter("linkDebugTestMacosArm64")
}

tasks.named("macosArm64Test") {
    inputs.files(copyFontForMacTest)
}

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.withType
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

private const val BASE_NAMESPACE = "io.github.ezio4518.questline"
private const val IGNORE_XCODE_VERSION =
    "-Xoverride-konan-properties=ignoreXcodeVersionCheck=true"

class KmpLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        applyPlugin("kotlin-multiplatform")
        applyPlugin("android-kotlin-multiplatform-library")
        // Without it, `lint` checks only the tests of a shared module and skips androidMain. It never
        // reads commonMain, where the Apple targets below already keep Android and Java APIs out.
        applyPlugin("android-lint")
        applyPlugin("questline-code-quality")

        // This can only be set where withHostTest is called, so not in KmpFeatureConventionPlugin.
        val hasScreens = path.startsWith(":feature:")

        extensions.configure<KotlinMultiplatformExtension> {
            iosArm64()
            iosSimulatorArm64()
            macosArm64 {
                binaries.configureEach {
                    // The Mac needs only Apple's command line tools. Without this, linking asks for
                    // the version of Xcode and fails where Xcode isn't installed.
                    freeCompilerArgs += IGNORE_XCODE_VERSION
                }
            }

            targets.withType<KotlinMultiplatformAndroidLibraryTarget>().configureEach {
                // ":core:model" becomes "io.github.ezio4518.questline.core.model"
                namespace = BASE_NAMESPACE + path.replace(':', '.')
                compileSdk = libs.intVersion("compileSdk")
                minSdk = libs.intVersion("minSdk")
                compilerOptions {
                    jvmTarget.set(JvmTarget.fromTarget(libs.jvmTarget.toString()))
                }
                withHostTest {
                    // Paparazzi looks up the font and the other resources through the R classes.
                    isIncludeAndroidResources = hasScreens
                }
            }

            sourceSets.commonTest.dependencies {
                implementation(kotlin("test"))
            }
            sourceSets.matching { it.name == "androidHostTest" }.configureEach {
                dependencies {
                    // kotlin("test") finds JUnit by itself on other targets, but not on this one.
                    implementation(kotlin("test-junit"))
                }
            }
        }
    }
}

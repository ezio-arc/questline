import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        applyPlugin("android-application")
        applyPlugin("kotlin-compose")
        applyPlugin("questline-code-quality")

        extensions.configure<ApplicationExtension> {
            configureAndroid(this)
            defaultConfig {
                targetSdk = libs.intVersion("targetSdk")
            }
            buildFeatures {
                compose = true
            }
        }
    }
}

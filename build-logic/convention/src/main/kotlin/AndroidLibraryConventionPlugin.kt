import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** A module that only exists on Android, such as services and windows. */
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        applyPlugin("android-library")
        applyPlugin("questline-code-quality")

        extensions.configure<LibraryExtension> { configureAndroid(this) }
    }
}

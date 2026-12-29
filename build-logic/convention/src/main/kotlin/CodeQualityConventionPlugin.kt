import dev.detekt.gradle.extensions.DetektExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jlleitschuh.gradle.ktlint.KtlintExtension

/** The tasks of detekt that know the types: two for a module of Android, two for a shared one. */
private val TASKS_WITH_TYPES =
    setOf("detektMain", "detektTest", "detektMainAndroid", "detektHostTestAndroid")

class CodeQualityConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        applyPlugin("ktlint")
        applyPlugin("detekt")

        extensions.configure<KtlintExtension> {
            version.set(libs.version("ktlint"))
        }
        extensions.configure<DetektExtension> {
            // The default reads only src/main and src/test, which would skip commonMain.
            source.setFrom("src")
            buildUponDefaultConfig.set(true)
        }
        // `detekt` alone reads the code without types, and half of the rules need them.
        tasks.named("detekt") {
            dependsOn(tasks.matching { it.name in TASKS_WITH_TYPES })
        }

        dependencies {
            "detektPlugins"(libs.findLibrary("compose-rules-detekt").get())
        }
    }
}

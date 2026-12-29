import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Project

/** What the app and the modules that only exist on Android have in common. */
internal fun Project.configureAndroid(android: CommonExtension) = with(android) {
    compileSdk = libs.intVersion("compileSdk")
    defaultConfig.minSdk = libs.intVersion("minSdk")
    compileOptions.sourceCompatibility = libs.jvmTarget
    compileOptions.targetCompatibility = libs.jvmTarget
}

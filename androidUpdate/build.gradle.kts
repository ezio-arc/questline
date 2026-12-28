plugins {
    alias(libs.plugins.questline.android.library)
}

android {
    namespace = "io.github.ezio4518.questline.update"
}

dependencies {
    implementation(project(":core:logging"))
    implementation(project(":core:model"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime)
    implementation(libs.koin.android)

    testImplementation(libs.junit)
}

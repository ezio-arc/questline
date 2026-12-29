plugins {
    alias(libs.plugins.questline.kmp.library)
    alias(libs.plugins.kover)
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:model"))
        }
    }
}

dependencies {
    // One coverage report for the product logic: this module and the model.
    kover(project(":core:model"))
}

kover {
    reports {
        verify {
            rule {
                // In percent of the lines. Raise it when the tests cover more, and don't lower it.
                minBound(85)
            }
        }
    }
}

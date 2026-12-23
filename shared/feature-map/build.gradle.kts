// The campus map: the published plans, how they are drawn, room matching, the router (docs/features/map.md).
// Features read core, designsystem and compose-strings, never another feature. Compose UI is Android-only, and so are
// the marks and glyphs of the map (`assets/map_marks`, `assets/map_glyphs`), which the iOS bundle references too (ADR 0035).
plugins {
    id("itmowidgets.cmp.android")
    id("itmowidgets.testing")
}

kotlin {
    android {
        // The map icons in src/androidMain/assets.
        androidResources {
            enable = true
        }
    }
    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared:core"))
            // The map ViewModel is a KMP ViewModel that :app obtains through Koin and iOS through SKIE.
            api(libs.jetbrains.lifecycle.viewmodel)
            api(libs.koin.core)
            api(libs.koin.core.viewmodel)
        }
        androidMain.dependencies {
            // The mirror's engine and the native map view of the Android screen.
            implementation(libs.ktor.client.okhttp)
            implementation(libs.maplibre.android)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
        }
        commonTest.dependencies {
            implementation(project(":shared:testing"))
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.koin.test)
        }
    }
}

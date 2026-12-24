// The year recap (docs/features/recap.md): the page of the site in a full-screen web view, its card on Сегодня and its
// row in Профиль, and the official numbers read from ITMO's own recap. A temporary feature: the whole module goes away
// after the season. Features read core, designsystem and compose-strings, never another feature. Compose UI is
// Android-only (ADR 0035).
plugins {
    id("itmowidgets.cmp.android")
    id("itmowidgets.testing")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared:core"))
            // The recap ViewModel is a KMP ViewModel that :app obtains through Koin and iOS through SKIE.
            api(libs.jetbrains.lifecycle.viewmodel)
            api(libs.koin.core)
            api(libs.koin.core.viewmodel)
        }
        androidMain.dependencies {
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.jetbrains.lifecycle.runtime.compose)
            // The page: messages from its own origin only and a web view profile apart from the app's other pages.
            implementation(libs.androidx.webkit)
            // The engine of ITMO's recap numbers, without cookies or a cache of its own.
            implementation(libs.ktor.client.okhttp)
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

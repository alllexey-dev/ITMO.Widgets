pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

// The dotted root name rules out type-safe project accessors: modules use string paths (`project(":shared:core")`).
rootProject.name = "ITMO.Widgets"
include(":app")

// The module graph of ADR 0018.
include(
    ":shared:core",
    ":shared:compose-strings",
    ":shared:designsystem",
    ":shared:testing",
    ":shared:backend-client",
    ":shared:feature-qr",
    ":shared:feature-home",
    ":shared:feature-schedule",
    ":shared:feature-sport",
    ":shared:feature-recordbook",
    ":shared:feature-social",
    ":shared:feature-settings",
    ":shared:feature-resources",
    ":shared:feature-reviews",
    ":shared:feature-account",
    ":shared:feature-map",
    ":shared:feature-messages",
    ":shared:feature-dormitory",
    ":shared:feature-finances",
    ":shared:feature-booking",
    ":shared:feature-requests",
    ":shared:feature-recap",
    ":shared:ios",
)
include(":konsist")
// Generates the app's baseline and startup profiles, by hand before a release (docs/testing.md).
include(":baselineprofile")

// MyItmoApi comes from Maven Central (libs.my.itmo.api). To develop the library alongside the app, set MYITMOAPI_DIR
// to a my-itmo-api checkout: its build (the checkout root) replaces the artifact as a composite build, and the catalog
// version is ignored.
val myItmoApiDir: String? = providers.environmentVariable("MYITMOAPI_DIR").orNull?.ifBlank { null }

if (myItmoApiDir != null) {
    val checkout = file(myItmoApiDir)
    if (!checkout.resolve("settings.gradle.kts").isFile) {
        throw GradleException(
            "MYITMOAPI_DIR=$checkout has no Gradle build; set MYITMOAPI_DIR to a my-itmo-api checkout or unset it",
        )
    }
    logger.lifecycle("MyItmoApi: including $checkout")
    includeBuild(checkout) {
        dependencySubstitution {
            // The library build's root project is the library.
            substitute(module("dev.alllexey:my-itmo-api")).using(project(":"))
        }
    }
}

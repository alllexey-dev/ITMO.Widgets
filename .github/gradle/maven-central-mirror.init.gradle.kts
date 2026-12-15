// CI only: .github/actions/android-setup and ios-setup copy this file into $GRADLE_USER_HOME/init.d.
//
// Every build (the root one and build-logic) asks Google's mirror of Maven Central before Maven Central and before
// the Gradle Plugin Portal, which redirects to Maven Central for everything it does not host itself. Maven Central
// answers the shared addresses of the GitHub runners with 429 Too Many Requests whenever a job misses the Gradle home
// cache, and no number of retries helps for minutes. The mirror has no such limit. The declared repositories stay
// after it: an artifact the mirror does not have (a plugin the portal hosts, a release of the last day, anything of
// Google's) is a 404 there and is then taken from where it lives.
//
// - Plugins: the mirror is the first plugin repository of a build, added before its settings script runs, so the
//   settings plugins go through it too. A build that declares no plugin repositories (build-logic) relies on the
//   implicit Gradle Plugin Portal, which a declared repository switches off, so the portal is declared after it.
// - Dependencies: the mirror goes right before the first of mavenCentral() and gradlePluginPortal().
val mirrorName = "MavenCentralMirror"
val mirrorUrl = "https://maven-central.storage-download.googleapis.com/maven2/"
val redirectingUrls = setOf("https://repo.maven.apache.org/maven2", "https://plugins.gradle.org/m2")

fun RepositoryHandler.mirror(): MavenArtifactRepository = maven {
    name = mirrorName
    setUrl(mirrorUrl)
}

fun RepositoryHandler.mirrorBeforeMavenCentral() {
    if (findByName(mirrorName) != null) return
    val first = filterIsInstance<MavenArtifactRepository>()
        .firstOrNull { it.url.toString().trimEnd('/') in redirectingUrls } ?: return
    val mirror = mirror()
    remove(mirror)
    add(indexOf(first), mirror)
}

beforeSettings {
    pluginManagement.repositories.mirror()
}

settingsEvaluated {
    pluginManagement.repositories.run { if (singleOrNull()?.name == mirrorName) gradlePluginPortal() }
    dependencyResolutionManagement.repositories.mirrorBeforeMavenCentral()
}

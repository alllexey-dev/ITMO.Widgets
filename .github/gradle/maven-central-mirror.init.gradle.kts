// CI only: .github/actions/android-setup and ios-setup copy this file into $GRADLE_USER_HOME/init.d.
//
// Every build (the root one and build-logic) asks Google's mirror of Maven Central right before Maven Central
// itself, wherever a settings script declares mavenCentral(). Maven Central answers the shared addresses of the
// GitHub runners with 429 Too Many Requests whenever a job misses the Gradle home cache, and no number of retries
// helps for minutes. The mirror has no such limit. Maven Central stays declared after it: an artifact the mirror
// does not have yet (it lags a release by up to a day) is a 404 there and is then taken from Maven Central.
//
// The settings plugins (the `plugins` block of settings.gradle.kts) are resolved before this hook runs and still
// come from the declared repositories; they are few and live in the Gradle home cache.
val mirrorName = "MavenCentralMirror"
val mirrorUrl = "https://maven-central.storage-download.googleapis.com/maven2/"
val centralUrl = "https://repo.maven.apache.org/maven2"

fun RepositoryHandler.mirrorMavenCentral() {
    if (findByName(mirrorName) != null) return
    val central = filterIsInstance<MavenArtifactRepository>()
        .firstOrNull { it.url.toString().trimEnd('/') == centralUrl } ?: return
    val mirror = maven {
        name = mirrorName
        setUrl(mirrorUrl)
    }
    remove(mirror)
    add(indexOf(central), mirror)
}

settingsEvaluated {
    pluginManagement.repositories.mirrorMavenCentral()
    dependencyResolutionManagement.repositories.mirrorMavenCentral()
}

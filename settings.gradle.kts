pluginManagement {
    repositories {
        google()
        // Google-hosted Maven Central mirror reduces transient 429 responses from repo.maven.apache.org.
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        mavenCentral()
    }
}
rootProject.name = "PoiPaper"
include(":app")

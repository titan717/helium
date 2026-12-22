rootProject.name = "helium"
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
include(":shared", ":desktopApp")
if (System.getenv("VAANI_SKIP_ANDROID") == null) include(":androidApp")

import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
}

val slimIcons = layout.buildDirectory.file("slim-icons/material-icons-slim.jar")
val appVersion: String = providers.gradleProperty("vaani.version").get()

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.jnativehook)
    implementation(libs.coroutines.swing)
    implementation(libs.ktor.okhttp)
    implementation(libs.javakeyring)
    runtimeOnly(files(slimIcons))
}

// The extended icon set is ~37 MB, but Vaani draws only a few dozen icons. Compile against the full
// set, then ship a jar that keeps just the icon classes the sources reference.
val iconSource: Configuration by configurations.creating { isTransitive = false }
dependencies { iconSource("org.jetbrains.compose.material:material-icons-extended-desktop:${libs.versions.compose.get()}") }
configurations.named("runtimeClasspath") {
    exclude(group = "org.jetbrains.compose.material", module = "material-icons-extended")
    exclude(group = "org.jetbrains.compose.material", module = "material-icons-extended-desktop")
}

val generateVersion by tasks.registering {
    val out = layout.buildDirectory.dir("generated/version")
    outputs.dir(out)
    inputs.property("v", appVersion)
    doLast {
        val f = out.get().file("app/vaani/desktop/BuildInfo.kt").asFile
        f.parentFile.mkdirs()
        f.writeText("package app.vaani.desktop\n\nobject BuildInfo { const val VERSION = \"$appVersion\" }\n")
    }
}
kotlin.sourceSets["main"].kotlin.srcDir(generateVersion)

compose.desktop {
    application {
        mainClass = "app.vaani.desktop.MainKt"
        jvmArgs += listOf("-Xmx384m", "-Dapple.awt.application.name=Helium", "-Dsun.java2d.uiScale.enabled=true")
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Exe, TargetFormat.Deb, TargetFormat.Rpm)
            packageName = "Helium"
            packageVersion = appVersion
            description = "Voice typing for every app. Lighter than typing."
            vendor = "Helium"
            copyright = "Copyright (c) 2026 Helium contributors. All rights reserved."
            licenseFile.set(rootProject.file("LICENSE"))
            modules("java.instrument", "java.management", "java.naming", "java.net.http", "jdk.crypto.ec", "jdk.unsupported", "java.desktop", "java.prefs", "java.logging")
            macOS {
                bundleID = "app.vaani.desktop"
                iconFile.set(project.file("icons/helium.icns"))
                dockName = "Helium"
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSMicrophoneUsageDescription</key>
                        <string>Helium listens only while you hold your dictation shortcut, to turn your speech into text.</string>
                        <key>LSApplicationCategoryType</key>
                        <string>public.app-category.productivity</string>
                    """.trimIndent()
                }
            }
            windows {
                iconFile.set(project.file("icons/helium.ico"))
                menuGroup = "Helium"
                upgradeUuid = "8B0B2B5E-9C38-4C1B-9A55-1E5A6F2D7C11"
                perUserInstall = true
                shortcut = true
                dirChooser = true
            }
            linux {
                iconFile.set(project.file("icons/helium.png"))
                packageName = "helium"
                debMaintainer = "helium@users.noreply.github.com"
                menuGroup = "Utility"
                appCategory = "Utility"
                shortcut = true
            }
        }
        buildTypes.release.proguard { isEnabled.set(false) }
    }
}

val slimIconsJar by tasks.registering(Jar::class) {
    val srcDirs = listOf("shared/src", "desktopApp/src", "androidApp/src").map { rootProject.file(it) }
    val used = srcDirs.filter { it.exists() }.flatMap { d -> d.walkTopDown().filter { it.extension == "kt" }.toList() }
        .flatMap { f -> Regex("""import androidx\.compose\.material\.icons\.((?:automirrored\.)?[a-z]+)\.([A-Za-z0-9_]+)""").findAll(f.readText()).map { it.groupValues[1].replace('.', '/') + "/" + it.groupValues[2] } }
        .toSet()
    inputs.property("icons", used.sorted().joinToString(","))
    from({ iconSource.map { zipTree(it) } }) {
        include { el -> el.isDirectory || used.any { u -> el.path.startsWith("androidx/compose/material/icons/$u" + "Kt") } }
    }
    destinationDirectory.set(slimIcons.get().asFile.parentFile)
    archiveFileName.set(slimIcons.get().asFile.name)
    includeEmptyDirs = false
}
tasks.matching { it.name == "prepareAppResources" || it.name.startsWith("createDistributable") || it.name.startsWith("run") || it.name.startsWith("package") || it.name == "checkRuntime" }.configureEach { dependsOn(slimIconsJar) }

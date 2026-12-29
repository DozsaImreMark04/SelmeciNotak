import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

val appVersion = libs.versions.appVersionName.get()

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

java {
    targetCompatibility = JavaVersion.VERSION_17
    sourceCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.concentus)
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
    systemProperty("selmec.assets", rootDir.resolve("app/src/main/assets").path)
}

// The songs live in the Android module. The desktop app ships the very same files.
val stageAssets = tasks.register<Sync>("stageAssets") {
    from(rootDir.resolve("app/src/main/assets"))
    into(layout.buildDirectory.dir("app-resources/common/assets"))
}

tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(stageAssets) }

compose.desktop.application {
    mainClass = "hu.selmec.notak.desktop.MainKt"
    jvmArgs += listOf("-Dselmec.version=$appVersion", "-Xmx512m", "--enable-native-access=ALL-UNNAMED")

    nativeDistributions {
        targetFormats(TargetFormat.Exe)
        packageName = "SelmeciNotak"
        packageVersion = appVersion
        description = "Selmeci Nóták"
        vendor = "Selmeci Nóták"
        appResourcesRootDir.set(layout.buildDirectory.dir("app-resources"))

        windows {
            iconFile.set(file("icons/icon.ico"))
            // Never change this: it's how a new installer recognizes and replaces the old version
            upgradeUuid = "7ce1d2e9-45cc-4931-965b-0e53de8e164e"
            perUserInstall = true
            menu = true
            shortcut = true
        }
        linux {
            iconFile.set(file("src/main/resources/icon.png"))
        }
    }
}

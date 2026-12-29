import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

// Both targets run on a JVM, so commonMain may use java.* freely.
kotlin {
    android {
        namespace = "hu.selmec.notak.shared"
        compileSdk = 37
        minSdk = 26
        compilerOptions { jvmTarget = JvmTarget.JVM_17 }
    }
    jvm {
        compilerOptions { jvmTarget = JvmTarget.JVM_17 }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.cmp.foundation)
            api(libs.cmp.material3)
            api(libs.cmp.material.icons.extended)
            api(libs.cmp.lifecycle.viewmodel.compose)
            api(libs.cmp.navigation.compose)
            api(libs.kotlinx.serialization.json)
        }
    }
}

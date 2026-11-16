import org.gradle.api.artifacts.dsl.LockMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ktlint)
}

val releaseStoreFile = providers.environmentVariable("ATTS_RELEASE_STORE_FILE")
val releaseStorePassword = providers.environmentVariable("ATTS_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = providers.environmentVariable("ATTS_RELEASE_KEY_ALIAS")
val releaseKeyPassword = providers.environmentVariable("ATTS_RELEASE_KEY_PASSWORD")
val releaseSigningInputs =
    listOf(releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword)
val configuredReleaseSigningInputs = releaseSigningInputs.count { it.isPresent }
check(configuredReleaseSigningInputs == 0 || configuredReleaseSigningInputs == releaseSigningInputs.size) {
    "Release signing requires all ATTS_RELEASE_* environment variables or none of them"
}
val releaseSigningConfigured = configuredReleaseSigningInputs == releaseSigningInputs.size

android {
    namespace = "com.example.multilingualttsreader"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.uponom.multilingualttsreader"
        minSdk = 26
        targetSdk = 37
        versionCode = 10
        versionName = "1.9"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = file(checkNotNull(releaseStoreFile.orNull))
                storePassword = checkNotNull(releaseStorePassword.orNull)
                keyAlias = checkNotNull(releaseKeyAlias.orNull)
                keyPassword = checkNotNull(releaseKeyPassword.orNull)
            }
        }
    }

    buildTypes {
        getByName("release") {
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

val verifyReleaseSigning =
    tasks.register("verifyReleaseSigning") {
        group = "verification"
        description = "Fails when a distributable release is requested without external signing credentials."
        doLast {
            check(releaseSigningConfigured) {
                "Release packaging requires ATTS_RELEASE_STORE_FILE, ATTS_RELEASE_STORE_PASSWORD, " +
                    "ATTS_RELEASE_KEY_ALIAS, and ATTS_RELEASE_KEY_PASSWORD"
            }
        }
    }

tasks.configureEach {
    if (name == "packageRelease" || name == "bundleRelease") {
        dependsOn(verifyReleaseSigning)
    }
}

dependencyLocking {
    lockAllConfigurations()
    lockMode = LockMode.STRICT
}

kotlin {
    jvmToolchain(17)
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

ktlint {
    android = true
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.mlkit.language.id)

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.robolectric)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

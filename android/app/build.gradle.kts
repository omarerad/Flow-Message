import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

android {
    namespace = "com.flowmessage"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.axeon.flowmessage"
        providers.gradleProperty("targetAbi").orNull?.let { ndk.abiFilters.add(it) }
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val explicitReleaseStore = providers.gradleProperty("MYAPP_RELEASE_STORE_FILE").orNull
    fun releaseCredential(name: String): String? = if (explicitReleaseStore != null) {
        providers.gradleProperty("MYAPP_RELEASE_$name").orNull
    } else {
        providers.environmentVariable("RELEASE_$name")
            .orElse(providers.gradleProperty("RELEASE_$name")).orNull
    }

    val releaseStore = explicitReleaseStore?.let { file(it) }
        ?: file("release.keystore").takeIf { it.isFile }
    val releaseStorePassword = releaseCredential("STORE_PASSWORD")
    val releaseKeyAlias = releaseCredential("KEY_ALIAS")
    val releaseKeyPassword = releaseCredential("KEY_PASSWORD")
    val hasReleaseSigning = releaseStore != null &&
        !releaseStorePassword.isNullOrEmpty() && !releaseKeyAlias.isNullOrEmpty() &&
        !releaseKeyPassword.isNullOrEmpty()

    signingConfigs {
        getByName("debug") {
            val localDebugStore = file("debug.keystore")
            if (localDebugStore.isFile) {
                storeFile = localDebugStore
            }
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStore
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = (findProperty("android.enableMinifyInReleaseBuilds") as String?)?.toBoolean() ?: true
            isShrinkResources = (findProperty("android.enableShrinkResourcesInReleaseBuilds") as String?)?.toBoolean() ?: true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/*.kotlin_module",
                "/META-INF/versions/**",
                "DebugProbesKt.bin"
            )
        }
    }
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.window)

    implementation(libs.kotlinx.serialization.json)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.haze)
    implementation("io.github.kyant0:backdrop:1.0.6")
    implementation("io.github.kyant0:shapes:1.2.0")
    implementation(libs.saket.swipe)

    implementation(libs.jsoup)
    implementation(libs.zxing.core)
    implementation(libs.okhttp)

    implementation(libs.androidx.core.ktx)
    implementation(libs.google.play.services.location)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.appcompat)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

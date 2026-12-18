import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

val distribution = providers.gradleProperty("flowDistribution").orElse("github").get()
require(distribution in setOf("github", "play")) { "flowDistribution must be github or play" }
val splitReleaseAbis = providers.gradleProperty("flowSplitAbis").orNull == "true"
require(!splitReleaseAbis || !providers.gradleProperty("targetAbi").isPresent) {
    "Use flowSplitAbis or targetAbi, not both"
}
val buildCommit = providers.environmentVariable("FLOW_BUILD_COMMIT").orNull.orEmpty()
require(buildCommit.isEmpty() || buildCommit.matches(Regex("[a-fA-F0-9]{7,40}"))) {
    "FLOW_BUILD_COMMIT must be a Git commit identifier"
}

abstract class BundleAboutDocuments : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val documents: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @TaskAction
    fun bundle() {
        val directory = assets.get().asFile.resolve("about").apply { mkdirs() }
        documents.files.forEach { it.copyTo(directory.resolve(it.name), overwrite = true) }
    }
}

val bundleAboutDocuments by tasks.registering(BundleAboutDocuments::class) {
    documents.from(listOf("CHANGELOG.md", "PRIVACY.md", "THIRD_PARTY_NOTICES.md").map {
        rootProject.layout.projectDirectory.file("../$it")
    })
    assets.set(layout.buildDirectory.dir("generated/aboutAssets"))
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(bundleAboutDocuments, BundleAboutDocuments::assets)
    if (distribution == "github") {
        variant.sources.manifests.addStaticManifestFile("src/github/AndroidManifest.xml")
    }
}

android {
    namespace = "com.flowmessage"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.axeon.flowmessage"
        providers.gradleProperty("targetAbi").orNull?.let { ndk.abiFilters.add(it) }
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "1.3.1"
        buildConfigField("String", "DISTRIBUTION", "\"$distribution\"")
        buildConfigField("String", "BUILD_COMMIT", "\"$buildCommit\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    if (splitReleaseAbis) {
        splits {
            abi {
                isEnable = true
                reset()
                include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
                isUniversalApk = true
            }
        }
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
        // Compress native engines in standalone APKs. Android extracts them on install.
        jniLibs.useLegacyPackaging = true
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
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.identify)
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

import java.security.MessageDigest
import java.net.URI
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream

buildscript {
    dependencies { classpath("org.tukaani:xz:1.10") }
}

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
val internalVoices = providers.gradleProperty("internalVoiceEvaluation").orNull == "true"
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

abstract class PackAssets : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val source: DirectoryProperty
    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun pack() {
        val root = source.get().asFile
        val dest = output.get().asFile
        dest.deleteRecursively()
        root.walkTopDown().filter { it.isFile }.forEach { file ->
            val path = file.relativeTo(root).invariantSeparatorsPath
            val target = dest.resolve(path)
            target.parentFile.mkdirs()
            if (path.startsWith("fonts/") && file.extension in setOf("ttf", "otf")) {
                val hash = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                    .joinToString("") { "%02x".format(it) }
                val options = LZMA2Options(9).apply { dictSize = minOf(8388608, file.length().toInt()) }
                XZOutputStream(dest.resolve("$path.$hash.xz").outputStream().buffered(), options).use { out ->
                    file.inputStream().use { it.copyTo(out) }
                }
            } else file.copyTo(target)
        }
    }
}

val packAssets by tasks.registering(PackAssets::class) {
    source.set(layout.projectDirectory.dir("src/main/assets"))
    output.set(layout.buildDirectory.dir("generated/packedAssets"))
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(packAssets, PackAssets::output)
    variant.sources.assets?.addGeneratedSourceDirectory(bundleAboutDocuments, BundleAboutDocuments::assets)
    if (distribution == "github") {
        variant.sources.manifests.addStaticManifestFile("src/github/AndroidManifest.xml")
    }
}

android {
    sourceSets.getByName("main").assets.setSrcDirs(emptyList<String>())
    androidResources.noCompress += "xz"
    namespace = "com.flowmessage"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.axeon.flowmessage"
        providers.gradleProperty("targetAbi").orNull?.let { ndk.abiFilters.add(it) }
        minSdk = 26
        targetSdk = 36
        versionCode = 12
        versionName = "1.4.0"
        buildConfigField("boolean", "INTERNAL_VOICES", internalVoices.toString())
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
        if (providers.gradleProperty("voiceProfile").orNull == "true") {
            getByName("debug") {
                isDebuggable = false
                isProfileable = true
            }
        }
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
        jniLibs.excludes += setOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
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

androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    if (!internalVoices) {
        variant.packaging.jniLibs.excludes.add("**/libsherpa-onnx-jni.so")
        variant.packaging.jniLibs.excludes.add("**/libonnxruntime.so")
    }
}

val sherpaArchive = layout.buildDirectory.file("voices/sherpa-static.aar")
val verifySherpa by tasks.registering {
    outputs.file(sherpaArchive)
    outputs.upToDateWhen { false }
    doLast {
        val archive = outputs.files.singleFile
        val expected = "9f065fe6f2cab09fd48eaa580097293e077637ad53a5e89c5c58a36509386ac7"
        fun valid(file: File) = file.isFile && MessageDigest.getInstance("SHA-256")
            .digest(file.readBytes()).joinToString("") { "%02x".format(it) } == expected
        if (!valid(archive)) {
            archive.parentFile.mkdirs()
            val part = archive.resolveSibling("sherpa.part")
            URI("https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.13.3/sherpa-onnx-static-link-onnxruntime-1.13.3.aar")
                .toURL().openStream().use { input -> part.outputStream().use { input.copyTo(it) } }
            check(valid(part)) { "Invalid Sherpa AAR checksum" }
            part.copyTo(archive, overwrite = true)
            part.delete()
        }
    }
}

dependencies {
    implementation("org.tukaani:xz:1.10")
    implementation(files(sherpaArchive).builtBy(verifySherpa))
    implementation("org.apache.commons:commons-compress:1.28.0")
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

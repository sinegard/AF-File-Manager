import java.util.zip.ZipFile
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseStorePath = providers.environmentVariable("AF_KEYSTORE_PATH").orNull
val releaseStorePassword = providers.environmentVariable("AF_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("AF_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("AF_KEY_PASSWORD").orNull
val hasReleaseSigning = listOf(releaseStorePath, releaseStorePassword, releaseKeyAlias, releaseKeyPassword).all { !it.isNullOrBlank() }
val testOptimizedRelease = providers.gradleProperty("afTestOptimizedRelease").orNull.toBoolean()
// Opt-in disposable package for optimized checks without replacing a signed user app.
val testIsolatedBenchmark = providers.gradleProperty("afTestIsolatedBenchmark").orNull.toBoolean()
val targetAbi = providers.gradleProperty("afTargetAbi").orNull

android {
    namespace = "com.affilemanager.app"
    compileSdk = 37
    ndkVersion = "27.3.13750724"
    testBuildType = when {
        testIsolatedBenchmark -> "benchmark"
        testOptimizedRelease -> "release"
        else -> "debug"
    }

    // Language changes are local and must work without downloading new resource splits.
    bundle {
        language { enableSplit = false }
    }

    defaultConfig {
        applicationId = "com.affilemanager.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 81
        versionName = "0.53.0"

        buildConfigField("String", "UPDATE_REPOSITORY", "\"sinegard/AF-File-Manager\"")

        testInstrumentationRunner = if (testOptimizedRelease || testIsolatedBenchmark) {
            "com.affilemanager.app.network.OptimizedSftpInstrumentation"
        } else {
            "com.affilemanager.app.SelfContainedTestRunner"
        }
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
        testProguardFiles("test-proguard-rules.pro")
        vectorDrawables.useSupportLibrary = true

        ndk {
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            targetAbi?.let { selected ->
                require(selected in abiFilters) { "Unsupported AF target ABI: $selected" }
                abiFilters.retainAll(setOf(selected))
            }
        }
    }

    externalNativeBuild {
        ndkBuild {
            path = file("src/main/cpp/Android.mk")
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(requireNotNull(releaseStorePath))
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
        create("benchmark") {
            initWith(getByName("release"))
            if (testIsolatedBenchmark) applicationIdSuffix = ".validation"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
            proguardFiles("benchmark-proguard-rules.pro")
        }
        create("profile") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
            // Human-readable Baseline Profile rules must retain the app's real
            // class and method names. Performance measurements still use the
            // separately minified benchmark variant above.
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }

    packaging {
        jniLibs.useLegacyPackaging = true
        jniLibs.keepDebugSymbols += "**/libcloudflared.so"
        jniLibs.keepDebugSymbols += setOf("**/libffmpeg-cli.so", "**/libffprobe-cli.so", "**/libafmediaexec.so")
        resources.excludes += setOf(
            "META-INF/DEPENDENCIES",
            "META-INF/LICENSE*",
            "META-INF/NOTICE*",
            "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
        )
    }

    testOptions {
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
        unitTests.all {
            it.useJUnit()
            // Keep resource-intensive crypto scenarios independent of earlier test garbage/state.
            // This changes process isolation, not the test heap or the app's memory admission rules.
            it.forkEvery = 1
            it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }

    sourceSets.getByName("profile").apply {
        java.directories.add("src/benchmark/java")
        kotlin.directories.add("src/benchmark/java")
        manifest.srcFile("src/benchmark/AndroidManifest.xml")
    }
    sourceSets.getByName("main").apply {
        jniLibs.directories.add(layout.buildDirectory.dir("generated/media-export/jniLibs").get().asFile.path)
        assets.directories.add(layout.buildDirectory.dir("generated/media-export/assets").get().asFile.path)
    }
}

val launcherTriples=mapOf("arm64-v8a" to "aarch64-linux-android", "armeabi-v7a" to "armv7a-linux-androideabi", "x86_64" to "x86_64-linux-android", "x86" to "i686-linux-android")
val mediaLaunchers=launcherTriples.map { (abi,triple) ->
    tasks.register<Exec>("buildMediaLauncher${abi.replace("-", "").replace("_", "")}") {
        val windows=System.getProperty("os.name").startsWith("Windows")
        val ndk=androidComponents.sdkComponents.sdkDirectory.get().asFile.resolve("ndk/27.3.13750724")
        val compiler=ndk.resolve("toolchains/llvm/prebuilt/${if(windows)"windows-x86_64" else "linux-x86_64"}/bin/${triple}26-clang${if(windows)".cmd" else ""}")
        val output=layout.buildDirectory.file("generated/media-launcher/jniLibs/$abi/libafmediaexec.so").get().asFile
        inputs.file("src/main/cpp/media_exec.c"); outputs.file(output)
        doFirst { output.parentFile.mkdirs() }
        commandLine(listOf(compiler.path,"-std=c11","-O2","-Wall","-Wextra","-Werror","-fPIE","-pie","-Wl,-z,max-page-size=16384",file("src/main/cpp/media_exec.c").path,"-o",output.path))
    }
}
android.sourceSets.getByName("main").jniLibs.directories.add(layout.buildDirectory.dir("generated/media-launcher/jniLibs").get().asFile.path)
tasks.register("verifyMediaExportPayload") {
    dependsOn(mediaLaunchers)
    group = "verification"
    description = "Rejects missing or changed source-built media tools before packaging."
    doLast {
        val root=layout.buildDirectory.dir("generated/media-export").get().asFile
        check(root.resolve("stage.json").isFile) { "Stage the verified media payload; see docs/MEDIA_EXPORT.md" }
        val identity=root.resolve("stage.json").readText()
        val files=Regex("\\\"path\\\"\\s*:\\s*\\\"(jniLibs/[^\\\"]+)\\\"\\s*,\\s*\\\"sha256\\\"\\s*:\\s*\\\"([a-f0-9]{64})\\\"").findAll(identity).toList()
        check(files.size==32) { "Incomplete four-ABI media payload" }
        files.forEach { item ->
            val file=root.resolve(item.groupValues[1])
            check(file.isFile && MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }==item.groupValues[2]) { "Media payload differs: ${item.groupValues[1]}" }
        }
    }
}
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("NativeLibs") }.configureEach { dependsOn("verifyMediaExportPayload") }
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("JniLibFolders") }.configureEach { dependsOn("verifyMediaExportPayload") }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.06.00")

    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.biometric:biometric:1.4.0")
    implementation("androidx.fragment:fragment-ktx:1.9.1")
    implementation("androidx.exifinterface:exifinterface:1.4.2")
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.connectbot:termlib:0.1.0")

    // Optional on-device media editing. Keep the Media3 family on one exact version.
    val media3Version = "1.11.1"
    implementation("androidx.media3:media3-transformer:$media3Version")
    implementation("androidx.media3:media3-effect:$media3Version")
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-inspector-frame:$media3Version")

    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("com.github.topjohnwu.libsu:core:6.0.0")
    implementation("com.github.topjohnwu.libsu:service:6.0.0")
    implementation("com.github.topjohnwu.libsu:nio:6.0.0")

    implementation("com.github.mwiede:jsch:2.28.9")
    implementation("com.hierynomus:smbj:0.15.0")
    implementation("commons-net:commons-net:3.13.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("com.squareup.okhttp3:okhttp-tls:5.5.1")
    // Already in the locked runtime via SMBJ. Use the ASN.1 types directly for locale-neutral TLS dates.
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    constraints {
        implementation("com.google.guava:guava:33.8.0-android")
    }
    implementation("com.google.zxing:core:3.5.4")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.tukaani:xz:1.12")
    // 2.12.0 removed levels 0, 2, 4, 6, 7 and 8. AF exposes every level, including AES ZIPs.
    implementation("net.lingala.zip4j:zip4j:2.11.6")
    // Offline streaming vaults; passwords and derived keys never enter persistent keysets.
    implementation("com.google.crypto.tink:tink-android:1.24.0")
    implementation("com.github.junrar:junrar:8.1.2")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") {
        // Visual signatures do not use CMS or encrypted-PDF support. Keeping
        // those optional crypto providers out avoids adding an unrelated,
        // privileged-looking dependency surface to a local file operation.
        exclude(group = "org.bouncycastle", module = "bcprov-jdk15to18")
        exclude(group = "org.bouncycastle", module = "bcpkix-jdk15to18")
        exclude(group = "org.bouncycastle", module = "bcutil-jdk15to18")
    }

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20260814")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    androidTestImplementation("androidx.test:core-ktx:1.7.0")
    androidTestImplementation("androidx.test.ext:junit-ktx:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestUtil("androidx.test:orchestrator:1.6.1")
}

tasks.register("verifyReleaseDynamicRuntimeClasses") {
    group = "verification"
    description = "Checks runtime-resolved classes in the exact optimized release APK."
    dependsOn("assembleRelease")

    doLast {
        val releaseOutputDirectory = layout.buildDirectory.dir("outputs/apk/release").get().asFile
        val outputMetadata = releaseOutputDirectory.resolve("output-metadata.json")
        val outputFileName = outputMetadata
            .takeIf { it.isFile }
            ?.readText()
            ?.let { Regex("\\\"outputFile\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"").find(it)?.groupValues?.get(1) }
        val releaseApk = outputFileName?.let(releaseOutputDirectory::resolve)
            ?: releaseOutputDirectory.resolve("app-release.apk")
        check(releaseApk.isFile && releaseApk.length() > 0L) {
            "Optimized release APK was not produced: ${releaseApk.absolutePath}"
        }

        val requiredDescriptors = listOf(
            "Lcom/affilemanager/app/network/SftpRuntimeVerifier;",
            "Lcom/affilemanager/app/network/WebDavRuntimeVerifier;",
            "Lcom/affilemanager/app/terminal/PrivilegedTerminalRuntimeVerifier;",
            "Lcom/affilemanager/app/terminal/LocalPtyNative;",
            "Lcom/affilemanager/app/advanced/ShizukuFileService;",
            "Lcom/affilemanager/app/advanced/RootFileService;",
            "Lcom/jcraft/jsch/JSchException;",
            "Lcom/jcraft/jsch/UserAuthPassword;",
            "Lcom/jcraft/jsch/DH25519;",
            "Lcom/jcraft/jsch/jce/AES256CTR;",
            "Lcom/jcraft/jsch/jce/SignatureEd25519;",
            "Lorg/connectbot/terminal/CellRun;",
            "Lorg/connectbot/terminal/ScreenCell;",
        )
        val dexContents = ZipFile(releaseApk).use { archive ->
            archive.entries().asSequence()
                .filter { !it.isDirectory && it.name.matches(Regex("classes\\d*\\.dex")) }
                .map { entry -> archive.getInputStream(entry).use { it.readBytes() } }
                .toList()
        }
        check(dexContents.isNotEmpty()) { "Release APK contains no DEX files" }

        fun ByteArray.containsBytes(needle: ByteArray): Boolean {
            if (needle.isEmpty()) return true
            if (needle.size > size) return false
            for (offset in 0..size - needle.size) {
                var matches = true
                for (index in needle.indices) {
                    if (this[offset + index] != needle[index]) {
                        matches = false
                        break
                    }
                }
                if (matches) return true
            }
            return false
        }

        val missing = requiredDescriptors.filterNot { descriptor ->
            val encoded = descriptor.toByteArray(Charsets.US_ASCII)
            dexContents.any { it.containsBytes(encoded) }
        }
        check(missing.isEmpty()) {
            "Optimized release APK is missing runtime-resolved classes: ${missing.joinToString()}"
        }

        val seedsFile = layout.buildDirectory.file("outputs/mapping/release/seeds.txt").get().asFile
        check(seedsFile.isFile) {
            "R8 seeds were not produced for the optimized release: ${seedsFile.absolutePath}"
        }
        val keptMembers = seedsFile.readLines().toHashSet()
        val nativeFieldContracts = mapOf(
            "org.connectbot.terminal.CellRun" to listOf(
                "int fgRed",
                "int fgGreen",
                "int fgBlue",
                "int bgRed",
                "int bgGreen",
                "int bgBlue",
                "boolean bold",
                "int underline",
                "boolean italic",
                "boolean blink",
                "boolean reverse",
                "boolean strike",
                "int font",
                "boolean dwl",
                "int dhl",
                "char[] chars",
                "int runLength",
            ),
            "org.connectbot.terminal.ScreenCell" to listOf(
                "char char",
                "java.util.List combiningChars",
                "int fgRed",
                "int fgGreen",
                "int fgBlue",
                "int bgRed",
                "int bgGreen",
                "int bgBlue",
                "boolean bold",
                "boolean italic",
                "int underline",
                "boolean reverse",
                "boolean strike",
                "int width",
            ),
        )
        val missingNativeFields = nativeFieldContracts.flatMap { (className, fieldSignatures) ->
            fieldSignatures.map { "$className: $it" }.filterNot(keptMembers::contains)
        }
        check(missingNativeFields.isEmpty()) {
            "Optimized release does not preserve termlib JNI fields: ${missingNativeFields.joinToString()}"
        }
    }
}

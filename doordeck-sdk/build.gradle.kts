import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJsCompile
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest
import com.codingfeline.buildkonfig.compiler.FieldSpec.Type.STRING
import com.vanniktech.maven.publish.DeploymentValidation
import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.tasks.CInteropProcess
import org.jetbrains.kotlin.konan.target.KonanTarget
import java.io.ByteArrayInputStream

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.multiplatform.library)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.buildkonfig)
    alias(libs.plugins.vanniktech.maven.publish)
}

private sealed class PublishData(
    val title: String = "Doordeck Headless SDK",
    val description: String = "The official Doordeck SDK for Kotlin Multiplatform",
    val repository: String = "https://github.com/doordeck/doordeck-headless-sdk",
    val issues: String = "$repository/issues",
    val gitRepository: String = "$repository.git",
    val author: String = "Doordeck Limited",
    val authorEmail: String = "development@doordeck.com",
    val authorRepository: String = "https://github.com/doordeck",
    val authorHomepage: String = "https://www.doordeck.com",
    val licenseType: String = "Apache-2.0",
    val licenseUrl: String = "$repository/blob/main/LICENSE"
)

private data class NpmPublishData(
    val packageName: String = "@doordeck/doordeck-headless-sdk",
    val keywords: List<String> = listOf("doordeck", "sdk", "javascript", "access control")
): PublishData()

private data class SpmPublishData(
    val packageName: String = "DoordeckSDK",
    val vendoredFrameworks: String = "$packageName.xcframework",
    val bundleId: String = "com.doordeck.$packageName"
): PublishData()

private data class MavenPublishData(
    val groupId: String = "com.doordeck.headless.sdk",
    val artifactId: String = "doordeck-sdk"
) : PublishData()

private data class NugetPublishData(
    val packageName: String = "Doordeck.Headless.Sdk",
    val tags: List<String> = listOf("doordeck", "access control")
) : PublishData()

private data class PyPiPublishData(
    val packageName: String = "doordeck_headless_sdk",
    val keywords: List<String> = listOf("doordeck", "sdk", "access control")
) : PublishData()

private val npmPublish = NpmPublishData()
private val spmPublish = SpmPublishData()
private val mavenPublish = MavenPublishData()
private val nugetPublish = NugetPublishData()
private val pypiPublish = PyPiPublishData()

private val isMacHost = System.getProperty("os.name")
    .startsWith("Mac", ignoreCase = true)

data class AppleMinVersions(
    val ios: Int,
    val macos: Int,
    val watchos: Int,
)

kotlin {
    applyDefaultHierarchyTemplate()
    jvm()
    android {
        namespace = "com.doordeck.multiplatform.sdk"
        compileSdk = libs.versions.android.compile.sdk.get().toInt()
        minSdk = libs.versions.android.min.sdk.get().toInt()
        withJava()
        withHostTest {}
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_1_8)
        }
    }

    val minVersions = AppleMinVersions(
        ios = libs.versions.ios.min.sdk.get().toInt(),
        macos = libs.versions.macos.min.sdk.get().toInt(),
        watchos = libs.versions.watchos.min.sdk.get().toInt(),
    )

    val xcf = XCFramework(spmPublish.packageName)
    val appleTargets = listOf(
        iosArm64(), iosSimulatorArm64(),                                // iOS
        macosArm64(),                                                   // macOS
        watchosArm64(), watchosDeviceArm64(), watchosSimulatorArm64()   // watchOS
    )

    appleTargets.forEach {
        it.binaries.framework {
            baseName = spmPublish.packageName
            binaryOption("bundleId", spmPublish.bundleId)
            xcf.add(this)
        }
        if (isMacHost) {
            configureSwiftBridge(it, minVersions)
        }
    }

    mingwX64 {
        binaries {
            // Only generate the release artifact.
            sharedLib(listOf(NativeBuildType.RELEASE)) {
                baseName = nugetPublish.packageName
            }
        }
    }

    js {
        outputModuleName = "doordeck-sdk"
        useCommonJs()
        nodejs {
            testTask {
                useMocha {
                    timeout = "60s"
                }
            }
        }
        browser {
            testTask {
                useKarma {
                    useChromeHeadless()
                }
            }
            webpackTask {
                mainOutputFileName = "doordeck-sdk.js"
            }
        }
        binaries.library()
        binaries.executable()
        generateTypeScriptDefinitions()

        compilerOptions {
            freeCompilerArgs.add("-Xes-long-as-bigint")
            freeCompilerArgs.add("-XXLanguage:+JsAllowLongInExportedDeclarations")
            freeCompilerArgs.add("-XXLanguage:+JsAllowExportingSuspendFunctions")
        }

        // Add the necessary fields to the package.json file
        compilations["main"].packageJson {
            name = npmPublish.packageName
            customField("homepage", npmPublish.authorHomepage)
            customField("license", npmPublish.licenseType)
            customField("author", mapOf("name" to npmPublish.author))
            customField("keywords", npmPublish.keywords)
            customField("bugs", mapOf("url" to npmPublish.issues))
            customField("repository", mapOf("type" to "git", "url" to "git+${npmPublish.gitRepository}"))
        }
    }

    sourceSets {
        all {
            // Remove the warning about using expect/actual in interfaces
            compilerOptions {
                freeCompilerArgs.add("-Xexpect-actual-classes")
            }
            // Remove the warnings from the experimental kotlin features
            languageSettings.apply {
                optIn("kotlin.io.encoding.ExperimentalEncodingApi")
                optIn("kotlin.js.ExperimentalJsExport")
                optIn("kotlin.ExperimentalUnsignedTypes")
                optIn("kotlinx.coroutines.DelicateCoroutinesApi")
                optIn("kotlinx.serialization.ExperimentalSerializationApi")
                optIn("kotlin.uuid.ExperimentalUuidApi")
                optIn("com.russhwolf.settings.ExperimentalSettingsImplementation")
                optIn("kotlinx.cinterop.ExperimentalForeignApi")
                optIn("kotlinx.cinterop.BetaInteropApi")
                optIn("kotlinx.cinterop.UnsafeNumber")
                optIn("kotlin.experimental.ExperimentalNativeApi")
                optIn("kotlin.time.ExperimentalTime")
                optIn("kotlin.js.ExperimentalJsCollectionsApi")
                optIn("kotlin.js.ExperimentalWasmJsInterop")
                optIn("kotlin.experimental.ExperimentalObjCRefinement")
                optIn("io.ktor.utils.io.InternalAPI")
            }
        }

        commonMain.dependencies {
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.logging)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.encoding)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.properties)
            implementation(libs.multiplatform.settings)
            implementation(libs.indispensable.asn1)
            implementation(libs.kermit.logger)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlin.coroutines.test)
            implementation(libs.ktor.client.mock)
        }

        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.security.crypto)
            implementation(libs.bouncy.castle)
            implementation(libs.nimbus.jose.jwt)
        }

        appleMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }

        jvmMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.nimbus.jose.jwt)
        }

        jsMain.dependencies {
            implementation(libs.ktor.client.js)
            implementation(npm("libsodium-wrappers-sumo", libs.versions.libsodium.sumo.get()))
            implementation(npm("asn1js", libs.versions.asn1js.get()))
            implementation(npm("pkijs", libs.versions.pkijs.get()))
            implementation(npm("ws", "8.21.0"))
        }

        mingwMain.dependencies {
            implementation(libs.ktor.client.winhttp)
            implementation(libs.libsodium.bindings.mingwx64)
        }
    }

    // Override konan properties: https://github.com/JetBrains/kotlin/blob/master/kotlin-native/konan/konan.properties
    targets.withType<KotlinNativeTarget> {
        compilations["main"].compileTaskProvider.configure {
            compilerOptions {
                val overrides = listOf(
                    "osVersionMin.ios_arm64=${minVersions.ios}.0",
                    "osVersionMin.ios_simulator_arm64=${minVersions.ios}.0",
                    "osVersionMin.macos_arm64=${minVersions.macos}.0",
                    "osVersionMin.watchos_arm64=${minVersions.watchos}.0",
                    "osVersionMin.watchos_device_arm64=${maxOf(minVersions.watchos, 10)}.0",
                    "osVersionMin.watchos_simulator_arm64=${minVersions.watchos}.0",
                ).joinToString(";")
                freeCompilerArgs.add("-Xoverride-konan-properties=$overrides")
            }
        }
    }
}

// Generates a version file containing the project version as a constant
buildkonfig {
    packageName = "com.doordeck.multiplatform.sdk"
    objectName = "ProjectVersion"
    defaultConfigs {
        buildConfigField(STRING, "VERSION", "${project.version}")
    }
}

mavenPublishing {
    publishToMavenCentral(
        automaticRelease = true,
        validateDeployment = DeploymentValidation.VALIDATED,
    )
    signAllPublications()
    coordinates(groupId = mavenPublish.groupId, artifactId = mavenPublish.artifactId, version = "${project.version}")
    pom {
        name = mavenPublish.title
        inceptionYear = "2024"
        description = mavenPublish.description
        url = mavenPublish.repository
        licenses {
            license {
                name = mavenPublish.licenseType
                url = mavenPublish.licenseUrl
            }
        }
        issueManagement {
            system = "Github"
            url = mavenPublish.issues
        }
        developers {
            developer {
                id = "doordeck"
                name = mavenPublish.author
                url = mavenPublish.authorRepository
            }
            organization {
                name = mavenPublish.author
                url = mavenPublish.authorRepository
            }
        }
        scm {
            url = mavenPublish.repository
            connection = "scm:git:git://github.com/doordeck/doordeck-headless-sdk.git"
            developerConnection = "scm:git:ssh://git@github.com/doordeck/doordeck-headless-sdk.git"
        }
    }
}

// Display the test log events at all the platforms
tasks.withType<AbstractTestTask>().configureEach {
    testLogging {
        events = setOf(TestLogEvent.STARTED, TestLogEvent.PASSED, TestLogEvent.SKIPPED, TestLogEvent.FAILED, TestLogEvent.STANDARD_OUT, TestLogEvent.STANDARD_ERROR)
    }
}

/**
 * Simulator runtimes the Kotlin/Native test tasks run on. [runtimeId] is the platform segment of the CoreSimulator
 * runtime identifier, e.g. `com.apple.CoreSimulator.SimRuntime.iOS-18-2` or `com.apple.CoreSimulator.SimRuntime.watchOS-11-2`.
 */
private enum class SimulatorRuntime(val runtimeId: String, private val testTaskPrefix: String) {
    IOS("iOS", "ios"),
    WATCHOS("watchOS", "watchos");

    val displayName: String get() = name.lowercase().replaceFirstChar(Char::titlecase)

    companion object {
        fun forTestTask(taskName: String): SimulatorRuntime = entries.firstOrNull { taskName.startsWith(it.testTaskPrefix) }
            ?: error("Unknown simulator runtime for task '$taskName'")
    }
}

/**
 * Resolves the UDID of the simulator used for [runtime]: an already booted device if there is one, otherwise the
 * first available device of the newest installed runtime. Evaluated lazily, so `xcrun` only runs when a simulator
 * test task actually executes.
 */
private fun Project.simulatorDevice(runtime: SimulatorRuntime): Provider<String> =
    providers.exec { commandLine("xcrun", "simctl", "list", "devices", "available", "-j") }
        .standardOutput.asText.map { json ->
            val devicesByRuntime = (JsonSlurper().parseText(json) as? Map<*, *>)?.get("devices") as? Map<*, *>
                ?: emptyMap<Any, Any>()
            val candidates = devicesByRuntime.entries
                .asSequence()
                .filter { (it.key as? String)?.contains(".SimRuntime.${runtime.runtimeId}-") == true }
                .sortedByDescending { it.key as String } // Newest runtime first
                .flatMap { (it.value as? List<*>).orEmpty() }
                .filterIsInstance<Map<*, *>>()
                .filter { it["isAvailable"] == true }
                .toList()
            val device = candidates.firstOrNull { it["state"] == "Booted" }
                ?: candidates.firstOrNull()
                ?: error("No available ${runtime.runtimeId} simulator found, install one with Xcode")
            device["udid"] as? String ?: error("Simulator entry without UDID: $device")
        }

/**
 * Kotlin/Native runs simulator tests with `simctl spawn --standalone`, which starts the test binary without the
 * services of a booted simulator. In that mode the system trust store is unavailable and every HTTPS request fails
 * with `NSURLErrorDomain -1202` (see https://youtrack.jetbrains.com/issue/KT-38317). Running the tests in a booted
 * simulator instead gives them regular certificate validation, so no trust relaxation is needed in the SDK.
 */
if (isMacHost) {
    val simulators = SimulatorRuntime.entries.associateWith { runtime ->
        val device = simulatorDevice(runtime)
        val boot = tasks.register<Exec>("boot${runtime.displayName}Simulator") {
            description = "Boots the ${runtime.runtimeId} simulator used by the Kotlin/Native tests"
            inputs.property("device", device)
            // `bootstatus -b` boots the device when needed and blocks until it is ready; it is a no-op if already booted
            commandLine("xcrun", "simctl", "bootstatus")
            argumentProviders.add { listOf(device.get(), "-b") }
        }
        device to boot
    }

    tasks.withType<KotlinNativeSimulatorTest>().configureEach {
        val (simulator, boot) = simulators.getValue(SimulatorRuntime.forTestTask(name))
        dependsOn(boot)
        standalone.set(false)
        device.set(simulator)
    }
}

// Propagate env variables to the apple simulators
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    listOf(
        "TEST_ENV_VAR",
        "TEST_MAIN_USER_PASSWORD",
        "TEST_MAIN_USER_PRIVATE_KEY",
        "FUSION_INTEGRATIONS"
    ).forEach {
        System.getenv(it)?.let { env ->
            environment("SIMCTL_CHILD_$it", env)
        }
    }
}

tasks.named("jsBrowserProductionLibraryDistribution").configure {
    doLast {
        // Specify the directory where the package is generated
        val publishDir = rootProject.layout.buildDirectory.dir("js/packages/doordeck-sdk")
        // Copy the README file from the root project into the package folder
        copy {
            from(rootProject.layout.projectDirectory.file("README.md"))
            into(publishDir.get().asFile)
        }
    }
}

tasks.register<Zip>("zipXCFramework") {
    from("build/XCFrameworks/release")
    archiveFileName.set("${spmPublish.vendoredFrameworks}.zip")
    destinationDirectory.set(file("."))
    include("**/*")
}

tasks.named("assemble${spmPublish.packageName}ReleaseXCFramework").configure {
    finalizedBy("zipXCFramework")
}

// Disable source map generation
tasks.withType<KotlinJsCompile>().configureEach {
    compilerOptions {
        sourceMap = false
    }
}

tasks.register("csharpPack").configure {
    doLast {
        // Create output directory
        val outputDir = file("$projectDir/build/bin/mingwX64/csharp")
        mkdir(outputDir)
        // Copy readme
        copy {
            from(rootProject.layout.projectDirectory.file("README.md"))
            into(outputDir)
        }
        // Copy csproj
        copy {
            from(file("$projectDir/src/mingwMain/resources/csharp/Doordeck.Headless.Sdk.csproj"))
            into(outputDir)
            filter { line ->
                line.replace("VERSION_PLACEHOLDER", "${project.version}")
                    .replace("AUTHORS_PLACEHOLDER", nugetPublish.author)
                    .replace("DESCRIPTION_PLACEHOLDER", nugetPublish.description)
                    .replace("PROJECT_URL_PLACEHOLDER", nugetPublish.authorHomepage)
                    .replace("REPOSITORY_URL_PLACEHOLDER", nugetPublish.gitRepository)
                    .replace("TAGS_PLACEHOLDER", nugetPublish.tags.joinToString(";"))
                    .replace("LICENSE_PLACEHOLDER", nugetPublish.licenseType)
            }
        }
        // Copy csharp resources
        copy {
            from(file("$projectDir/src/mingwMain/resources/csharp"))
            into(file("$outputDir/${nugetPublish.packageName}"))
            include("**/*.cs")
        }
    }
}

tasks.register("pythonPack").configure {
    doLast {
        // Create output directory
        val outputDir = file("$projectDir/build/bin/mingwX64/python")
        mkdir(outputDir)
        // Copy README & LICENSE
        copy {
            from(rootProject.layout.projectDirectory.file("LICENSE"))
            from(rootProject.layout.projectDirectory.file("README.md"))
            into(outputDir)
        }
        // Copy the python package
        copy {
            from(file("$projectDir/src/mingwMain/resources/python/${pypiPublish.packageName}"))
            into(file("$outputDir/src/${pypiPublish.packageName}"))
            include("**/*.py")
        }
        // Copy mingwX64 dll
        copy {
            from(file("$projectDir/build/bin/mingwX64/releaseShared/${nugetPublish.packageName}.dll"))
            into(file("$outputDir/src/${pypiPublish.packageName}"))
        }
    }
}

/**
 * Generates the .toml file, which is required to run the python build command
 */
tasks.register("generateTomlFile").configure {
    doLast {
        // Define the output folder
        val outputDir = file("$projectDir/build/bin/mingwX64/python")
        // Create pyproject file
        val setupFile = file("$outputDir/pyproject.toml")
        setupFile.writeText(pypiTemplate.trim())
    }
}

val pypiTemplate = """
[build-system]
requires = ["setuptools"]
build-backend = "setuptools.build_meta"
[project]
name = "${pypiPublish.packageName}"
version = "${project.version}"
description = "${pypiPublish.description}"
readme = "README.md"
requires-python = ">=3.10"
license = { file = "LICENSE" }
keywords = [${pypiPublish.keywords.joinToString(separator = ", ") { "\"$it\"" }}]
authors = [{ name = "${pypiPublish.author}", email = "${pypiPublish.authorEmail}" }]
classifiers = [
  "Development Status :: 3 - Alpha",
  "Programming Language :: Python :: 3.10",
  "Programming Language :: Python :: 3.11",
  "Programming Language :: Python :: 3.12",
  "Programming Language :: Python :: 3.13",
  "Programming Language :: Python :: 3.14",
  "Operating System :: Microsoft :: Windows",
]
[project.urls]
"Homepage" = "${pypiPublish.authorHomepage}"
"Source" = "${pypiPublish.gitRepository}"
"Issue tracker" = "${pypiPublish.issues}"
[tool.setuptools]
package-data = { "${pypiPublish.packageName}" = ["${nugetPublish.packageName}.dll"] }
""".trimIndent()

private data class SwiftTarget(val sdk: String, val triple: String)

private fun swiftTargetFor(t: KotlinNativeTarget, v: AppleMinVersions) = when (t.konanTarget) {
    KonanTarget.IOS_ARM64               -> SwiftTarget("iphoneos",       "arm64-apple-ios${v.ios}.0")
    KonanTarget.IOS_SIMULATOR_ARM64     -> SwiftTarget("iphonesimulator","arm64-apple-ios${v.ios}.0-simulator")
    KonanTarget.MACOS_ARM64             -> SwiftTarget("macosx",         "arm64-apple-macos${v.macos}.0")
    KonanTarget.WATCHOS_ARM64           -> SwiftTarget("watchos",        "arm64_32-apple-watchos${v.watchos}.0")
    KonanTarget.WATCHOS_DEVICE_ARM64    -> SwiftTarget("watchos",        "arm64-apple-watchos${maxOf(v.watchos,10)}.0")
    KonanTarget.WATCHOS_SIMULATOR_ARM64 -> SwiftTarget("watchsimulator", "arm64-apple-watchos${v.watchos}.0-simulator")
    else -> error("Unsupported Apple target: ${t.konanTarget}")
}

private fun Project.configureSwiftBridge(target: KotlinNativeTarget, v: AppleMinVersions) {
    val spec   = swiftTargetFor(target, v)
    val module = "KCryptoKit"
    val src    = layout.projectDirectory.file("native/$module/$module.swift")
    val outDir = layout.buildDirectory.dir("kcryptokit/${target.name}")

    val compile = tasks.register<Exec>("compileSwift${target.name.replaceFirstChar(Char::titlecase)}") {
        val out       = outDir.get().asFile
        val header    = File(out, "$module-Swift.h")
        val lib       = File(out, "lib$module.a")
        val modulemap = File(out, "module.modulemap")
        val def       = File(out, "$module.def")

        inputs.file(src)
        inputs.property("triple", spec.triple)
        outputs.files(header, lib, modulemap, def)

        doFirst { out.mkdirs() }
        standardInput = ByteArrayInputStream(ByteArray(0))
        commandLine(
            "xcrun", "--sdk", spec.sdk, "swiftc",
            "-emit-library", "-static",
            "-emit-module", "-emit-module-path", File(out, "$module.swiftmodule").absolutePath,
            "-emit-objc-header", "-emit-objc-header-path", header.absolutePath,
            "-parse-as-library", "-swift-version", "5",
            "-runtime-compatibility-version", "none",
            "-target", spec.triple,
            "-o", lib.absolutePath,
            src.asFile.absolutePath,
        )
        doLast {
            modulemap.writeText("module $module {\n    header \"$module-Swift.h\"\n    export *\n}\n")
            def.writeText("""
                  language = Objective-C
                  package = com.doordeck.multiplatform.sdk.kcryptokit
                  modules = $module
                  staticLibraries = lib$module.a
                  libraryPaths = "${out.absolutePath}"
                  compilerOpts = -fmodules -I"${out.absolutePath}"
                  linkerOpts = -L/usr/lib/swift -framework CryptoKit
              """.trimIndent())
        }
    }

    target.compilations.getByName("main") {
        val interop = cinterops.create(module) { defFile(outDir.get().file("$module.def").asFile) }
        tasks.named<CInteropProcess>(interop.interopProcessingTaskName) { dependsOn(compile) }
    }
}
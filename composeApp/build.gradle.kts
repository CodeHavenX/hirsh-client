import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import org.gradle.api.attributes.java.TargetJvmVersion
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.detekt)
    alias(libs.plugins.roborazzi)
}

// ComposablePreviewScanner (used by Roborazzi's desktop preview screenshot tests) publishes
// JVM 17 metadata, so the desktop target's compile output and test classpath must request 17.
tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Used by the expect/actual Preview alias in ui/preview/Preview.kt (still Beta in Kotlin 2.4.20),
// across every platform's compile task (JVM, JS/Wasm, Native, metadata).
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
}

afterEvaluate {
    // 21, not 17: cmp-bridge-driver (ui/e2e/, now under desktopIntegrationTest -- see below) only
    // publishes JVM 21+ metadata, while this compilation associates with desktop main's JVM 17
    // target. Gradle's TargetJvmVersion compatibility rule accepts a producer's target <= the
    // consumer's request, so requesting 21 keeps both resolvable (17 <= 21) rather than requiring
    // an exact match.
    listOf("desktopIntegrationTestCompileClasspath", "desktopIntegrationTestRuntimeClasspath").forEach { name ->
        configurations.named(name) {
            attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 21)
        }
    }
}

kotlin {
    androidTarget {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("composeApp")
        browser {
            commonWebpackConfig {
                outputFileName = "composeApp.js"
                // webpack-dev-server's default 8080 is the backend's own port (HISS-671). The
                // backend allows exactly one browser origin, so run it with
                // CORS_ALLOWED_ORIGIN=http://localhost:3000 for local web dev -- see README.
                devServer = (devServer ?: KotlinWebpackConfig.DevServer()).apply { port = 3000 }
            }
        }
        binaries.executable()
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        val desktopMain by getting

        androidMain.dependencies {
            implementation("org.jetbrains.compose.ui:ui-tooling-preview:1.13.0")
            implementation(libs.androidx.activityCompose)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.koin.android)
        }
        commonMain.dependencies {
            implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
            implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
            implementation("org.jetbrains.compose.material3:material3:1.9.0")
            implementation("org.jetbrains.compose.ui:ui:1.13.0")
            implementation("org.jetbrains.compose.ui:ui-backhandler:1.13.0")
            implementation("org.jetbrains.compose.components:components-resources:1.13.0")
            implementation("org.jetbrains.compose.ui:ui-tooling-preview:1.13.0")

            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.navigation.compose)

            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)

            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)

            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.client.logging)
            implementation(libs.ktor.serialization.kotlinxJson)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.turbine)
            implementation(libs.ktor.client.mock)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.ktor.client.cio)
            implementation(libs.kotlinx.coroutines.swing)
            // Debug-only in-app driver server, armed only via CMP_BRIDGE_ENABLED=true --
            // see .claude/skills/run-desktop/SKILL.md.
            implementation(libs.cmp.bridge)
        }
        val desktopTest by getting {
            dependencies {
                // Powers Roborazzi's generateComposePreviewDesktopTests: scans commonMain for
                // @Preview composables and screenshots them by rendering on Compose Desktop.
                implementation(libs.roborazzi.compose.desktop.preview.scanner.support)
                implementation(libs.composable.preview.scanner.android)
                implementation(libs.junit)
                // For tests to go back the way the Esc key and Android do.
                implementation("org.jetbrains.androidx.navigationevent:navigationevent-compose:1.1.0")
            }
        }
        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
        }
    }
}

// Real-backend integration tests -- exercise the *actual* production HttpClient (real CIO
// engine, the exact plugin stack from di/AppModule.kt) against a real, separately-running
// instance of this project's backend (see network/ApiConfig.kt's doc comment on that repo),
// plus the full UI e2e suite (ui/e2e/), which drives the real app/backend the same way via
// cmp-bridge-driver. Deliberately its own compilation/task, not folded into desktopTest: both
// depend on that external backend being up (and the e2e half needs a real display too), neither
// guaranteed on every machine, so this is intentionally NOT wired into verifyLocal/verifyCi --
// run it by hand when the backend is running locally, or via CI's own dedicated step. See
// .claude/skills/_shared/real-backend-check.md.
val desktopTarget = kotlin.targets.getByName("desktop") as org.jetbrains.kotlin.gradle.targets.jvm.KotlinJvmTarget
val desktopIntegrationTestCompilation = desktopTarget.compilations.create("integrationTest") {
    associateWith(desktopTarget.compilations.getByName("main"))
}
desktopIntegrationTestCompilation.defaultSourceSet.dependencies {
    implementation(kotlin("test-junit"))
    implementation(libs.kotlinx.coroutines.test)
    implementation(libs.ktor.client.cio)
    implementation(libs.junit)
    // JVM-only driver for cmp-bridge e2e tests (ui/e2e/) -- drives the desktop app via a socket
    // to its embedded DesktopBridgeServer, and the wasmJs app via a headless Chromium
    // (Playwright) walking Compose Web's own accessibility DOM. No wasmJs compilation involved
    // on either side; see ui/e2e/README for the architecture note.
    implementation(libs.cmp.bridge.driver)
    // e2e/WebSmokeTest.kt drives a real browser directly.
    implementation(libs.playwright)
}

tasks.register<Test>("desktopIntegrationTest") {
    group = "verification"
    description = "Runs real-backend integration tests (network/*RealBackendTest.kt) and the " +
        "full UI e2e suite (ui/e2e/) against a live local instance of this project's backend. " +
        "Not part of verifyLocal/verifyCi -- run manually once the backend is up, or via CI's " +
        "own dedicated step; see .claude/skills/_shared/real-backend-check.md."
    testClassesDirs = desktopIntegrationTestCompilation.output.classesDirs
    classpath = desktopIntegrationTestCompilation.runtimeDependencyFiles!! +
        desktopIntegrationTestCompilation.output.allOutputs
    // The web app itself, which e2e/WebAppServer.kt hands to a browser.
    dependsOn("wasmJsBrowserDevelopmentExecutableDistribution")
    systemProperty("e2e.webApp", layout.buildDirectory.dir("dist/wasmJs/developmentExecutable").get().asFile.absolutePath)
    systemProperty("e2e.webReports", layout.buildDirectory.dir("reports/webSmokeTest").get().asFile.absolutePath)
    systemProperty("e2e.failures", layout.buildDirectory.dir("reports/liveTestFailures").get().asFile.absolutePath)
    // Each desktop test gives the app a home of its own, some 20 MB that nothing deletes. Kept in the
    // build folder rather than in /tmp, which is often held in memory, and cleared around every run.
    val temporaryFiles = layout.buildDirectory.dir("tmp/liveTests").get().asFile
    systemProperty("java.io.tmpdir", temporaryFiles.absolutePath)
    doFirst {
        temporaryFiles.deleteRecursively()
        temporaryFiles.mkdirs()
    }
}

// CI has no OS-level Playwright dependencies preinstalled (WebE2ETest's headless browser
// otherwise fails/times out launching), and Playwright itself knows exactly which apt packages
// its bundled browsers need per-OS -- rather than hand-maintain that list, this prints
// desktopIntegrationTest's actual runtime classpath (which carries com.microsoft.playwright:playwright
// transitively via cmp-bridge-driver) so CI can invoke Playwright's own `install-deps` CLI
// directly with `sudo java -cp <output> com.microsoft.playwright.CLI install-deps` -- installing
// OS packages needs root, and running all of Gradle itself as root is worth avoiding (it leaves
// root-owned files in ~/.gradle that break later non-root invocations).
tasks.register("printDesktopIntegrationTestRuntimeClasspath") {
    group = "verification"
    description = "Prints :composeApp:desktopIntegrationTest's runtime classpath, one absolute " +
        "jar path per line, so CI can run Playwright's install-deps CLI outside Gradle."
    doLast {
        val testTask = tasks.named<Test>("desktopIntegrationTest").get()
        println(testTask.classpath.files.joinToString(File.pathSeparator) { it.absolutePath })
    }
}

android {
    namespace = "com.cramsan.hirsh"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.android.compileSdkMinor.get().toInt()

    defaultConfig {
        applicationId = "com.cramsan.hirsh"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    sourceSets["main"].manifest.srcFile("src/androidMain/AndroidManifest.xml")
    sourceSets["main"].res.srcDirs("src/androidMain/res")
    sourceSets["main"].resources.srcDirs("src/commonMain/resources")
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

compose.desktop {
    application {
        mainClass = "com.cramsan.hirsh.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "com.cramsan.hirsh"
            packageVersion = "1.0.0"
        }
        buildTypes.release.proguard {
            configurationFiles.from("proguard-rules.pro")
        }
    }
}

roborazzi {
    // Goldens live under a committed directory (not build/) so they're versioned and diffable
    // in review, the same way the rest of the screenshot-testing ecosystem expects.
    outputDir.set(layout.projectDirectory.dir("screenshots"))

    // Generates one screenshot test per @Preview composable under ui.screens, rendered on
    // Compose Desktop (no Robolectric/Android needed). Run `./gradlew recordRoborazziDesktop`
    // to (re)record goldens under screenshots/, `verifyRoborazziDesktop` to check them.
    @OptIn(ExperimentalRoborazziApi::class)
    generateComposePreviewDesktopTests {
        enable = true
        packages = listOf("com.cramsan.hirsh.ui.screens", "com.cramsan.hirsh.ui.components")
        // Our *Previews.kt composables are private by convention (see ScreenMissingPreviews).
        includePrivatePreviews = true
    }
}

// Only takes effect when both tasks are actually in the same invocation's graph (e.g. via the
// root project's `verifyCi`) -- a standalone `recordRoborazziDesktop` (optionally `--tests`
// filtered, as match-mock-fidelity does per-screen) is unaffected, since this doesn't add
// clearRoborazziDesktop as a dependency, only orders it first if it's already going to run.
tasks.named("recordRoborazziDesktop") {
    mustRunAfter("clearRoborazziDesktop")
}

// Previews render timestamps in the JVM's default time zone (HISS-631), so the generated
// screenshot tests run in UTC -- matching CI -- or every golden would differ by machine.
tasks.named<Test>("desktopTest") {
    systemProperty("user.timezone", "UTC")
}

detekt {
    // KMP source sets (commonMain, androidMain, ...) live outside the
    // src/main/src/test layout detekt's Gradle plugin looks for by default.
    source.setFrom(files("src"))
    config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
    buildUponDefaultConfig = true
    baseline = file("$rootDir/config/detekt/baseline.xml")
}

dependencies {
    detektPlugins(project(":detekt-rules"))

    // ComposeViewAdapter, which the IDE's own live preview renderer needs to inflate @Preview
    // composables -- ui-tooling-preview only supplies the @Preview annotation, not the renderer.
    // debug-only per AGP convention (never shipped in release); see
    // https://kotlinlang.org/docs/multiplatform/compose-previews.html#preview-setup.
    debugImplementation("org.jetbrains.compose.ui:ui-tooling:1.13.0")
}

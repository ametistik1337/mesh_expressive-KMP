import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val desktopMain by getting

        androidMain.dependencies {
            implementation(compose.preview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.ktor.client.okhttp)
        }

        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(compose.animation)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.multiplatform.settings)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }

        desktopMain.dependencies {
            val isWindowsBuild = findProperty("windowsBuild")?.toString()?.toBoolean() == true
            if (isWindowsBuild) {
                implementation(compose.desktop.windows_x64)
            } else {
                implementation(compose.desktop.currentOs)
            }
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.ktor.client.okhttp)
        }

        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
    }
}

android {
    namespace = "ru.mesh.expressive"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "ru.mesh.expressive"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 44
        versionName = "3.0.0"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    debugImplementation(compose.uiTooling)
}

compose.desktop {
    application {
        mainClass = "ru.mesh.expressive.MainKt"
        jvmArgs += listOf(
            "-Dsun.awt.noerasebackground=true",
            "-Dskiko.vsync.enabled=false"
        )

        buildTypes.release.proguard {
            isEnabled.set(false)
        }

        nativeDistributions {
            includeAllModules = true
            val hostOs = System.getProperty("os.name").lowercase()
            val formats = when {
                hostOs.contains("mac") -> listOf(TargetFormat.Dmg)
                hostOs.contains("win") -> listOf(TargetFormat.Msi, TargetFormat.Exe)
                else -> listOf(TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.AppImage)
            }
            targetFormats(*formats.toTypedArray())
            packageName = "MeshExpressive"
            packageVersion = "3.0.0"
            description = "Дневник МЭШ Expressive"
            vendor = "Mesh Expressive"

            linux {
                packageName = "mesh-expressive"
            }
            windows {
                menuGroup = "Mesh Expressive"
                upgradeUuid = "8f4b2c1a-3d6e-4a9b-9c2d-1e5f7a8b9c0d"
                iconFile.set(project.file("src/desktopMain/resources/icon.ico"))
            }
            macOS {
                bundleID = "ru.mesh.expressive.desktop"
            }
        }
    }
}

tasks.withType<JavaExec>().configureEach {
    environment("_JAVA_AWT_WM_NONREPARENTING", "1")
}

if (System.getProperty("os.name").lowercase().contains("linux")) {
    tasks.configureEach {
        if (name == "createDistributable" || name == "createReleaseDistributable") {
            doLast {
                val binariesDir = layout.buildDirectory.dir("compose/binaries").get().asFile
                binariesDir.walkTopDown()
                    .filter { it.isFile && it.name == "MeshExpressive" && it.parentFile?.name == "bin" }
                    .forEach { launcher ->
                        val appRoot = launcher.parentFile.parentFile
                        val appLibDir = File(appRoot, "lib/app")
                        if (appLibDir.exists()) {
                            launcher.writeText(
                                """
                                #!/usr/bin/env sh
                                set -eu
                                SCRIPT_DIR="${'$'}(CDPATH= cd -- "${'$'}(dirname -- "${'$'}0")" && pwd)"
                                APP_ROOT="${'$'}(dirname -- "${'$'}SCRIPT_DIR")"
                                JAVA_BIN="${'$'}APP_ROOT/lib/runtime/bin/java"
                                if [ ! -x "${'$'}JAVA_BIN" ] || ! "${'$'}JAVA_BIN" -version >/dev/null 2>&1; then
                                  JAVA_BIN="${'$'}(command -v java || true)"
                                fi
                                if [ -z "${'$'}JAVA_BIN" ] || [ ! -x "${'$'}JAVA_BIN" ]; then
                                  for cand in /usr/lib/jvm/default-runtime/bin/java /usr/lib/jvm/default/bin/java /usr/lib/jvm/java-21-openjdk/bin/java; do
                                    if [ -x "${'$'}cand" ]; then
                                      JAVA_BIN="${'$'}cand"
                                      break
                                    fi
                                  done
                                fi
                                export _JAVA_AWT_WM_NONREPARENTING=1
                                exec "${'$'}JAVA_BIN" \
                                  -Djava.library.path="${'$'}APP_ROOT/lib/app" \
                                  -Dcompose.application.resources.dir="${'$'}APP_ROOT/lib/app/resources" \
                                  -Dsun.awt.noerasebackground=true \
                                  -Dskiko.vsync.enabled=false \
                                  -cp "${'$'}APP_ROOT/lib/app/*" \
                                  ru.mesh.expressive.MainKt "${'$'}@"
                                """.trimIndent() + "\n"
                            )
                            launcher.setExecutable(true, false)
                        }
                    }
            }
        }
    }
}

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.osudroid.ffmpeg"
    compileSdk {
        version = release(36)
    }
    ndkVersion = "30.0.16248370"

    defaultConfig {
        minSdk = 24
        //noinspection ExpiredTargetSdkVersion
        targetSdk = 29

        ndk {
            abiFilters += listOf("x86", "x86_64", "armeabi-v7a", "arm64-v8a")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    externalNativeBuild {
        cmake {
            path = file("jni/CMakeLists.txt")
            version = "4.1.2"
        }
    }

    lint {
        abortOnError = true
        ignoreWarnings = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.annotation:annotation:1.9.1")
}

// Copy compile_commands.json for arm64-v8a into jni/ so clangd finds it when walking up from jni/ffmpeg_video_player.cpp.
// Without this, it falls back to the system compiler and produces false-positive errors for JNI and C++ standard library types.
tasks.configureEach {
    if (name.startsWith("configureCMake")) {
        doLast {
            val ccFile = fileTree(".cxx") {
                include("**/arm64-v8a/compile_commands.json")
                exclude("**/tools/**")
            }.files.maxByOrNull { it.lastModified() }

            if (ccFile != null) {
                copy {
                    from(ccFile)
                    into("jni")
                }
            }
        }
    }
}

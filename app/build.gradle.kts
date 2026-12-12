plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.shivankar.organiseeverything"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.shivankar.organiseeverything"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        // Room writes the full DDL of every version here, and the files are
        // committed. Two things depend on them: writing a migration means
        // diffing N.json against N+1.json, and MigrationTestHelper builds a
        // real database of the old version from them. Without the export a
        // migration cannot be tested, only hoped for.
        javaCompileOptions {
            annotationProcessorOptions {
                arguments += mapOf("room.schemaLocation" to "$projectDir/schemas")
            }
        }
    }

    // MigrationTestHelper reads the schemas through the asset manager, and
    // under Robolectric that resolves to the merged assets of the variant
    // under test — not the test source set. Attaching them to debug puts them
    // where the helper looks, and keeps ~11 KB of development JSON out of the
    // release build, which already excludes the three debug-only activities.
    sourceSets {
        getByName("debug") {
            assets.srcDirs(files("$projectDir/schemas"))
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.navigation.fragment)
    implementation(libs.androidx.navigation.ui)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.livedata)
    implementation(libs.androidx.recyclerview)

    implementation(libs.androidx.room.runtime)
    annotationProcessor(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.work.testing)
}

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace = "dev.puzzle.applock"
 compileSdk = 35
 ndkVersion = "27.0.12077973"
 defaultConfig {
  applicationId = "dev.puzzle.applock"
  minSdk = 26
  targetSdk = 35
  versionCode = 1
  versionName = "0.1.0-test"
  ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
 }
 externalNativeBuild { cmake { path = file("../../shared/CMakeLists.txt"); version = "3.22.1" } }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
 sourceSets["main"].assets.srcDir("../../licenses")
}

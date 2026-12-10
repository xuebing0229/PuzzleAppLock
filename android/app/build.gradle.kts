plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace = "dev.puzzle.applock"
 compileSdk = 35
 ndkVersion = "27.0.12077973"
 defaultConfig {
  applicationId = "dev.puzzle.applock"
  minSdk = 26
  targetSdk = 35
  versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
  versionName = "0.1.$versionCode-test"
  ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
 }
 val signingPath = System.getenv("PUZZLE_TEST_KEYSTORE")
 if (!signingPath.isNullOrBlank()) {
  signingConfigs { create("persistentTest") {
   storeFile = file(signingPath)
   storePassword = System.getenv("PUZZLE_TEST_KEY_PASSWORD")
   keyAlias = "puzzle-test"
   keyPassword = System.getenv("PUZZLE_TEST_KEY_PASSWORD")
  } }
  buildTypes.getByName("debug").signingConfig = signingConfigs.getByName("persistentTest")
 }
 externalNativeBuild { cmake { path = file("../../shared/CMakeLists.txt"); version = "3.22.1" } }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
 sourceSets["main"].assets.srcDir("../../licenses")
}

dependencies { implementation("androidx.core:core:1.15.0") }

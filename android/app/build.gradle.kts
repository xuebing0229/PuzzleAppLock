plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace = "dev.puzzle.applock"
 compileSdk = 35
 buildFeatures { buildConfig = true }
 buildTypes {
  getByName("debug") { buildConfigField("boolean", "TEST_TOOLS", "true") }
  getByName("release") { buildConfigField("boolean", "TEST_TOOLS", "false") }
 }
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
 if (System.getenv("GITHUB_ACTIONS") == "true") {
  require(!signingPath.isNullOrBlank() && !System.getenv("PUZZLE_TEST_KEY_PASSWORD").isNullOrBlank()) { "CI 必须使用固定测试签名" }
 }
 if (!signingPath.isNullOrBlank()) {
  signingConfigs { create("persistentTest") {
   storeFile = file(signingPath)
   storeType = "PKCS12"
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
 sourceSets["main"].assets.srcDir("../../shared/config")
}

dependencies { implementation("androidx.core:core:1.15.0") }

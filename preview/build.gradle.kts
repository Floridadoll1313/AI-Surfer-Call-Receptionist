plugins { alias(libs.plugins.android.application) }
android {
  namespace = "com.example.preview"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.aistudio.oceansurfer.kxmvqp.preview"
    minSdk = 26
    targetSdk = 36
    versionCode = 1
    versionName = "1.0-preview"
  }
  sourceSets.getByName("main").java.srcDir("../shared/src/main/java")
  // Use Android Gradle's default local debug signing for this offline-only module.
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

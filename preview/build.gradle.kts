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
  signingConfigs {
    create("internalDebug") {
      storeFile = file("../debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }
  buildTypes { debug { signingConfig = signingConfigs.getByName("internalDebug") } }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

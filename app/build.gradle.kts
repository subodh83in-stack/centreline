plugins {
  id("com.android.application")
}

android {
  namespace = "app.centreline"
  compileSdk = 37

  defaultConfig {
    applicationId = "app.centreline"
    minSdk = 26
    targetSdk = 35
    versionCode = 1
    versionName = "1.0"
  }
  signingConfigs {
    getByName("debug") {
      // The signing key is never kept in the repository. Without it, each build gets a throwaway key.
      val key = file("centreline.keystore")
      if (key.exists()) {
        storeFile = key
        storePassword = "android"
        keyAlias = "androiddebugkey"
        keyPassword = "android"
      }
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  lint {
    abortOnError = false
  }
}

dependencies {
  implementation("com.github.pedroSG94.RootEncoder:library:2.8.2")
  implementation("com.herohan:UVCAndroid:1.0.13")
  implementation("com.google.android.gms:play-services-nearby:19.5.1")
  implementation("androidx.credentials:credentials:1.6.0")
  implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
  implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
}

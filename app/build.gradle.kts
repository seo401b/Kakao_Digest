plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    sourceSets.getByName("test").java.srcDir("../tests")
    namespace = "com.techdigest.app"
    compileSdk = 36
    defaultConfig { applicationId = "com.techdigest.app"; minSdk = 26; targetSdk = 36; versionCode = 2; versionName = "0.2.0" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies { testImplementation("junit:junit:4.13.2"); implementation("androidx.work:work-runtime-ktx:2.10.0") }

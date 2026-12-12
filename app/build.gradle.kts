import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// The Groq API key is read from local.properties (gitignored) at build time.
// NOTE: anything placed in BuildConfig ends up inside the APK. That is fine for a
// local lab, but in a real app it is a separate finding (hardcoded secret).
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "lab.briefme"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "lab.briefme"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "GROQ_API_KEY", quoted(localProps.getProperty("GROQ_API_KEY", "")))
        buildConfigField(
            "String", "GROQ_MODEL",
            quoted(localProps.getProperty("GROQ_MODEL", "openai/gpt-oss-120b"))
        )
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

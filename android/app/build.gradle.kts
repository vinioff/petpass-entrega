import java.net.URI
import org.gradle.kotlin.dsl.implementation

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.gms.google.services)
}

// Use -PpetpassApiBaseUrl=http://IP:3000 para testar em um aparelho físico.
val debugApiUrl = providers.gradleProperty("petpassApiBaseUrl")
    .orElse("http://10.0.2.2:3000").get()
// Ao distribuir, configure -PpetpassReleaseApiBaseUrl=https://DOMINIO.
val releaseApiUrl = providers.gradleProperty("petpassReleaseApiBaseUrl").orElse("").get()

fun apiUrlLiteral(value: String, allowHttp: Boolean): String {
    if (value.isEmpty()) return "\"\""
    val uri = URI(value)
    require(uri.host != null && (uri.scheme == "https" || (allowHttp && uri.scheme == "http"))
            && uri.userInfo == null && uri.query == null && uri.fragment == null
            && (uri.rawPath.isEmpty() || uri.rawPath == "/")) {
        "Configure a origem da API sem caminho, parâmetros ou credenciais. O release exige HTTPS."
    }
    return "\"" + uri.toASCIIString().trimEnd('/') + "/\""
}

android {
    namespace = "com.petpass.tutor"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.petpass.tutor"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            manifestPlaceholders["petpassCleartextTraffic"] = "true"
            buildConfigField("String", "PETPASS_API_BASE_URL", apiUrlLiteral(debugApiUrl, true))
        }
        release {
            manifestPlaceholders["petpassCleartextTraffic"] = "false"
            buildConfigField("String", "PETPASS_API_BASE_URL", apiUrlLiteral(releaseApiUrl, false))
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
implementation(libs.activity.ktx)
    // Interface e UI
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.constraintlayout)
    implementation(libs.activity)

// Retrofit & Gson
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")

// Google Maps & Location
    implementation(libs.play.services.maps)
    implementation(libs.play.services.location)
    implementation("com.google.zxing:core:3.5.3")
    implementation(libs.zxing.android.embedded)

// Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.auth)
    implementation(libs.firebase.storage)
    implementation(libs.recyclerview)

    testImplementation(libs.junit)
    testImplementation("com.squareup.okhttp3:mockwebserver:3.14.9")
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}


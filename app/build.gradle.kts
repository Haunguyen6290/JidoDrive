import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) {
        f.inputStream().use { load(it) }
    }
}
val keystorePassword: String = localProps.getProperty("keystore.password")
    ?: System.getenv("KEYSTORE_PASSWORD")
    ?: ""
val keystoreAlias: String = localProps.getProperty("keystore.alias")
    ?: System.getenv("KEY_ALIAS")
    ?: ""
val keystoreKeyPassword: String = localProps.getProperty("keystore.keyPassword")
    ?: System.getenv("KEY_PASSWORD")
    ?: ""
fun cfg(prop: String, env: String, default: String = ""): String =
    (localProps.getProperty(prop)?.takeIf { it.isNotBlank() }
        ?: System.getenv(env)?.takeIf { it.isNotBlank() }
        ?: default)
        .replace("\r", "")
        .replace("\n", "")
        .trim()
        .removeSurrounding("\"")

android {
    namespace = "com.jido.drive"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.jido.drive"
        minSdk = 31
        targetSdk = 34
        versionCode = 241
        versionName = "2.4.1"
        buildConfigField("String", "SUPABASE_URL", "\"${cfg("supabase.url", "SUPABASE_URL", "https://kibxnlhgdprkevqnbtfy.supabase.co")}\"")
        buildConfigField("String", "SUPABASE_KEY", "\"${cfg("supabase.key", "SUPABASE_KEY")}\"")
    }

    signingConfigs {
        create("jidodrive") {
            storeFile = file("keystore/jido_drive.jks")
            storePassword = keystorePassword
            keyAlias = keystoreAlias
            keyPassword = keystoreKeyPassword
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("jidodrive")
            isDebuggable = true
        }
        release {
            signingConfig = signingConfigs.getByName("jidodrive")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")

    // Jido Drive GPS Map
    implementation("org.osmdroid:osmdroid-android:6.1.20")

    // JidoTalk Voice Assistant Engine (ported from SmartVOICE v3.1.7)
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.mockito:mockito-core:5.11.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}

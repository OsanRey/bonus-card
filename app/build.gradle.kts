import java.util.Properties

plugins { id("com.android.application") }

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.isFile) {
    localPropertiesFile.inputStream().use { localProperties.load(it) }
}

android {
    namespace = "ru.bonuscard.wallet"
    compileSdk = 36
    defaultConfig {
        applicationId = "ru.bonuscard.wallet"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "ru.bonuscard.wallet.ImageImportInstrumentation"
        val clientId = providers.gradleProperty("YANDEX_CLIENT_ID")
            .orElse(localProperties.getProperty("YANDEX_CLIENT_ID", "")).get()
        require(clientId.matches(Regex("[A-Za-z0-9]*"))) { "Invalid Yandex client ID" }
        buildConfigField("String", "YANDEX_CLIENT_ID", "\"$clientId\"")
        val redirectUri = providers.gradleProperty("YANDEX_REDIRECT_URI")
            .orElse(localProperties.getProperty("YANDEX_REDIRECT_URI", "https://oauth.yandex.ru/verification_code")).get()
        require(redirectUri in listOf("https://oauth.yandex.ru/verification_code", "bonuscard://oauth"))
        buildConfigField("String", "YANDEX_REDIRECT_URI", "\"$redirectUri\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
    implementation("androidx.activity:activity:1.10.1")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.zxing:core:3.5.3")
}

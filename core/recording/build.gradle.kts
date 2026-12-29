plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.alforjadigital.ultimatephone.core.recording"
}

dependencies {
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
}

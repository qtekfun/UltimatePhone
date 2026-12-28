plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.alforjadigital.ultimatephone.core.contacts"
}

dependencies {
    implementation(project(":core:phonenumber"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.javax.inject)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}

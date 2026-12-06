plugins {
    id("jasmine.android.application")
    id("jasmine.compose")
    id("jasmine.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.lhzkml.Jasmineai"
    defaultConfig {
        applicationId = "com.lhzkml.Jasmineai"
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "com.lhzkml.Jasmineai.JasmineTestRunner"
    }
}

dependencies {
    implementation(project(":feature:home"))
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:logger"))
    implementation(project(":core:network"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":core:workmanager"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.work)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(project(":core:testing"))
    testImplementation(testFixtures(project(":domain")))
    testImplementation(libs.turbine)
    androidTestImplementation(libs.androidx.navigation.testing)
    androidTestImplementation(testFixtures(project(":domain")))
    androidTestImplementation(libs.dagger.hilt.android.testing)
    kspAndroidTest(libs.dagger.hilt.compiler)
}

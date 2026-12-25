plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

// 저장소의 data/ 폴더를 앱 안에 사본으로 넣음 (처음 실행·오프라인용)
val bundleData by tasks.registering(Copy::class) {
    from(rootProject.file("../data"))
    into(layout.buildDirectory.dir("generated/bundledData/data"))
}

android {
    namespace = "io.github.hwetj.travel"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.hwetj.travel"
        minSdk = 26
        targetSdk = 35
        versionCode = 8
        versionName = "1.7.0"
        resourceConfigurations += listOf("ko")
        // 앱이 최신 데이터를 읽어 오는 곳 (기본 브랜치)
        buildConfigField("String", "DATA_BASE_URL", "\"https://raw.githubusercontent.com/hwet-j/my_travel_info/HEAD/data/\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/bundledData"))
}

tasks.named("preBuild") { dependsOn(bundleData) }

// Robolectric 이 쓰는 안드로이드 이미지를 Gradle 로 받아 두고 오프라인으로 읽게 함
val robolectricRuntime by configurations.creating
val robolectricDeps by tasks.registering(Copy::class) {
    from(robolectricRuntime)
    into(layout.buildDirectory.dir("robolectric-deps"))
}
tasks.withType<Test>().configureEach {
    dependsOn(robolectricDeps)
    maxParallelForks = 2
    systemProperty("robolectric.offline", "true")
    systemProperty("travel.offline", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric-deps").get().asFile.absolutePath)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.osmdroid:osmdroid-android:6.1.20")

    // 화면 스크린샷 테스트 (에뮬레이터 없이 PC에서 앱 화면을 그림)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    robolectricRuntime("org.robolectric:android-all-instrumented:14-robolectric-10818077-i6")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.26.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.26.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-junit-rule:1.26.0")
}

plugins {
    id("com.android.application") version "8.11.1"
    id("org.jetbrains.kotlin.android") version "2.1.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21"
}

// রুটের ফাইলগুলো অ্যান্ড্রয়েডের দরকারি জায়গায় নিজে নিজে সাজানো হয়
val prepare = tasks.register<Sync>("prepareRoot") {
    into(layout.buildDirectory.dir("gen"))
    from("App.kt") { into("kotlin") }
    from("logo.xml") { into("res/drawable") }
    from(projectDir.listFiles()!!.filter { it.name.matches(Regex("\\d{3}\\.txt")) }) { into("assets") }
}
tasks.configureEach { if (name == "preBuild") dependsOn(prepare) }

android {
    namespace = "com.bhorer.prostuti"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.bhorer.prostuti"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }
    sourceSets.getByName("main") {
        manifest.srcFile("AndroidManifest.xml")
        java.setSrcDirs(listOf("build/gen/kotlin"))
        res.setSrcDirs(listOf("build/gen/res"))
        assets.setSrcDirs(listOf("build/gen/assets"))
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
}

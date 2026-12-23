import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}


val releaseKeystoreProps: Properties? = rootProject.file("keystore.properties")
    .takeIf { it.exists() }
    ?.let { file ->
        Properties().apply { file.inputStream().use { stream -> load(stream) } }
    }

val syncModelDefaults = tasks.register<Copy>("syncModelDefaults") {
    val sourceFile = rootProject.file("agent-tools/model_defaults.json")
    from(sourceFile)
    into(layout.buildDirectory.dir("generated/modelDefaults"))
    doFirst {
        if (!sourceFile.isFile) {
            throw GradleException("缺少模型默认参数表：${sourceFile.absolutePath}（请用 manager.py 的默认参数编辑器生成）")
        }
    }
}

android {
    namespace = "com.joking.jstudio_app"
    val modelDefaultsDir = layout.buildDirectory.dir("generated/modelDefaults").get().asFile
    sourceSets.getByName("main").resources.srcDir(modelDefaultsDir)
    sourceSets.getByName("test").resources.srcDir(modelDefaultsDir)
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.joking.ximora"
        minSdk = 24
        targetSdk = 28
        versionCode = 26121902
        versionName = "26121902"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        val props = releaseKeystoreProps
        val storePath = props?.getProperty("storeFile")?.takeIf { it.isNotBlank() }
        if (props != null && storePath != null && rootProject.file(storePath).exists()) {
            create("release") {
                storeFile = rootProject.file(storePath)
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            if (signingConfig == null) {
                logger.warn("[JStudio] 未找到可用的 keystore.properties，Release 包将不带签名、无法直接安装")
            }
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
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += setOf(
                "com/knuddels/jtokkit/cl100k_base.tiktoken",
                "com/knuddels/jtokkit/p50k_base.tiktoken",
                "com/knuddels/jtokkit/r50k_base.tiktoken",
            )
        }
    }
    lint {
        disable += "ExpiredTargetSdkVersion"
    }
}

tasks.matching { it.name == "preBuild" || it.name.contains("JavaRes") }
    .configureEach { dependsOn(syncModelDefaults) }

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(project(":agent-core"))
    implementation(project(":device"))
    implementation(project(":tools"))
    implementation(project(":builder"))
    implementation(libs.libsu.service)
    implementation(libs.shizuku.api)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.okhttp)
    implementation(libs.jsoup)
    implementation(libs.androidx.webkit)
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation(libs.okio)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)
    implementation(libs.pdfbox.android)
    implementation("org.eclipse.jgit:org.eclipse.jgit:5.13.3.202401111512-r")
    implementation("com.knuddels:jtokkit:1.1.0")
    implementation(libs.work.runtime.ktx)
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation(libs.mlkit.text.chinese)
    implementation(libs.mlkit.text.latin)
    implementation(libs.mlkit.barcode.scanning)
    implementation("com.github.k2-fsa.sherpa-onnx:sherpa-onnx:v2.0.4")
    implementation("org.apache.commons:commons-compress:1.27.1")

    testImplementation(libs.junit)
    testImplementation("net.sf.kxml:kxml2:2.3.0")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
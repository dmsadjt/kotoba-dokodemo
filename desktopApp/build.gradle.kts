import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(projects.shared)

    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
    implementation(libs.koin.core)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.sqldelight.jvm.driver)
}

compose.desktop {
    application {
        mainClass = "com.dmsadjt.kotoba.MainKt"
        jvmArgs += listOf("--add-opens", "java.base/java.sql=ALL-UNNAMED")
        buildTypes.release.proguard {
            isEnabled.set(false)
        }
        nativeDistributions {
            modules("java.sql", "java.instrument", "jdk.unsupported", "jdk.crypto.ec") // the last one is for HTTPS
            appResourcesRootDir.set(layout.buildDirectory.dir("notices"))
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "com.dmsadjt.kotoba"
            packageVersion = "1.3.0"
        }
    }
}

// Installs the license notices next to the app.
val syncNotices = tasks.register<Sync>("syncNotices") {
    from(rootDir) { include("THIRD_PARTY_NOTICES.md", "licenses/**") }
    into(layout.buildDirectory.dir("notices/common"))
}
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(syncNotices) }

// Manual OCR check: gradlew :desktopApp:ocrFile --args="input.png [boxes.png]"
tasks.register<JavaExec>("ocrFile") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass = "com.dmsadjt.kotoba.ocr.OcrFileRunnerKt"
    workingDir = rootDir
    jvmArgs("-Dstdout.encoding=UTF-8", "--enable-native-access=ALL-UNNAMED")
}

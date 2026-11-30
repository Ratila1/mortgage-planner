plugins {
    kotlin("jvm") version "2.4.10"
    id("io.qameta.allure") version "4.3.1"
    kotlin("kapt") version "2.4.10"
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(21)
}

allure {
    version = "2.42.1"
}

dependencies {
    // JUnit 5 + AssertJ
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.assertj:assertj-core:3.27.6")

    // API: Retrofit поверх OkHttp, JSON через Jackson
    testImplementation("com.squareup.retrofit2:retrofit:3.0.0")
    testImplementation("com.squareup.retrofit2:converter-jackson:3.0.0")
    testImplementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("com.fasterxml.jackson.module:jackson-module-kotlin:2.18.4")
    testImplementation("io.qameta.allure:allure-okhttp3:2.35.5")

    // База и ожидание асинхронного результата
    testImplementation("org.postgresql:postgresql:42.7.14")
    testImplementation("org.awaitility:awaitility:4.3.0")

    // Заглушки
    testImplementation("org.wiremock:wiremock-standalone:3.9.1")

    // Браузер и мобилка
    testImplementation("com.codeborne:selenide:7.9.4")
    testImplementation("com.codeborne:selenide-appium:7.9.4")
    testImplementation("io.qameta.allure:allure-selenide:2.35.5")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform {
        excludeTags("mobile")          // мобильные тесты требуют эмулятор — отдельной задачей
    }
    testLogging {
        events("passed", "failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.register<Test>("mobileTest") {
    description = "Мобильные тесты: нужен Android-эмулятор и запущенный Appium"
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("mobile")
    }
}
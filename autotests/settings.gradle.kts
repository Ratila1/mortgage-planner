// Отдельный Gradle-проект автотестов. Код сервисов он не трогает: тестирует поднятый docker compose снаружи.
plugins {
    // Если нужной версии JDK нет, Gradle скачает её сам (см. jvmToolchain в build.gradle.kts).
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "autotests"

package dev.nosurprise.autotests.config

object Config {
    val baseUrl: String = env("BASE_URL", "http://localhost:8080")

    val dbUrl: String = env("DB_URL", "jdbc:postgresql://localhost:5432/nosurprise")
    val dbUser: String = env("DB_USER", "nosurprise")
    val dbPassword: String = env("DB_PASSWORD", "nosurprise")

    val adminEmail: String = env("ADMIN_EMAIL", "admin@test.local")
    val adminPassword: String = env("ADMIN_PASSWORD", "admin12345")

    val wiremockUrl: String = env("WIREMOCK_URL", "http://localhost:8095")

    // Мобилка: эмулятор видит localhost компьютера по адресу 10.0.2.2
    val emulatorBaseUrl: String = env("EMULATOR_BASE_URL", "http://10.0.2.2:8080")
    val appiumUrl: String = env("APPIUM_URL", "http://127.0.0.1:4723")

    val headless: Boolean = env("HEADLESS", "false").toBoolean()

    private fun env(name: String, default: String): String = System.getenv(name) ?: default
}
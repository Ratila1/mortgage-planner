# common-lib — общие классы для сервисов

Библиотека без Spring Boot: деньги, коды ошибок и другие общие примитивы.

- Сборка/публикация: `gradle publishToMavenLocal`.
- Подключение в сервисе:

```groovy
repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    implementation 'dev.nosurprise:common-lib:0.0.1-SNAPSHOT'
}
```

Сейчас внутри:
- `dev.nosurprise.common.Money` — политика округления денег;
- `dev.nosurprise.common.problem.ErrorCode` — стабильные коды ошибок API.

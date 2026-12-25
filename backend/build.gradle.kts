import java.util.Properties

plugins {
    java
    id("org.springframework.boot") version "4.2.1"
    id("com.diffplug.spotless") version "8.12.0"
}

group = "com.vehicleinspector"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(platform(org.springframework.boot.gradle.plugin.SpringBootPlugin.BOM_COORDINATES))
    implementation(platform("org.springframework.modulith:spring-modulith-bom:2.2.0"))
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-opentelemetry")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework.modulith:spring-modulith-starter-core")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.modulith:spring-modulith-starter-test")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}

// Running from the source uses the local stack's settings, and updates its tables.
tasks.bootRun {
    val local = Properties()
    file("../infra/.env").takeIf { it.exists() }?.reader()?.use(local::load)
    val databasePort = local.getProperty("POSTGRES_PORT", "5440")
    environment("SPRING_DATASOURCE_URL", "jdbc:postgresql://127.0.0.1:$databasePort/inspector")
    environment("SPRING_DATASOURCE_PASSWORD", local.getProperty("APP_DB_PASSWORD", ""))
    environment("SPRING_FLYWAY_ENABLED", "true")
    environment("SPRING_FLYWAY_USER", "inspector_migrator")
    environment("SPRING_FLYWAY_PASSWORD", local.getProperty("MIGRATOR_DB_PASSWORD", ""))
    val keycloakPort = local.getProperty("KEYCLOAK_PORT", "8190")
    environment(
        "SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUER_URI",
        "http://127.0.0.1:$keycloakPort/realms/inspector",
    )
    val port = providers.environmentVariable("SERVER_PORT")
    environment("SERVER_PORT", port.getOrElse(local.getProperty("API_PORT", "8180")))
}

spotless {
    java {
        googleJavaFormat("2.0.0").aosp()
    }
}

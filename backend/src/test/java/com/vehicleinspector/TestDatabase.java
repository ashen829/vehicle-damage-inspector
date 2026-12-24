package com.vehicleinspector;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/** One real PostgreSQL for all tests, with the same image and logins as the local stack. */
@TestConfiguration(proxyBeanMethods = false)
public class TestDatabase {

    private static final Path INFRA = Path.of("..", "infra");
    private static final String PASSWORD = UUID.randomUUID().toString();
    private static final PostgreSQLContainer POSTGRES = start();

    @Bean
    DynamicPropertyRegistrar databaseProperties() {
        return registry -> {
            registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
            registry.add("spring.datasource.password", () -> PASSWORD);
            registry.add("spring.flyway.password", () -> PASSWORD);
        };
    }

    public static Connection connect(String user) throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), user, PASSWORD);
    }

    // Lives as long as the test run. Testcontainers removes it afterwards.
    @SuppressWarnings("resource")
    private static PostgreSQLContainer start() {
        PostgreSQLContainer container =
                new PostgreSQLContainer(
                                DockerImageName.parse(imageFromCompose())
                                        .asCompatibleSubstituteFor("postgres"))
                        .withDatabaseName("inspector")
                        .withUsername("postgres")
                        .withPassword(PASSWORD)
                        .withEnv("KEYCLOAK_DB_PASSWORD", PASSWORD)
                        .withEnv("MIGRATOR_DB_PASSWORD", PASSWORD)
                        .withEnv("APP_DB_PASSWORD", PASSWORD)
                        .withCopyFileToContainer(
                                MountableFile.forHostPath(INFRA.resolve("postgres"), 0755),
                                "/docker-entrypoint-initdb.d/");
        container.start();
        return container;
    }

    private static String imageFromCompose() {
        try {
            Matcher image =
                    Pattern.compile("image: (postgres:\\S+)")
                            .matcher(Files.readString(INFRA.resolve("compose.yaml")));
            if (!image.find()) {
                throw new IllegalStateException("No postgres image in compose.yaml");
            }
            return image.group(1);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}

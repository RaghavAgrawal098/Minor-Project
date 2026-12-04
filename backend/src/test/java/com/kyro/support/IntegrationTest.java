package com.kyro.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base class for integration tests: real Postgres 16 (Testcontainers, one container per JVM), Flyway migrations,
 * the real security filter chain and JDBC sessions. Each test builds its own institutions/users via {@link Fixtures},
 * so tests are isolated without truncating tables.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestConfig.class)
public abstract class IntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"))
            .withDatabaseName("kyro").withUsername("kyro").withPassword("kyro");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired protected MockMvc mvc;
    @Autowired protected Fixtures fx;
    @Autowired protected TestMailbox mailbox;

    @BeforeEach
    void resetMailbox() {
        mailbox.clear();
    }

    /** A fresh cookie-jar client (anonymous until it logs in). */
    protected ApiClient client() {
        return new ApiClient(mvc);
    }

    protected ApiClient login(String email) throws Exception {
        ApiClient c = client();
        c.login(email, Fixtures.PASSWORD);
        return c;
    }
}

package com.kyro.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import javax.sql.DataSource;
import java.net.URI;

@Slf4j
@Configuration
public class DatabaseConfig {

    @Value("${DATABASE_URL:}")
    private String databaseUrl;

    public static String normalizeDatabaseUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return rawUrl;
        }
        String url = rawUrl.trim();
        if (url.startsWith("postgres://")) {
            url = "postgresql://" + url.substring("postgres://".length());
        }
        return url;
    }

    @Bean
    @Primary
    @ConditionalOnProperty(name = "DATABASE_URL")
    public DataSource dataSource() {
        if (databaseUrl == null || databaseUrl.isBlank()) {
            return null;
        }

        try {
            String normalized = normalizeDatabaseUrl(databaseUrl);
            if (normalized.startsWith("sqlite:") || normalized.startsWith("jdbc:h2:")) {
                HikariConfig config = new HikariConfig();
                config.setJdbcUrl(normalized.startsWith("jdbc:") ? normalized : "jdbc:" + normalized);
                return new HikariDataSource(config);
            }

            URI uri = new URI(normalized);
            String host = uri.getHost();
            int port = uri.getPort() != -1 ? uri.getPort() : 5432;
            String path = uri.getPath(); // e.g. "/postgres"
            String userInfo = uri.getUserInfo();

            String username = "";
            String password = "";
            if (userInfo != null) {
                String[] parts = userInfo.split(":", 2);
                username = java.net.URLDecoder.decode(parts[0], java.nio.charset.StandardCharsets.UTF_8);
                if (parts.length > 1) {
                    password = java.net.URLDecoder.decode(parts[1], java.nio.charset.StandardCharsets.UTF_8);
                }
            }

            String query = uri.getQuery();
            String jdbcUrl = String.format("jdbc:postgresql://%s:%d%s?sslmode=require&prepareThreshold=0",
                    host, port, path);
            if (query != null && !query.isBlank()) {
                jdbcUrl += "&" + query;
            }

            HikariConfig config = new HikariConfig();
            config.setJdbcUrl(jdbcUrl);
            config.setUsername(username);
            config.setPassword(password);
            config.setMaximumPoolSize(5);
            config.setMinimumIdle(1);
            config.setIdleTimeout(280000);
            config.setMaxLifetime(300000);
            config.setConnectionTestQuery("SELECT 1");

            log.info("Configured PostgreSQL DataSource for host: {}, db: {}", host, path);
            return new HikariDataSource(config);
        } catch (Exception e) {
            log.error("Failed to parse DATABASE_URL, falling back to default DataSource", e);
            throw new RuntimeException("Invalid DATABASE_URL: " + e.getMessage(), e);
        }
    }
}

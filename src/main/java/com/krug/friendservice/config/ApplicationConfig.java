package com.krug.friendservice.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class ApplicationConfig {

    private final Properties properties;

    private ApplicationConfig(Properties properties) {
        this.properties = properties;
    }

    public static ApplicationConfig load() throws IOException {
        Properties properties = new Properties();
        try (InputStream defaults = ApplicationConfig.class.getResourceAsStream("/application.properties")) {
            properties.load(defaults);
        }
        String configuredPath = System.getenv("FRIEND_CONFIG_FILE");
        if (configuredPath == null) {
            configuredPath = System.getenv("MICRONAUT_CONFIG_FILES");
        }
        Path local = Path.of(configuredPath == null ? "config/application-local.properties" : configuredPath);
        if (configuredPath != null || Files.exists(local)) {
            try (InputStream input = Files.newInputStream(local)) {
                properties.load(input);
            }
        }
        return new ApplicationConfig(properties);
    }

    public String value(String key, String fallback) {
        return System.getenv().getOrDefault(key, properties.getProperty(key, fallback));
    }

    public String require(String environmentKey, String propertyKey) {
        String value = value(environmentKey, properties.getProperty(propertyKey));
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing configuration: " + environmentKey + " or " + propertyKey);
        }
        return value;
    }
}

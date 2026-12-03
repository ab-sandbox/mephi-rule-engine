package dev.abykov.rules.cli;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public final class ApplicationVersion {

    private ApplicationVersion() {
    }

    public static String getVersion() throws IOException {
        var properties = new Properties();

        try (InputStream input = ApplicationVersion.class
                .getResourceAsStream("/version.properties")) {

            if (input == null) {
                throw new IOException(
                        "Version metadata not found"
                );
            }

            properties.load(input);
        }

        return properties.getProperty("version", "unknown");
    }
}

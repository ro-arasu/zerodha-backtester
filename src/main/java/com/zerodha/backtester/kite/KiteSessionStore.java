package com.zerodha.backtester.kite;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zerodha.backtester.config.KiteProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Component
public class KiteSessionStore {

    private final Path sessionFile;
    private final ObjectMapper objectMapper;

    public KiteSessionStore(KiteProperties properties, ObjectMapper objectMapper) {
        this.sessionFile = Path.of(properties.getSessionFile());
        this.objectMapper = objectMapper;
    }

    public synchronized KiteSession load() {
        if (!Files.exists(sessionFile)) {
            return null;
        }
        try {
            return objectMapper.readValue(sessionFile.toFile(), KiteSession.class);
        } catch (IOException e) {
            return null;
        }
    }

    public synchronized void save(KiteSession session) {
        try {
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(sessionFile.toFile(), session);
        } catch (IOException e) {
            throw new IllegalStateException("Could not save Kite session", e);
        }
    }

    public synchronized void clear() {
        try {
            Files.deleteIfExists(sessionFile);
        } catch (IOException e) {
            throw new IllegalStateException("Could not clear Kite session", e);
        }
    }
}

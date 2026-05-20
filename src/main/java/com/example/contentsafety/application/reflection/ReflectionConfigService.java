package com.example.contentsafety.application.reflection;

import com.example.contentsafety.config.ContentSafetyProperties;
import com.example.contentsafety.domain.model.reflection.ReflectionRuntimeConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
public class ReflectionConfigService {

    private final ObjectMapper objectMapper;
    private final Path configPath;
    private ReflectionRuntimeConfig current;

    public ReflectionConfigService(ContentSafetyProperties properties, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        Path dir = Path.of(properties.getReflection().getOutputDir());
        this.configPath = dir.resolve("reflection_config.json");
        this.current = defaults(properties);
        load();
    }

    public synchronized ReflectionRuntimeConfig get() {
        return current;
    }

    public synchronized ReflectionRuntimeConfig update(ReflectionRuntimeConfig update) {
        if (update == null) {
            return current;
        }
        if (update.getProvider() != null) current.setProvider(update.getProvider());
        if (update.getApiBase() != null) current.setApiBase(update.getApiBase());
        if (update.getApiKey() != null) current.setApiKey(update.getApiKey());
        if (update.getModel() != null) current.setModel(update.getModel());
        if (update.getMaxCasesPerRun() > 0) current.setMaxCasesPerRun(update.getMaxCasesPerRun());
        if (update.getRequestTimeoutSeconds() > 0) current.setRequestTimeoutSeconds(update.getRequestTimeoutSeconds());
        current.setEnabled(update.isEnabled());
        if (update.getTemperature() >= 0) current.setTemperature(update.getTemperature());
        save();
        return current;
    }

    private ReflectionRuntimeConfig defaults(ContentSafetyProperties properties) {
        ReflectionRuntimeConfig cfg = new ReflectionRuntimeConfig();
        cfg.setEnabled(properties.getReflection().isEnabled());
        cfg.setMaxCasesPerRun(properties.getReflection().getMaxCasesPerRun());
        cfg.setApiBase("https://api.deepseek.com");
        cfg.setModel("deepseek-chat");
        cfg.setRequestTimeoutSeconds(120);
        cfg.setTemperature(0.0);
        return cfg;
    }

    private void load() {
        try {
            Files.createDirectories(configPath.getParent());
            if (Files.exists(configPath)) {
                current = objectMapper.readValue(configPath.toFile(), ReflectionRuntimeConfig.class);
            } else {
                save();
            }
        } catch (IOException ignored) {
        }
    }

    private void save() {
        try {
            Files.createDirectories(configPath.getParent());
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(configPath.toFile(), current);
        } catch (IOException ignored) {
        }
    }
}

package com.example.contentsafety.application.semantic;

import com.example.contentsafety.config.ContentSafetyProperties;
import com.example.contentsafety.domain.model.CloakRecoveryResult;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

@Service
public class C2tuInspiredCloakRecoveryService {

    private final ContentSafetyProperties properties;
    private final Map<String, String> homographMap;
    private final Set<String> toxicLexicon;

    public C2tuInspiredCloakRecoveryService(ContentSafetyProperties properties) {
        this.properties = properties;
        this.homographMap = loadHomographMap(properties.getEnhancement().getC2tu().getHomographMap());
        this.toxicLexicon = loadLexicon(properties.getEnhancement().getC2tu().getToxicLexicon());
    }

    public CloakRecoveryResult recover(String text) {
        if (!properties.getEnhancement().getC2tu().isEnabled() || text == null || text.isBlank()) {
            return new CloakRecoveryResult(false, text == null ? "" : text, List.of(), List.of());
        }
        String recovered = text;
        List<String> evidence = new ArrayList<>();
        Set<String> candidates = new LinkedHashSet<>();

        List<Map.Entry<String, String>> replacements = homographMap.entrySet().stream()
                .sorted(Comparator.<Map.Entry<String, String>>comparingInt(e -> e.getKey().length()).reversed())
                .toList();
        for (Map.Entry<String, String> entry : replacements) {
            if (recovered.contains(entry.getKey())) {
                recovered = recovered.replace(entry.getKey(), entry.getValue());
                evidence.add("C2TU映射: " + entry.getKey() + " -> " + entry.getValue());
                if (toxicLexicon.contains(entry.getValue())) {
                    candidates.add(entry.getValue());
                }
            }
        }

        for (String toxic : toxicLexicon) {
            if (recovered.contains(toxic)) {
                candidates.add(toxic);
            }
        }
        boolean changed = !recovered.equals(text) || !candidates.isEmpty();
        return new CloakRecoveryResult(changed, recovered, evidence.stream().distinct().limit(8).toList(), List.copyOf(candidates));
    }

    private Map<String, String> loadHomographMap(String path) {
        Map<String, String> map = new LinkedHashMap<>();
        try {
            Properties properties = new Properties();
            try (InputStreamReader reader = new InputStreamReader(new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
            for (String key : properties.stringPropertyNames()) {
                map.put(key, properties.getProperty(key));
            }
        } catch (IOException ignored) {
        }
        return map;
    }

    private Set<String> loadLexicon(String path) {
        Set<String> values = new LinkedHashSet<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new ClassPathResource(path).getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String value = line.trim();
                if (!value.isBlank() && !value.startsWith("#")) {
                    values.add(value);
                }
            }
        } catch (IOException ignored) {
        }
        return values;
    }
}

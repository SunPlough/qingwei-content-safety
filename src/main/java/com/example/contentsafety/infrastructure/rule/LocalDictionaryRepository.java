package com.example.contentsafety.infrastructure.rule;

import com.example.contentsafety.config.ContentSafetyProperties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.io.InputStreamReader;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Collectors;

@Component
public class LocalDictionaryRepository {

    private final ContentSafetyProperties properties;

    public LocalDictionaryRepository(ContentSafetyProperties properties) {
        this.properties = properties;
    }

    public Map<String, List<String>> loadCategoryWords() {
        Map<String, List<String>> result = new LinkedHashMap<>();
        properties.getRule().getCategories().forEach((category, path) -> result.put(category, readLines(path)));
        return result;
    }

    public List<String> loadAllowWords() {
        return readLines(properties.getRule().getAllowList());
    }


    public List<String> loadWordTagLines() {
        List<String> lines = new java.util.ArrayList<>();
        loadCategoryWords().forEach((category, words) -> {
            String tag = switch (category) {
                case "INSULT" -> "辱骂";
                case "PORNOGRAPHY" -> "色情";
                case "IDEOLOGY" -> "政治";
                case "AD_SPAM" -> "广告";
                default -> category;
            };
            for (String word : words) {
                lines.add(word + " " + tag);
            }
        });
        return lines;
    }

    public Map<String, String> loadHomophoneMap() {
        Properties properties = new Properties();
        try (var in = new ClassPathResource(this.properties.getRule().getHomophoneMap()).getInputStream()) {
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("无法读取谐音映射文件", e);
        }
        Map<String, String> result = new LinkedHashMap<>();
        properties.forEach((k, v) -> result.put(String.valueOf(k), String.valueOf(v)));
        return result;
    }

    public synchronized void appendWord(String classpathLocation, String word) {
        mutate(classpathLocation, lines -> {
            if (!lines.contains(word)) {
                lines.add(word);
            }
            return lines;
        });
    }

    public synchronized void removeWord(String classpathLocation, String word) {
        mutate(classpathLocation, lines -> lines.stream().filter(it -> !it.equals(word)).collect(Collectors.toList()));
    }

    private void mutate(String classpathLocation, java.util.function.Function<List<String>, List<String>> mutator) {
        try {
            ClassPathResource resource = new ClassPathResource(classpathLocation);
            Path path = resource.getFile().toPath();
            List<String> current = Files.readAllLines(path, StandardCharsets.UTF_8).stream()
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .collect(Collectors.toList());
            List<String> updated = mutator.apply(current);
            Files.write(path, updated, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("词典文件更新失败：" + classpathLocation, e);
        }
    }

    private List<String> readLines(String classpathLocation) {
        if (classpathLocation == null || classpathLocation.isBlank()) {
            return Collections.emptyList();
        }
        try (var lines = new ClassPathResource(classpathLocation).getInputStream()) {
            return new String(lines.readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .map(String::trim)
                    .filter(s -> !s.isBlank() && !s.startsWith("#"))
                    .distinct()
                    .collect(Collectors.toList());
        } catch (IOException e) {
            throw new IllegalStateException("无法读取词典：" + classpathLocation, e);
        }
    }

    public String categoryPath(String category) {
        return properties.getRule().getCategories().get(category);
    }

    public String allowPath() {
        return properties.getRule().getAllowList();
    }
}

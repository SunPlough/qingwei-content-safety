package com.example.contentsafety.application.semantic.skills;

import com.example.contentsafety.controller.dto.ModerationRequest;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

abstract class AbstractKeywordEnvironmentSkill {

    protected String corpus(ModerationRequest request) {
        List<String> segments = new ArrayList<>();
        add(segments, request.text());
        add(segments, request.skill());
        request.contextLines().forEach(item -> add(segments, item));
        return String.join("\n", segments).toLowerCase(Locale.ROOT);
    }

    protected long countMatches(String corpus, List<String> keywords) {
        return keywords.stream().filter(corpus::contains).count();
    }

    protected List<String> matchedEvidence(String corpus, List<String> keywords, String prefix, int limit) {
        return keywords.stream()
                .filter(corpus::contains)
                .distinct()
                .limit(limit)
                .map(token -> prefix + token)
                .toList();
    }

    protected List<String> list(String... items) {
        return Arrays.stream(items).filter(Objects::nonNull).toList();
    }

    private void add(List<String> segments, String value) {
        if (value != null && !value.isBlank()) {
            segments.add(value);
        }
    }
}

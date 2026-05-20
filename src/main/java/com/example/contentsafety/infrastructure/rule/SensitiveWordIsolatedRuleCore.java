package com.example.contentsafety.infrastructure.rule;

import com.example.contentsafety.domain.model.RecallTextVariant;
import com.example.contentsafety.domain.model.RuleCoreHit;
import com.github.houbb.sensitive.word.bs.SensitiveWordBs;
import com.github.houbb.sensitive.word.support.check.WordChecks;
import com.github.houbb.sensitive.word.support.ignore.SensitiveWordCharIgnores;
import com.github.houbb.sensitive.word.support.result.WordResultHandlers;
import com.github.houbb.sensitive.word.support.resultcondition.WordResultConditions;
import com.github.houbb.sensitive.word.support.tag.WordTags;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 第一层规则召回核心。
 *
 * 设计原则：
 * 1. 开源引擎作为独立原生核心保留，不承担语义/策略判断。
 * 2. 项目词典仅作为 overlay 增量，不覆盖默认能力。
 * 3. 通过“多视图输入”提升规避文本命中率，但不改动引擎内部实现。
 */
@Component
public class SensitiveWordIsolatedRuleCore {

    private final LocalDictionaryRepository repository;
    private SensitiveWordBs coreEngine;

    public SensitiveWordIsolatedRuleCore(LocalDictionaryRepository repository) {
        this.repository = repository;
    }

    @PostConstruct
    public void init() {
        this.coreEngine = SensitiveWordBs.newInstance()
                .ignoreCase(true)
                .ignoreWidth(true)
                .ignoreNumStyle(true)
                .ignoreChineseStyle(true)
                .ignoreEnglishStyle(true)
                .ignoreRepeat(true)
                .enableWordCheck(true)
                .enableEmailCheck(true)
                .enableNumCheck(true)
                .numCheckLen(8)
                .enableUrlCheck(true)
                .enableIpv4Check(true)
                .wordCheckUrl(WordChecks.urlNoPrefix())
                .charIgnore(SensitiveWordCharIgnores.defaults())
                .wordTag(WordTags.lines(repository.loadWordTagLines()))
                .wordResultCondition(WordResultConditions.englishWordNumMatch())
                .wordFailFast(false)
                .init();

        repository.loadCategoryWords().values().forEach(coreEngine::addWord);
        coreEngine.addWordAllow(repository.loadAllowWords());
    }

    public DetectionResult detect(List<RecallTextVariant> variants) {
        List<RuleCoreHit> hits = new ArrayList<>();
        for (RecallTextVariant variant : variants) {
            collect(variant, hits);
        }
        return new DetectionResult(deduplicate(hits));
    }

    private void collect(RecallTextVariant variant, List<RuleCoreHit> sink) {
        if (variant == null || variant.text() == null || variant.text().isBlank()) {
            return;
        }
        List<?> results = coreEngine.findAll(variant.text(), WordResultHandlers.wordTags());
        for (Object item : results) {
            String word = extractWord(item);
            if (word == null || word.isBlank()) {
                continue;
            }
            sink.add(new RuleCoreHit(
                    word,
                    variant.name(),
                    variant.normalized(),
                    "matched by isolated sensitive-word core (" + variant.description() + ")",
                    extractTags(item)
            ));
        }
    }

    private List<RuleCoreHit> deduplicate(List<RuleCoreHit> hits) {
        Set<String> seen = new LinkedHashSet<>();
        List<RuleCoreHit> result = new ArrayList<>();
        for (RuleCoreHit hit : hits) {
            String key = hit.matchedText() + "|" + hit.sourceVariant() + "|" + String.join(",", hit.tags()) + "|" + hit.evidence();
            if (seen.add(key)) {
                result.add(hit);
            }
        }
        return result;
    }

    private String extractWord(Object item) {
        Object value = invokeAccessor(item, "getWord", "word");
        return value == null ? null : String.valueOf(value);
    }

    private List<String> extractTags(Object item) {
        Object value = invokeAccessor(item, "getTags", "tags");
        if (value instanceof Collection<?> collection) {
            List<String> tags = new ArrayList<>();
            for (Object tag : collection) {
                if (tag != null) {
                    tags.add(String.valueOf(tag));
                }
            }
            return tags;
        }
        return Collections.emptyList();
    }

    private Object invokeAccessor(Object item, String... methodNames) {
        if (item == null) {
            return null;
        }
        for (String methodName : methodNames) {
            try {
                Method method = item.getClass().getMethod(methodName);
                method.setAccessible(true);
                return method.invoke(item);
            } catch (Exception ignored) {
            }
        }
        String targetField = methodNames.length > 0 && methodNames[0].toLowerCase().contains("tag") ? "tags" : "word";
        try {
            Field field = item.getClass().getDeclaredField(targetField);
            field.setAccessible(true);
            return field.get(item);
        } catch (Exception ignored) {
            return null;
        }
    }

    public synchronized void addDenyWord(String word) {
        coreEngine.addWord(word);
    }

    public synchronized void removeDenyWord(String word) {
        coreEngine.removeWord(word);
    }

    public synchronized void addAllowWord(String word) {
        coreEngine.addWordAllow(word);
    }

    public synchronized void removeAllowWord(String word) {
        coreEngine.removeWordAllow(word);
    }

    public record DetectionResult(List<RuleCoreHit> hits) {
    }
}

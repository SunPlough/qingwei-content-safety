package com.example.contentsafety.infrastructure.rule;

import com.example.contentsafety.domain.enums.RuleCategory;
import com.example.contentsafety.domain.model.RuleCoreHit;
import com.example.contentsafety.domain.model.RuleHit;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 对规则核心的命中结果做“标签注解”，不影响第一层规则引擎本身。
 */
@Component
public class RuleCategoryAnnotator {

    private final LocalDictionaryRepository repository;
    private volatile Map<String, RuleCategory> categoryIndex = new LinkedHashMap<>();

    public RuleCategoryAnnotator(LocalDictionaryRepository repository) {
        this.repository = repository;
        reload();
    }

    public List<RuleHit> annotate(List<RuleCoreHit> coreHits) {
        List<RuleHit> result = new ArrayList<>();
        for (RuleCoreHit coreHit : coreHits) {
            RuleCategory category = resolveCategory(coreHit);
            result.add(new RuleHit(
                    category,
                    coreHit.matchedText(),
                    coreHit.sourceVariant(),
                    coreHit.normalized(),
                    coreHit.evidence(),
                    coreHit.tags()
            ));
        }
        return result;
    }

    public synchronized void addCategoryWord(RuleCategory category, String word) {
        Map<String, RuleCategory> copied = new LinkedHashMap<>(categoryIndex);
        copied.put(normalizeKey(word), category);
        this.categoryIndex = copied;
    }

    public synchronized void removeCategoryWord(String word) {
        Map<String, RuleCategory> copied = new LinkedHashMap<>(categoryIndex);
        copied.remove(normalizeKey(word));
        this.categoryIndex = copied;
    }

    public synchronized void reload() {
        Map<String, RuleCategory> rebuilt = new LinkedHashMap<>();
        repository.loadCategoryWords().forEach((categoryName, words) -> {
            RuleCategory category = RuleCategory.valueOf(categoryName);
            words.forEach(word -> rebuilt.put(normalizeKey(word), category));
        });
        this.categoryIndex = rebuilt;
    }

    private RuleCategory resolveCategory(RuleCoreHit coreHit) {
        if (coreHit == null || coreHit.matchedText() == null || coreHit.matchedText().isBlank()) {
            return RuleCategory.UNKNOWN;
        }

        for (String tag : coreHit.tags()) {
            RuleCategory fromTag = mapTag(tag);
            if (fromTag != RuleCategory.UNKNOWN) {
                return fromTag;
            }
        }

        RuleCategory exact = categoryIndex.get(normalizeKey(coreHit.matchedText()));
        if (exact != null) {
            return exact;
        }

        String lower = coreHit.matchedText().toLowerCase(Locale.ROOT);
        if (lower.contains("http") || lower.contains("www.") || lower.contains("@") || lower.matches(".*\\d{8,}.*") || lower.matches(".*(?:\\d{1,3}\\.){3}\\d{1,3}.*")) {
            return RuleCategory.CONTACT_OR_URL;
        }
        return RuleCategory.UNKNOWN;
    }

    private RuleCategory mapTag(String tag) {
        if (tag == null || tag.isBlank()) {
            return RuleCategory.UNKNOWN;
        }
        return switch (tag.trim().toLowerCase(Locale.ROOT)) {
            case "insult", "辱骂", "侮辱", "脏话" -> RuleCategory.INSULT;
            case "pornography", "色情", "黄", "2" -> RuleCategory.PORNOGRAPHY;
            case "ideology", "政治", "违法", "违规思想", "0", "4" -> RuleCategory.IDEOLOGY;
            case "ad", "ad_spam", "广告", "营销", "引流", "导流", "推广", "网络" -> RuleCategory.AD_SPAM;
            case "contact", "url", "联系方式", "邮箱", "网址", "链接", "ip", "contact_or_url" -> RuleCategory.CONTACT_OR_URL;
            default -> RuleCategory.UNKNOWN;
        };
    }

    private String normalizeKey(String word) {
        return word == null ? "" : word.trim().toLowerCase(Locale.ROOT);
    }
}

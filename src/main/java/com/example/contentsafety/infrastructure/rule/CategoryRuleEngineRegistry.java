package com.example.contentsafety.infrastructure.rule;

import com.example.contentsafety.domain.enums.RuleCategory;
import org.springframework.stereotype.Component;

/**
 * 仅负责项目 overlay 词典的持久化与标签维护。
 * 不再直接承担规则核心匹配。
 */
@Component
public class CategoryRuleEngineRegistry {

    private final LocalDictionaryRepository repository;
    private final SensitiveWordIsolatedRuleCore ruleCore;
    private final RuleCategoryAnnotator annotator;

    public CategoryRuleEngineRegistry(LocalDictionaryRepository repository,
                                      SensitiveWordIsolatedRuleCore ruleCore,
                                      RuleCategoryAnnotator annotator) {
        this.repository = repository;
        this.ruleCore = ruleCore;
        this.annotator = annotator;
    }

    public synchronized void addDenyWord(RuleCategory category, String word) {
        repository.appendWord(repository.categoryPath(category.name()), word);
        ruleCore.addDenyWord(word);
        annotator.addCategoryWord(category, word);
    }

    public synchronized void removeDenyWord(RuleCategory category, String word) {
        repository.removeWord(repository.categoryPath(category.name()), word);
        ruleCore.removeDenyWord(word);
        annotator.removeCategoryWord(word);
    }

    public synchronized void addAllowWord(String word) {
        repository.appendWord(repository.allowPath(), word);
        ruleCore.addAllowWord(word);
    }

    public synchronized void removeAllowWord(String word) {
        repository.removeWord(repository.allowPath(), word);
        ruleCore.removeAllowWord(word);
    }
}

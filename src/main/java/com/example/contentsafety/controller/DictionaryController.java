package com.example.contentsafety.controller;

import com.example.contentsafety.controller.dto.DictionaryMutationRequest;
import com.example.contentsafety.domain.enums.RuleCategory;
import com.example.contentsafety.infrastructure.rule.CategoryRuleEngineRegistry;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/dictionaries")
public class DictionaryController {

    private final CategoryRuleEngineRegistry registry;

    public DictionaryController(CategoryRuleEngineRegistry registry) {
        this.registry = registry;
    }

    @PostMapping("/deny/{category}")
    public Map<String, Object> addDeny(@PathVariable String category,
                                       @Valid @RequestBody DictionaryMutationRequest request) {
        RuleCategory ruleCategory = RuleCategory.valueOf(category.toUpperCase());
        registry.addDenyWord(ruleCategory, request.word());
        return Map.of("success", true, "category", ruleCategory, "word", request.word());
    }

    @DeleteMapping("/deny/{category}")
    public Map<String, Object> removeDeny(@PathVariable String category,
                                          @RequestParam String word) {
        RuleCategory ruleCategory = RuleCategory.valueOf(category.toUpperCase());
        registry.removeDenyWord(ruleCategory, word);
        return Map.of("success", true, "category", ruleCategory, "word", word);
    }

    @PostMapping("/allow")
    public Map<String, Object> addAllow(@Valid @RequestBody DictionaryMutationRequest request) {
        registry.addAllowWord(request.word());
        return Map.of("success", true, "word", request.word());
    }

    @DeleteMapping("/allow")
    public Map<String, Object> removeAllow(@RequestParam String word) {
        registry.removeAllowWord(word);
        return Map.of("success", true, "word", word);
    }
}

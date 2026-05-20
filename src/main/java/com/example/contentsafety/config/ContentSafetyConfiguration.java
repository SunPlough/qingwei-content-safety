package com.example.contentsafety.config;

import com.example.contentsafety.infrastructure.agent.InMemoryMemoryStore;
import com.example.contentsafety.infrastructure.agent.MemoryStore;
import com.example.contentsafety.infrastructure.agent.Skill;
import com.example.contentsafety.infrastructure.agent.SkillRegistry;
import com.example.contentsafety.infrastructure.agent.skills.ContextDisambiguationSkill;
import com.example.contentsafety.infrastructure.agent.skills.DictionarySuggestionSkill;
import com.example.contentsafety.infrastructure.agent.skills.ThresholdTuningSkill;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
@EnableConfigurationProperties(ContentSafetyProperties.class)
public class ContentSafetyConfiguration {

    @Bean
    public MemoryStore memoryStore() {
        return new InMemoryMemoryStore();
    }

    @Bean
    public SkillRegistry skillRegistry(List<Skill> skills) {
        return new SkillRegistry(skills);
    }

    @Bean
    public Skill dictionarySuggestionSkill() {
        return new DictionarySuggestionSkill();
    }

    @Bean
    public Skill thresholdTuningSkill() {
        return new ThresholdTuningSkill();
    }

    @Bean
    public Skill contextDisambiguationSkill() {
        return new ContextDisambiguationSkill();
    }
}

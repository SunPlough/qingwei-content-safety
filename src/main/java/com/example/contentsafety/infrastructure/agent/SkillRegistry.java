package com.example.contentsafety.infrastructure.agent;

import java.util.List;

public class SkillRegistry {

    private final List<Skill> skills;

    public SkillRegistry(List<Skill> skills) {
        this.skills = skills;
    }

    public List<String> runAll(ReviewCase reviewCase) {
        return skills.stream().map(skill -> "[" + skill.name() + "] " + skill.execute(reviewCase)).toList();
    }
}

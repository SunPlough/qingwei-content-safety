package com.example.contentsafety.infrastructure.agent.skills;

import com.example.contentsafety.infrastructure.agent.ReviewCase;
import com.example.contentsafety.infrastructure.agent.Skill;

public class ContextDisambiguationSkill implements Skill {

    @Override
    public String name() {
        return "ContextDisambiguationSkill";
    }

    @Override
    public String execute(ReviewCase reviewCase) {
        return "建议记录该样本的场景、上下文前后文、用户历史特征，用于后续语义模型精判";
    }
}

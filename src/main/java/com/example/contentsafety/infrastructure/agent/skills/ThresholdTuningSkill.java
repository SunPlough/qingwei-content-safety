package com.example.contentsafety.infrastructure.agent.skills;

import com.example.contentsafety.domain.enums.DecisionAction;
import com.example.contentsafety.infrastructure.agent.ReviewCase;
import com.example.contentsafety.infrastructure.agent.Skill;

public class ThresholdTuningSkill implements Skill {

    @Override
    public String name() {
        return "ThresholdTuningSkill";
    }

    @Override
    public String execute(ReviewCase reviewCase) {
        if (reviewCase.finalAction() == DecisionAction.PASS) {
            return "该样本被人工放行，建议检查是否存在误杀并适当放宽该场景阈值";
        }
        if (reviewCase.finalAction() == DecisionAction.REJECT) {
            return "该样本被人工确认违规，建议提高相同场景的风险权重";
        }
        return "该样本仍需更多样本支持后再调整阈值";
    }
}

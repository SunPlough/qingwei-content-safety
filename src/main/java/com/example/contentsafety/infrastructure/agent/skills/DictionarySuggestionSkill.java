package com.example.contentsafety.infrastructure.agent.skills;

import com.example.contentsafety.infrastructure.agent.ReviewCase;
import com.example.contentsafety.infrastructure.agent.Skill;

public class DictionarySuggestionSkill implements Skill {

    @Override
    public String name() {
        return "DictionarySuggestionSkill";
    }

    @Override
    public String execute(ReviewCase reviewCase) {
        if (reviewCase.suggestedWord() != null && !reviewCase.suggestedWord().isBlank()) {
            return "建议将词条『" + reviewCase.suggestedWord() + "』补充到类别『" + reviewCase.suggestedCategory() + "』词典中";
        }
        return "本次无新增词条建议";
    }
}

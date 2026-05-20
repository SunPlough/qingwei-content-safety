package com.example.contentsafety.application.semantic.skills;

import com.example.contentsafety.application.semantic.DetectionEnvironmentSkill;
import com.example.contentsafety.controller.dto.ModerationRequest;
import com.example.contentsafety.domain.enums.DetectionEnvironment;
import com.example.contentsafety.domain.model.EnvironmentSignal;
import com.example.contentsafety.domain.model.RuleHit;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class GamingEnvironmentSkill extends AbstractKeywordEnvironmentSkill implements DetectionEnvironmentSkill {

    private final List<String> gamingKeywords = list("游戏", "开黑", "上分", "段位", "排位", "队友", "打野", "中单", "adc", "辅助", "吃鸡", "moba", "fps", "泉水", "送人头", "团战", "对线", "电竞", "网吧");

    @Override
    public String name() { return "GamingEnvironmentSkill"; }

    @Override
    public List<EnvironmentSignal> detect(ModerationRequest request, List<RuleHit> hits) {
        String corpus = corpus(request);
        long matched = countMatches(corpus, gamingKeywords);
        if (matched == 0 && !"gaming".equalsIgnoreCase(trim(request.skill()))) {
            return List.of();
        }
        double score = 0.22 + Math.min(0.30, matched * 0.06);
        List<String> evidence = new ArrayList<>(matchedEvidence(corpus, gamingKeywords, "游戏语境线索：", 5));
        if ("gaming".equalsIgnoreCase(trim(request.skill()))) {
            score += 0.22;
            evidence.add("手动指定 Skill：GAMING");
        }
        return List.of(new EnvironmentSignal(name(), DetectionEnvironment.GAMING, score, evidence));
    }

    private String trim(String value) { return value == null ? "" : value.trim().toLowerCase(Locale.ROOT); }
}

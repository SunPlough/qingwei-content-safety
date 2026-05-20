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
public class SocialPlatformEnvironmentSkill extends AbstractKeywordEnvironmentSkill implements DetectionEnvironmentSkill {

    private final List<String> keywords = list("社交", "社区", "群聊", "评论", "评论区", "帖子", "弹幕", "论坛", "贴吧", "话题", "关注", "粉丝", "私信", "互喷", "对喷", "挂人", "网暴", "喷子", "嘴臭", "直播", "博主", "网友", "社群", "转发");

    @Override
    public String name() { return "SocialPlatformEnvironmentSkill"; }

    @Override
    public List<EnvironmentSignal> detect(ModerationRequest request, List<RuleHit> hits) {
        String corpus = corpus(request);
        long matched = countMatches(corpus, keywords);
        boolean forced = "social_platform".equalsIgnoreCase(trim(request.skill()));
        if (matched == 0 && !forced) {
            return List.of();
        }
        double score = 0.18 + Math.min(0.28, matched * 0.05);
        List<String> evidence = new ArrayList<>(matchedEvidence(corpus, keywords, "社交平台线索：", 6));
        if (forced) {
            score += 0.22;
            evidence.add("手动指定 Skill：SOCIAL_PLATFORM");
        }
        return List.of(new EnvironmentSignal(name(), DetectionEnvironment.SOCIAL_PLATFORM, score, evidence));
    }

    private String trim(String value) { return value == null ? "" : value.trim().toLowerCase(Locale.ROOT); }
}

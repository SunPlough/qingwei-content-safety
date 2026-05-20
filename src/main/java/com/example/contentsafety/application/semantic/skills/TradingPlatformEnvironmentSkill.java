package com.example.contentsafety.application.semantic.skills;

import com.example.contentsafety.application.semantic.DetectionEnvironmentSkill;
import com.example.contentsafety.controller.dto.ModerationRequest;
import com.example.contentsafety.domain.enums.DetectionEnvironment;
import com.example.contentsafety.domain.enums.RuleCategory;
import com.example.contentsafety.domain.model.EnvironmentSignal;
import com.example.contentsafety.domain.model.RuleHit;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Component
public class TradingPlatformEnvironmentSkill extends AbstractKeywordEnvironmentSkill implements DetectionEnvironmentSkill {

    private final List<String> keywords = list("交易", "平台", "商品", "店铺", "卖家", "买家", "订单", "下单", "客服", "售后", "发货", "物流", "货源", "代理", "代购", "返利", "优惠", "私聊", "加微", "vx", "wx", "qq", "tg", "飞机", "群号", "链接", "推广", "合作");

    @Override
    public String name() { return "TradingPlatformEnvironmentSkill"; }

    @Override
    public List<EnvironmentSignal> detect(ModerationRequest request, List<RuleHit> hits) {
        String corpus = corpus(request);
        long matched = countMatches(corpus, keywords);
        boolean adOrContact = hits.stream().anyMatch(hit -> hit.category() == RuleCategory.AD_SPAM || hit.category() == RuleCategory.CONTACT_OR_URL);
        boolean forced = "trading_platform".equalsIgnoreCase(trim(request.skill()));
        if (matched == 0 && !adOrContact && !forced) {
            return List.of();
        }
        double score = 0.20 + Math.min(0.30, matched * 0.05);
        List<String> evidence = new ArrayList<>(matchedEvidence(corpus, keywords, "交易平台线索：", 6));
        if (adOrContact) {
            score += 0.12;
            evidence.add("规则层已命中广告/联系方式线索");
        }
        if (forced) {
            score += 0.22;
            evidence.add("手动指定 Skill：TRADING_PLATFORM");
        }
        return List.of(new EnvironmentSignal(name(), DetectionEnvironment.TRADING_PLATFORM, score, evidence));
    }

    private String trim(String value) { return value == null ? "" : value.trim().toLowerCase(Locale.ROOT); }
}

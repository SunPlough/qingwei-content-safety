package com.example.contentsafety.infrastructure.rule;

import com.example.contentsafety.domain.model.RecallTextVariant;
import com.example.contentsafety.domain.model.RuleCoreHit;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 第一层“结构化规则增强”。
 *
 * 保持纯规则、纯确定性，不引入语义模型，主要补足：
 * 1. 连接符空格绕过（www. vip / a @ b . com）
 * 2. 联系方式别名拆分（v x / q q / t g）
 * 3. 导流意图 + 联系方式/域名/号码 组合
 */
@Component
public class StructuredRuleHeuristics {

    private static final Pattern CONTACT_ID_PATTERN = Pattern.compile(
            "(?i)(微信|weixin|vx|wx|qq|扣扣|q群|qq群|telegram|tg|电报|飞机|邮箱|mail|email|手机号|手机|电话|tel|联系|联系方式)" +
                    "[\\s:=：,，;；/\\\\|_\\-]*" +
                    "([a-z][a-z0-9_-]{4,31}|[1-9][0-9]{4,16}|1[3-9][0-9]{9})"
    );

    private static final Pattern LONG_DIGIT_PATTERN = Pattern.compile("(?<!\\d)([1-9]\\d{5,16})(?!\\d)");
    private static final Pattern PHONE_PATTERN = Pattern.compile("(?<!\\d)(1[3-9]\\d{9})(?!\\d)");
    private static final Pattern QQ_GROUP_PATTERN = Pattern.compile("(?i)(?:q群|qq群|群号|加群|进群|拉群)[\\s:=：,，;；/\\\\|_\\-]*([1-9]\\d{4,14})");
    private static final Pattern URLISH_PATTERN = Pattern.compile("(?i)(?:https?://|www\\.|(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+(?:com|cn|net|org|top|vip|xyz|shop|site|cc|io|co|me|tv))(?:/\\S*)?");
    private static final Pattern SPACED_URLISH_PATTERN = Pattern.compile("(?i)(?:https?\\s*[:：]\\s*[\\/／]\\s*[\\/／]\\s*)?(?:www\\s*[.。．｡]\\s*)?(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\s*[.。．｡]\\s*)+(?:com|cn|net|org|top|vip|xyz|shop|site|cc|io|co|me|tv)(?:\\s*[\\/／]\\s*\\S*)?");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("(?i)[a-z0-9._%+-]{2,64}@[a-z0-9.-]{2,253}\\.[a-z]{2,20}");
    private static final Pattern SPACED_EMAIL_PATTERN = Pattern.compile("(?i)[a-z0-9._%+-]{2,64}\\s*@\\s*[a-z0-9.-]{2,253}\\s*[.。．｡]\\s*[a-z]{2,20}");
    private static final Pattern SEPARATOR_SPLIT_CONTACT_PATTERN = Pattern.compile(
            "(?i)(?:v[\\s\\p{Punct}_-]*x|w[\\s\\p{Punct}_-]*x|q[\\s\\p{Punct}_-]*q|t[\\s\\p{Punct}_-]*g)"
    );

    private static final Pattern INTENT_PATTERN = Pattern.compile(
            "(?:加我|加下|联系我|联系下|私聊|私我|咨询|合作|招代理|代理|货源|一手货源|兼职|推广|导流|引流|返利|福利|下单|出货|拉群|进群|群聊|扫码|详聊|商务合作|渠道)"
    );

    private static final Pattern CONTACT_TOKEN_PATTERN = Pattern.compile(
            "(?i)(微信|weixin|vx|wx|qq|扣扣|q群|qq群|telegram|tg|电报|飞机|邮箱|mail|email|手机号|手机|电话|tel|链接|网址|官网|域名|群号|二维码|www|http)"
    );

    public List<RuleCoreHit> detect(List<RecallTextVariant> variants) {
        Map<String, RuleCoreHit> result = new LinkedHashMap<>();
        for (RecallTextVariant variant : variants) {
            String text = variant.text();
            if (text == null || text.isBlank()) {
                continue;
            }

            collectByPattern(CONTACT_ID_PATTERN, text, variant, result,
                    List.of("广告", "联系方式"),
                    "structured rule: contact token + account id");
            collectByPattern(QQ_GROUP_PATTERN, text, variant, result,
                    List.of("广告", "联系方式"),
                    "structured rule: group invitation + numeric group id");
            collectByPattern(EMAIL_PATTERN, text, variant, result,
                    List.of("联系方式"),
                    "structured rule: email address");
            collectByPattern(SPACED_EMAIL_PATTERN, text, variant, result,
                    List.of("广告", "联系方式"),
                    "structured rule: spaced email address");
            collectByPattern(URLISH_PATTERN, text, variant, result,
                    List.of("广告", "联系方式"),
                    "structured rule: url or domain");
            collectByPattern(SPACED_URLISH_PATTERN, text, variant, result,
                    List.of("广告", "联系方式"),
                    "structured rule: spaced url or domain");

            if (INTENT_PATTERN.matcher(text).find() && CONTACT_TOKEN_PATTERN.matcher(text).find()) {
                addHit(result,
                        snippet(text, "意图词+联系方式组合"),
                        variant,
                        "structured rule: drainage intent + contact token",
                        List.of("广告"));
            }

            boolean separatorSplitToken = SEPARATOR_SPLIT_CONTACT_PATTERN.matcher(text).find();
            if (separatorSplitToken) {
                Matcher longDigit = LONG_DIGIT_PATTERN.matcher(text);
                while (longDigit.find()) {
                    addHit(result,
                            text.substring(Math.max(0, longDigit.start() - 8), Math.min(text.length(), longDigit.end() + 8)),
                            variant,
                            "structured rule: split contact alias + long numeric id",
                            List.of("广告", "联系方式"));
                }
            }

            if (INTENT_PATTERN.matcher(text).find()) {
                Matcher phoneMatcher = PHONE_PATTERN.matcher(text);
                while (phoneMatcher.find()) {
                    addHit(result,
                            phoneMatcher.group(1),
                            variant,
                            "structured rule: drainage intent + phone number",
                            List.of("广告", "联系方式"));
                }
            }
        }
        return new ArrayList<>(result.values());
    }

    private void collectByPattern(Pattern pattern,
                                  String text,
                                  RecallTextVariant variant,
                                  Map<String, RuleCoreHit> sink,
                                  List<String> tags,
                                  String evidence) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            String matched = matcher.group();
            addHit(sink, matched, variant, evidence, tags);
        }
    }

    private void addHit(Map<String, RuleCoreHit> sink,
                        String matched,
                        RecallTextVariant variant,
                        String evidence,
                        List<String> tags) {
        if (matched == null || matched.isBlank()) {
            return;
        }
        String key = variant.name() + "|" + matched.toLowerCase(Locale.ROOT) + "|" + evidence;
        sink.putIfAbsent(key, new RuleCoreHit(
                matched,
                variant.name(),
                variant.normalized(),
                evidence + " (" + variant.description() + ")",
                tags
        ));
    }

    private String snippet(String text, String fallback) {
        String cleaned = text.replaceAll("\\s+", " ").trim();
        if (cleaned.isBlank()) {
            return fallback;
        }
        return cleaned.length() <= 48 ? cleaned : cleaned.substring(0, 48);
    }
}

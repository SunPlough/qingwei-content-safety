package com.example.contentsafety.infrastructure.rule;

import com.example.contentsafety.domain.model.RecallTextVariant;
import com.github.houbb.opencc4j.util.ZhConverterUtil;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class TextNormalizationService {

    private static final Pattern INVISIBLE_PATTERN = Pattern.compile("[\\u00AD\\u034F\\u061C\\u115F\\u1160\\u17B4\\u17B5\\u180B-\\u180D\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\uFE00-\\uFE0F\\uFEFF\\p{Cf}]");
    private static final Pattern SEPARATOR_PATTERN = Pattern.compile("[\\p{Punct}\\p{IsPunctuation}\\p{Z}\\s]+", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern REPEAT_PATTERN = Pattern.compile("(.)\\1{2,}");
    private static final Pattern SINGLE_CHAR_RUN_PATTERN = Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])(?:[\\p{L}\\p{N}]\\s+){2,}[\\p{L}\\p{N}](?![\\p{L}\\p{N}])");
    private static final Pattern URL_CONNECTOR_SPACE_PATTERN = Pattern.compile("\\s*([.@:/\\\\_\\-。．｡：／＠])\\s*");
    private static final Pattern SPACED_DOT_PATTERN = Pattern.compile("(?iu)([a-z0-9]{1,63})\\s*[.。．｡]\\s*([a-z0-9]{1,63})");
    private static final Pattern SPACED_AT_PATTERN = Pattern.compile("(?iu)([a-z0-9._%+-]{1,64})\\s*@\\s*([a-z0-9.-]{1,253})");
    private static final Pattern DOMAIN_GAP_PATTERN = Pattern.compile("(?iu)(www)\\s*[.。．｡]\\s*([a-z0-9-]{1,63})");

    private final Map<String, String> homophoneMap;
    private final Map<String, String> confusableMap;

    public TextNormalizationService(LocalDictionaryRepository repository) {
        this.homophoneMap = repository.loadHomophoneMap();
        this.confusableMap = loadProperties("dict/confusables-lite.properties");
    }

    public String normalizeForRecall(String input) {
        List<RecallTextVariant> variants = buildRecallVariants(input);
        return variants.stream()
                .filter(RecallTextVariant::normalized)
                .map(RecallTextVariant::text)
                .max(java.util.Comparator.comparingInt(String::length))
                .orElse(input == null ? "" : input);
    }

    public List<RecallTextVariant> buildRecallVariants(String input) {
        if (input == null || input.isBlank()) {
            return List.of(new RecallTextVariant("raw", "", false, "原始文本"));
        }

        List<RecallTextVariant> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();

        appendVariant(result, seen, new RecallTextVariant("raw", input, false, "原始文本"));
        addPipelineVariants(result, seen, "base", input, "原始文本路径");

        String simplified = toSimplified(input);
        if (!simplified.equals(input)) {
            appendVariant(result, seen, new RecallTextVariant("traditional-to-simple", simplified, true, "繁体转简体并行检测门"));
            addPipelineVariants(result, seen, "trad-simple", simplified, "繁体转简体并行检测路径");
        }

        return result;
    }

    private void addPipelineVariants(List<RecallTextVariant> out, Set<String> seen, String prefix, String rawInput, String sourceDescription) {
        String nfkc = normalizeUnicode(rawInput);
        String invisibleStripped = stripInvisible(nfkc);
        String confusableFolded = applyMap(invisibleStripped, confusableMap);
        String homophoneFolded = applyMap(confusableFolded, homophoneMap);
        String singleCharCondensed = condenseSingleCharRuns(homophoneFolded);
        String contactCanonical = canonicalizeContactAliases(singleCharCondensed);
        String connectorTightened = tightenUrlAndContactConnectors(contactCanonical);
        String separatorCollapsed = stripSeparators(contactCanonical);
        String compactAggressive = stripSeparators(collapseRepeats(connectorTightened));

        appendVariant(out, seen, new RecallTextVariant(prefix + "-nfkc", nfkc, true, sourceDescription + " / NFKC + 小写 + 重复压缩"));
        appendVariant(out, seen, new RecallTextVariant(prefix + "-invisible-stripped", invisibleStripped, true, sourceDescription + " / 去除零宽和格式控制字符"));
        appendVariant(out, seen, new RecallTextVariant(prefix + "-confusable-folded", confusableFolded, true, sourceDescription + " / 常见 Unicode 混淆字符折叠"));
        appendVariant(out, seen, new RecallTextVariant(prefix + "-homophone-folded", homophoneFolded, true, sourceDescription + " / 谐音和别名映射"));
        appendVariant(out, seen, new RecallTextVariant(prefix + "-single-char-condensed", singleCharCondensed, true, sourceDescription + " / 单字母单数字拆分压缩"));
        appendVariant(out, seen, new RecallTextVariant(prefix + "-contact-canonical", contactCanonical, true, sourceDescription + " / 联系方式别名归一"));
        appendVariant(out, seen, new RecallTextVariant(prefix + "-connector-tightened", connectorTightened, true, sourceDescription + " / 收紧 URL/邮箱/域名连接符空格"));
        appendVariant(out, seen, new RecallTextVariant(prefix + "-separator-collapsed", separatorCollapsed, true, sourceDescription + " / 移除空格和分隔符"));
        appendVariant(out, seen, new RecallTextVariant(prefix + "-compact-aggressive", compactAggressive, true, sourceDescription + " / 收紧连接符 + 去分隔符 + 重复压缩"));
    }

    private void appendVariant(List<RecallTextVariant> out, Set<String> seen, RecallTextVariant variant) {
        if (variant == null || variant.text() == null || variant.text().isBlank()) {
            return;
        }
        String key = variant.name() + "|" + variant.text();
        if (seen.add(key)) {
            out.add(variant);
        }
    }

    private String normalizeUnicode(String input) {
        return collapseRepeats(Normalizer.normalize(input, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT));
    }

    private String stripInvisible(String input) {
        return INVISIBLE_PATTERN.matcher(input).replaceAll("");
    }

    private String stripSeparators(String input) {
        return SEPARATOR_PATTERN.matcher(input).replaceAll("");
    }

    private String collapseRepeats(String input) {
        return REPEAT_PATTERN.matcher(input).replaceAll("$1$1");
    }

    private String applyMap(String input, Map<String, String> mapping) {
        String result = input;
        for (Map.Entry<String, String> entry : mapping.entrySet()) {
            result = result.replace(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private String toSimplified(String input) {
        try {
            if (ZhConverterUtil.containsTraditional(input)) {
                return ZhConverterUtil.toSimple(input);
            }
            return input;
        } catch (Throwable ignored) {
            return input;
        }
    }

    private String condenseSingleCharRuns(String input) {
        Matcher matcher = SINGLE_CHAR_RUN_PATTERN.matcher(input);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String condensed = matcher.group().replaceAll("\\s+", "");
            matcher.appendReplacement(sb, Matcher.quoteReplacement(condensed));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private String canonicalizeContactAliases(String input) {
        String text = input;
        text = text.replaceAll("(?i)(?:v[\\s\\p{Punct}_-]*x|w[\\s\\p{Punct}_-]*x|w[\\s\\p{Punct}_-]*e[\\s\\p{Punct}_-]*i[\\s\\p{Punct}_-]*x[\\s\\p{Punct}_-]*i[\\s\\p{Punct}_-]*n)", " 微信 ");
        text = text.replaceAll("(?i)(?:q[\\s\\p{Punct}_-]*q|扣[\\s\\p{Punct}_-]*扣)", " QQ ");
        text = text.replaceAll("(?i)(?:t[\\s\\p{Punct}_-]*g|tele[\\s\\p{Punct}_-]*gram|电[\\s\\p{Punct}_-]*报|飞[\\s\\p{Punct}_-]*机)", " telegram ");
        text = text.replaceAll("(?i)(?:m[\\s\\p{Punct}_-]*a[\\s\\p{Punct}_-]*i[\\s\\p{Punct}_-]*l|e[\\s\\p{Punct}_-]*m[\\s\\p{Punct}_-]*a[\\s\\p{Punct}_-]*i[\\s\\p{Punct}_-]*l)", " email ");
        text = text.replaceAll("(?i)(?:w[\\s\\p{Punct}_-]*w[\\s\\p{Punct}_-]*w)", " www ");
        return text;
    }

    private String tightenUrlAndContactConnectors(String input) {
        String text = input
                .replace('。', '.')
                .replace('．', '.')
                .replace('｡', '.')
                .replace('：', ':')
                .replace('／', '/');
        text = URL_CONNECTOR_SPACE_PATTERN.matcher(text).replaceAll("$1");
        text = normalizeSpacedDomains(text);
        text = normalizeSpacedEmails(text);
        text = text.replaceAll("(?i)h\\s*t\\s*t\\s*p\\s*s?", "http");
        text = text.replaceAll("(?i)w\\s*w\\s*w", "www");
        return text;
    }

    private String normalizeSpacedDomains(String input) {
        String text = input;
        Matcher matcher = DOMAIN_GAP_PATTERN.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(sb, matcher.group(1) + "." + matcher.group(2));
        }
        matcher.appendTail(sb);
        text = sb.toString();

        matcher = SPACED_DOT_PATTERN.matcher(text);
        sb = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(sb, matcher.group(1) + "." + matcher.group(2));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private String normalizeSpacedEmails(String input) {
        Matcher matcher = SPACED_AT_PATTERN.matcher(input);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(sb, matcher.group(1) + "@" + matcher.group(2));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private Map<String, String> loadProperties(String path) {
        Properties properties = new Properties();
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            properties.load(new InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new IllegalStateException("无法读取归一化映射文件: " + path, e);
        }
        Map<String, String> result = new LinkedHashMap<>();
        properties.forEach((k, v) -> result.put(String.valueOf(k), String.valueOf(v)));
        return result;
    }
}

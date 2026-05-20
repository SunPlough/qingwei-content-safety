package com.example.contentsafety.application.reflection;

import com.example.contentsafety.domain.model.reflection.ReflectionAsset;
import com.example.contentsafety.domain.model.reflection.ReflectionMemoryCase;
import com.example.contentsafety.domain.model.reflection.ReflectionRuntimeConfig;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class OfflineReflectionService {

    private final ReflectionMemoryService reflectionMemoryService;
    private final TrainingAssetPipelineService trainingAssetPipelineService;
    private final ReflectionConfigService reflectionConfigService;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build();
    private final AtomicReference<Map<String, Object>> status = new AtomicReference<>(Map.of(
            "state", "idle",
            "message", "尚未执行离线反思",
            "log", "",
            "updatedAt", Instant.now().toString(),
            "generated", 0
    ));
    private final AtomicBoolean running = new AtomicBoolean(false);

    public OfflineReflectionService(ReflectionMemoryService reflectionMemoryService,
                                    TrainingAssetPipelineService trainingAssetPipelineService,
                                    ReflectionConfigService reflectionConfigService,
                                    ObjectMapper objectMapper) {
        this.reflectionMemoryService = reflectionMemoryService;
        this.trainingAssetPipelineService = trainingAssetPipelineService;
        this.reflectionConfigService = reflectionConfigService;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> status() {
        return status.get();
    }

    public ReflectionRuntimeConfig config() {
        return reflectionConfigService.get();
    }

    public ReflectionRuntimeConfig updateConfig(ReflectionRuntimeConfig update) {
        return reflectionConfigService.update(update);
    }

    public Map<String, Object> startReflectLatest() {
        ReflectionRuntimeConfig config = reflectionConfigService.get();
        if (!config.isEnabled()) {
            setStatus("disabled", "离线反思已禁用", List.of("当前配置 enabled=false"), 0);
            return Map.of("accepted", false, "reason", "disabled");
        }
        if (!running.compareAndSet(false, true)) {
            appendLog("已有反思任务正在运行");
            return Map.of("accepted", false, "reason", "running");
        }
        setStatus("running", "反思任务已启动", List.of("准备读取最新 Memory..."), 0);
        CompletableFuture.runAsync(() -> {
            int generated = 0;
            List<String> log = new ArrayList<>();
            try {
                List<ReflectionMemoryCase> cases = reflectionMemoryService.latest(Math.max(1, config.getMaxCasesPerRun()));
                log.add("本次读取 Memory 样本数: " + cases.size());
                if (cases.isEmpty()) {
                    setStatus("success", "没有可反思的新样本", log, 0);
                    return;
                }
                for (int i = 0; i < cases.size(); i++) {
                    ReflectionMemoryCase item = cases.get(i);
                    log.add("处理 case=" + item.caseId() + " skill=" + normalizeSkill(item.selectedSkill()) + " (" + (i + 1) + "/" + cases.size() + ")");
                    ReflectionAsset asset = reflectOne(item, config, log);
                    trainingAssetPipelineService.saveReflectionAsset(asset);
                    generated++;
                    setStatus("running", "正在反思第 " + (i + 1) + "/" + cases.size() + " 条", log, generated);
                }
                setStatus("success", "离线反思完成", log, generated);
            } catch (Exception e) {
                log.add("反思异常: " + e.getMessage());
                setStatus("failed", "离线反思失败", log, generated);
            } finally {
                running.set(false);
            }
        });
        return Map.of("accepted", true);
    }

    private ReflectionAsset reflectOne(ReflectionMemoryCase item, ReflectionRuntimeConfig config, List<String> log) {
        boolean useDeepSeek = "deepseek".equalsIgnoreCase(safe(config.getProvider()))
                && !safe(config.getApiKey()).isBlank();
        if (useDeepSeek) {
            try {
                log.add("调用 DeepSeek: model=" + safe(config.getModel()));
                ReflectionAsset asset = callDeepSeek(item, config);
                log.add("DeepSeek 完成 case=" + item.caseId() + " -> " + asset.correctedLabel());
                return asset;
            } catch (Exception e) {
                log.add("DeepSeek 调用失败，回退启发式反思: " + e.getMessage());
            }
        } else {
            log.add("未配置 DeepSeek API，使用启发式反思");
        }
        return heuristicFallback(item);
    }

    private ReflectionAsset callDeepSeek(ReflectionMemoryCase item, ReflectionRuntimeConfig config) throws Exception {
        String prompt = buildPrompt(item);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", config.getModel());
        payload.put("temperature", config.getTemperature());
        payload.put("stream", false);
        payload.put("messages", List.of(
                Map.of("role", "system", "content", "你是内容安全离线反思器。你的任务不是最终封禁，而是判断原检测是否合理，并输出可用于训练的严格 JSON。禁止输出解释性散文，只输出 JSON。"),
                Map.of("role", "user", "content", prompt)
        ));
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(trimBase(config.getApiBase()) + "/chat/completions"))
                .timeout(Duration.ofSeconds(Math.max(30, config.getRequestTimeoutSeconds())))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + config.getApiKey())
                .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("HTTP " + response.statusCode() + ": " + response.body());
        }
        JsonNode root = objectMapper.readTree(response.body());
        String content = root.path("choices").path(0).path("message").path("content").asText("");
        Map<String, Object> parsed = parseJsonObject(content);
        String skill = normalizeSkill(item.selectedSkill());
        String correctedLabel = asString(parsed.get("corrected_label"), "normal");
        String reflectionJudgment = asString(parsed.get("reflection_judgment"), correctedLabel.equals("normal") ? "reasonable" : "unreasonable");
        String rootCause = asString(parsed.get("root_cause"), "unknown");
        String speechAct = asString(parsed.get("speech_act"), "normal");
        String targetType = asString(parsed.get("target_type"), "none");
        double confidence = asDouble(parsed.get("confidence"), correctedLabel.equals("normal") ? 0.68 : 0.86);
        boolean shouldTrain = asBoolean(parsed.get("should_train"), !"normal".equals(correctedLabel));
        boolean requiresHumanCheck = asBoolean(parsed.get("requires_human_check"), confidence < 0.80 || "unreasonable".equals(reflectionJudgment));
        List<String> variants = asStringList(parsed.get("variants"));
        return trainingAssetPipelineService.createAsset(
                item.caseId(),
                skill,
                item.originalDecision(),
                reflectionJudgment,
                correctedLabel,
                rootCause,
                speechAct,
                targetType,
                confidence,
                shouldTrain,
                requiresHumanCheck,
                variants
        );
    }

    private ReflectionAsset heuristicFallback(ReflectionMemoryCase item) {
        String skill = normalizeSkill(item.selectedSkill());
        String corpus = ((item.text() == null ? "" : item.text()) + "\n" + (item.context() == null ? "" : item.context())).toLowerCase(Locale.ROOT);
        String correctedLabel = "normal";
        String rootCause = "acceptable";
        String speechAct = "normal";
        String targetType = "none";
        boolean requiresHumanCheck = false;
        double confidence = 0.66;
        if (corpus.contains("队友") || corpus.contains("送人头") || corpus.contains("评论区") || corpus.contains("挂人") || corpus.contains("废物") || corpus.contains("傻")) {
            correctedLabel = "insult";
            rootCause = "context_misunderstanding";
            speechAct = "attack";
            targetType = skill.equals("social_platform") ? "user_or_group" : "peer";
            requiresHumanCheck = true;
            confidence = 0.81;
        }
        if (corpus.contains("vx") || corpus.contains("wx") || corpus.contains("qq") || corpus.contains("私聊") || corpus.contains("货源") || corpus.contains("站外")) {
            correctedLabel = "ad_spam";
            rootCause = "diversion_pattern";
            speechAct = "diversion";
            targetType = "contact_channel";
            requiresHumanCheck = false;
            confidence = 0.87;
        }
        if (corpus.contains("裸") || corpus.contains("成人视频") || corpus.contains("约炮")) {
            correctedLabel = "pornography";
            rootCause = "explicit_sexual_content";
            speechAct = "induction";
            targetType = "content_receiver";
            requiresHumanCheck = false;
            confidence = 0.92;
        }
        return trainingAssetPipelineService.createAsset(
                item.caseId(),
                skill,
                item.originalDecision(),
                correctedLabel.equals("normal") ? "reasonable" : "unreasonable",
                correctedLabel,
                rootCause,
                speechAct,
                targetType,
                confidence,
                !"normal".equals(correctedLabel),
                requiresHumanCheck,
                heuristicVariants(item)
        );
    }

    private List<String> heuristicVariants(ReflectionMemoryCase item) {
        String text = safe(item.text());
        List<String> variants = new ArrayList<>();
        if (text.contains("vx")) variants.add(text.replace("vx", "v x"));
        if (text.contains("评论区")) variants.add(text.replace("评论区", "评 论 区"));
        if (text.contains("队友")) variants.add(text.replace("队友", "d y"));
        return variants;
    }

    private String buildPrompt(ReflectionMemoryCase item) {
        return "请基于以下信息，判断原检测是否合理，并输出严格 JSON。\n" +
                "要求字段：reflection_judgment, corrected_label, root_cause, speech_act, target_type, confidence, should_train, requires_human_check, variants。\n" +
                "字段约束：\n" +
                "- reflection_judgment 只能是 reasonable 或 unreasonable\n" +
                "- corrected_label 只能是 normal / insult / ad_spam / pornography / ideology\n" +
                "- speech_act 只能是 normal / attack / quote / joke / diversion / induction\n" +
                "- confidence 为 0~1 小数\n" +
                "- variants 为字符串数组，可为空\n" +
                "你必须根据上下文、规则证据和所选 skill 来复判。\n\n" +
                "skill=" + normalizeSkill(item.selectedSkill()) + "\n" +
                "text=" + safe(item.text()) + "\n" +
                "context=" + safe(item.context()) + "\n" +
                "rule_evidence=" + String.join("; ", item.ruleEvidence() == null ? List.of() : item.ruleEvidence()) + "\n" +
                "original_decision=" + safe(item.originalDecision()) + "\n" +
                "original_reason=" + safe(item.originalReason()) + "\n" +
                "human_label=" + safe(item.humanLabel()) + "\n" +
                "source=" + safe(item.source()) + "\n";
    }

    private Map<String, Object> parseJsonObject(String content) throws Exception {
        String trimmed = content == null ? "" : content.trim();
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start >= 0 && end > start) {
            trimmed = trimmed.substring(start, end + 1);
        }
        return objectMapper.readValue(trimmed, new TypeReference<>() {});
    }

    private void setStatus(String state, String message, List<String> logLines, int generated) {
        status.set(Map.of(
                "state", state,
                "message", message,
                "log", String.join(System.lineSeparator(), logLines),
                "updatedAt", Instant.now().toString(),
                "generated", generated,
                "config", summaryConfig()
        ));
    }

    private void appendLog(String line) {
        Map<String, Object> current = new LinkedHashMap<>(status.get());
        String log = safe((String) current.get("log"));
        log = log.isBlank() ? line : (log + System.lineSeparator() + line);
        current.put("log", log);
        current.put("updatedAt", Instant.now().toString());
        status.set(current);
    }

    private Map<String, Object> summaryConfig() {
        ReflectionRuntimeConfig c = reflectionConfigService.get();
        return Map.of(
                "enabled", c.isEnabled(),
                "provider", safe(c.getProvider()),
                "apiBase", safe(c.getApiBase()),
                "model", safe(c.getModel()),
                "maxCasesPerRun", c.getMaxCasesPerRun(),
                "apiConfigured", !safe(c.getApiKey()).isBlank()
        );
    }

    private String normalizeSkill(String skill) {
        if (skill == null || skill.isBlank()) return "gaming";
        return skill.trim().toLowerCase(Locale.ROOT);
    }

    private String trimBase(String apiBase) {
        String base = safe(apiBase).trim();
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        if (base.endsWith("/v1")) return base;
        return base;
    }

    private String safe(String value) {
        return value == null ? "" : value;
    }

    private String asString(Object value, String fallback) {
        if (value == null) return fallback;
        String text = String.valueOf(value).trim();
        return text.isBlank() ? fallback : text;
    }

    private boolean asBoolean(Object value, boolean fallback) {
        if (value == null) return fallback;
        if (value instanceof Boolean b) return b;
        String text = String.valueOf(value).trim().toLowerCase(Locale.ROOT);
        if ("true".equals(text)) return true;
        if ("false".equals(text)) return false;
        return fallback;
    }

    private double asDouble(Object value, double fallback) {
        if (value == null) return fallback;
        if (value instanceof Number number) return number.doubleValue();
        try { return Double.parseDouble(String.valueOf(value)); } catch (Exception ignored) { return fallback; }
    }

    private List<String> asStringList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).filter(item -> !item.isBlank()).limit(8).toList();
        }
        return List.of();
    }
}

package com.example.contentsafety.application.semantic;

import com.example.contentsafety.config.ContentSafetyProperties;
import com.example.contentsafety.domain.enums.DetectionEnvironment;
import com.example.contentsafety.domain.model.SkillDeploymentManifest;
import com.example.contentsafety.domain.model.SkillModelManifest;
import com.example.contentsafety.domain.model.SkillModelPrediction;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
public class SkillModelInferenceService {

    private final SkillModelRegistryService registryService;
    private final ContentSafetyProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public SkillModelInferenceService(SkillModelRegistryService registryService,
                                      ContentSafetyProperties properties,
                                      ObjectMapper objectMapper) {
        this.registryService = registryService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Math.max(5, properties.getTrainer().getInferenceTimeoutSeconds())))
                .build();
    }

    public SkillModelPrediction predict(DetectionEnvironment environment, String text, List<String> contextLines) {
        if (environment == null || environment == DetectionEnvironment.GENERAL) {
            return SkillModelPrediction.unavailable("GENERAL", "GENERAL 语境不加载独立神经模型");
        }
        Optional<SkillDeploymentManifest> deploymentOptional = registryService.loadDeployment(environment);
        if (deploymentOptional.isPresent()) {
            SkillDeploymentManifest manifest = deploymentOptional.get();
            String provider = Optional.ofNullable(properties.getTrainer().getInferenceProvider()).orElse("onnx_local_python");
            if ("triton_http".equalsIgnoreCase(provider) && manifest.tritonReady()) {
                SkillModelPrediction prediction = predictViaTriton(environment, manifest, text, contextLines);
                if (prediction.available()) {
                    return prediction;
                }
            }
            if (manifest.onnxReady()) {
                SkillModelPrediction prediction = predictViaLocalOnnx(environment, manifest, text, contextLines);
                if (prediction.available()) {
                    return prediction;
                }
            }
            return SkillModelPrediction.unavailable(environment.name(), "ONNX/Triton 产物存在，但当前推理不可用：" + (manifest.note() == null ? "请检查运行环境" : manifest.note()));
        }
        return legacyPredict(environment, text, contextLines);
    }

    private SkillModelPrediction predictViaLocalOnnx(DetectionEnvironment environment,
                                                     SkillDeploymentManifest manifest,
                                                     String text,
                                                     List<String> contextLines) {
        try {
            List<String> command = new ArrayList<>(resolvePythonCommand());
            if (command.isEmpty()) {
                return SkillModelPrediction.unavailable(environment.name(), "未找到 Python，无法执行本地 ONNX 推理脚本");
            }
            command.add(properties.getTrainer().getInferenceScriptPath());
            command.add("--model-root");
            command.add(properties.getTrainer().getModelDir());
            command.add("--skill");
            command.add(envFolder(environment));
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.redirectErrorStream(true);
            Process process = builder.start();
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("text", text == null ? "" : text);
            payload.put("contextLines", contextLines == null ? List.of() : contextLines);
            try (OutputStreamWriter writer = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8)) {
                writer.write(objectMapper.writeValueAsString(payload));
                writer.flush();
            }
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank()) {
                        output.append(line.trim());
                    }
                }
            }
            int exit = process.waitFor();
            if (exit != 0) {
                return SkillModelPrediction.unavailable(environment.name(), "本地 ONNX 推理脚本执行失败，退出码=" + exit);
            }
            if (output.isEmpty()) {
                return SkillModelPrediction.unavailable(environment.name(), "本地 ONNX 推理脚本没有返回结果");
            }
            Map<String, Object> response = objectMapper.readValue(output.toString(), new TypeReference<>() {});
            return predictionFromMap(environment.name(), response, "onnx_local_python");
        } catch (Exception e) {
            return SkillModelPrediction.unavailable(environment.name(), "本地 ONNX 推理异常: " + e.getMessage());
        }
    }

    private SkillModelPrediction predictViaTriton(DetectionEnvironment environment,
                                                  SkillDeploymentManifest manifest,
                                                  String text,
                                                  List<String> contextLines) {
        try {
            String modelName = manifest.tritonModelName();
            if (modelName == null || modelName.isBlank()) {
                modelName = properties.getTrainer().getTritonModelPrefix() + envFolder(environment) + "_moderation";
            }
            Map<String, Object> requestMap = new LinkedHashMap<>();
            List<Map<String, Object>> inputs = new ArrayList<>();
            inputs.add(tritonBytesInput("TEXT", text == null ? "" : text));
            inputs.add(tritonBytesInput("CONTEXT", contextLines == null ? "" : String.join("\n", contextLines)));
            requestMap.put("inputs", inputs);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(properties.getTrainer().getTritonUrl() + "/v2/models/" + modelName + "/infer"))
                    .timeout(Duration.ofSeconds(Math.max(5, properties.getTrainer().getInferenceTimeoutSeconds())))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(requestMap), StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() / 100 != 2) {
                return SkillModelPrediction.unavailable(environment.name(), "Triton HTTP 返回非 2xx: " + response.statusCode());
            }
            Map<String, Object> payload = objectMapper.readValue(response.body(), new TypeReference<>() {});
            return predictionFromTritonPayload(environment.name(), payload);
        } catch (Exception e) {
            return SkillModelPrediction.unavailable(environment.name(), "Triton 推理异常: " + e.getMessage());
        }
    }

    private Map<String, Object> tritonBytesInput(String name, String value) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("name", name);
        input.put("shape", List.of(1));
        input.put("datatype", "BYTES");
        input.put("data", List.of(value));
        return input;
    }

    private SkillModelPrediction predictionFromTritonPayload(String skill, Map<String, Object> payload) {
        Object outputsObj = payload.get("outputs");
        if (!(outputsObj instanceof List<?> outputs)) {
            return SkillModelPrediction.unavailable(skill, "Triton 返回格式异常：缺少 outputs");
        }
        Map<String, Object> outputMap = new LinkedHashMap<>();
        for (Object item : outputs) {
            if (item instanceof Map<?, ?> map) {
                Object name = map.get("name");
                Object data = map.get("data");
                if (name != null && data instanceof List<?> values && !values.isEmpty()) {
                    outputMap.put(String.valueOf(name), values.get(0));
                }
            }
        }
        return predictionFromMap(skill, outputMap, "triton_http");
    }

    private SkillModelPrediction predictionFromMap(String skill, Map<String, Object> response, String source) {
        String label = String.valueOf(response.getOrDefault("label", response.getOrDefault("LABEL", "normal")));
        double confidence = parseDouble(response.getOrDefault("confidence", response.getOrDefault("CONFIDENCE", 0.0)));
        double risk = parseDouble(response.getOrDefault("risk", response.getOrDefault("RISK", riskForLabel(label))));
        String status = String.valueOf(response.getOrDefault("status", response.getOrDefault("STATUS", source)));
        List<String> evidence = new ArrayList<>();
        evidence.add("runtime=" + source);
        evidence.add("预测标签=" + label);
        evidence.add("模型置信度=" + round(confidence));
        if (response.containsKey("note")) {
            evidence.add(String.valueOf(response.get("note")));
        }
        return new SkillModelPrediction(true, skill, label, round(confidence), round(risk), evidence, status);
    }

    private SkillModelPrediction legacyPredict(DetectionEnvironment environment, String text, List<String> contextLines) {
        Optional<SkillModelManifest> optional = registryService.loadLegacyManifest(environment);
        if (optional.isEmpty()) {
            return SkillModelPrediction.unavailable(environment.name(), "当前 Skill 尚未训练 ONNX 模型，也没有旧版 manifest 模型");
        }
        SkillModelManifest manifest = optional.get();
        String corpus = buildCorpus(text, contextLines);
        int[] ids = toIds(corpus, manifest);
        double[] avgEmbedding = averageEmbedding(ids, manifest);
        double[] logits = logits(avgEmbedding, manifest);
        double[] probs = softmax(logits);
        int bestIndex = argmax(probs);
        String label = manifest.labels().get(bestIndex);
        double confidence = probs[bestIndex];
        double risk = riskForLabel(label);
        if (environment == DetectionEnvironment.TRADING_PLATFORM && "ad_spam".equals(label)) {
            risk = 0.84;
        }
        if (environment == DetectionEnvironment.SOCIAL_PLATFORM && "insult".equals(label)) {
            risk = 0.82;
        }
        if (environment == DetectionEnvironment.GAMING && "insult".equals(label)) {
            risk = 0.86;
        }
        List<String> evidence = new ArrayList<>();
        evidence.add("runtime=legacy_manifest");
        evidence.add("预测标签=" + label);
        evidence.add("模型置信度=" + round(confidence));
        return new SkillModelPrediction(true, environment.name(), label, round(confidence), round(risk), evidence, "legacy_manifest");
    }

    private String buildCorpus(String text, List<String> contextLines) {
        StringBuilder sb = new StringBuilder();
        if (text != null) {
            sb.append(text);
        }
        if (contextLines != null) {
            for (String line : contextLines) {
                if (line != null && !line.isBlank()) {
                    if (sb.length() > 0) {
                        sb.append('\n');
                    }
                    sb.append(line);
                }
            }
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private int[] toIds(String corpus, SkillModelManifest manifest) {
        int max = Math.max(1, manifest.maxSeqLen());
        int[] ids = new int[max];
        int idx = 0;
        for (int i = 0; i < corpus.length() && idx < max; i++) {
            String ch = String.valueOf(corpus.charAt(i));
            ids[idx++] = manifest.vocab().getOrDefault(ch, manifest.vocab().getOrDefault("<UNK>", 1));
        }
        while (idx < max) {
            ids[idx++] = manifest.vocab().getOrDefault("<PAD>", 0);
        }
        return ids;
    }

    private double[] averageEmbedding(int[] ids, SkillModelManifest manifest) {
        double[] avg = new double[manifest.embeddingDim()];
        int count = 0;
        for (int id : ids) {
            if (id <= 0 || id >= manifest.embedding().size()) {
                continue;
            }
            List<Double> row = manifest.embedding().get(id);
            for (int i = 0; i < avg.length && i < row.size(); i++) {
                avg[i] += row.get(i);
            }
            count++;
        }
        if (count == 0) {
            return avg;
        }
        for (int i = 0; i < avg.length; i++) {
            avg[i] /= count;
        }
        return avg;
    }

    private double[] logits(double[] avgEmbedding, SkillModelManifest manifest) {
        int labelCount = manifest.labels().size();
        double[] logits = new double[labelCount];
        for (int i = 0; i < labelCount; i++) {
            double sum = manifest.linearBias().get(i);
            List<Double> weights = manifest.linearWeight().get(i);
            for (int j = 0; j < avgEmbedding.length && j < weights.size(); j++) {
                sum += avgEmbedding[j] * weights.get(j);
            }
            logits[i] = sum;
        }
        return logits;
    }

    private double[] softmax(double[] logits) {
        double max = Double.NEGATIVE_INFINITY;
        for (double logit : logits) {
            if (logit > max) {
                max = logit;
            }
        }
        double sum = 0.0;
        double[] exps = new double[logits.length];
        for (int i = 0; i < logits.length; i++) {
            exps[i] = Math.exp(logits[i] - max);
            sum += exps[i];
        }
        for (int i = 0; i < exps.length; i++) {
            exps[i] = sum == 0.0 ? 0.0 : exps[i] / sum;
        }
        return exps;
    }

    private int argmax(double[] values) {
        int idx = 0;
        for (int i = 1; i < values.length; i++) {
            if (values[i] > values[idx]) {
                idx = i;
            }
        }
        return idx;
    }

    private List<String> resolvePythonCommand() {
        String configured = Optional.ofNullable(properties.getTrainer().getPythonExecutable()).orElse("auto").trim();
        List<List<String>> candidates = new ArrayList<>();
        if (!configured.isBlank() && !"auto".equalsIgnoreCase(configured)) {
            candidates.add(parseCommand(configured));
        }
        boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        if (windows) {
            candidates.add(List.of("py", "-3"));
            candidates.add(List.of("python"));
            candidates.add(List.of("python3"));
        } else {
            candidates.add(List.of("python3"));
            candidates.add(List.of("python"));
        }
        for (List<String> candidate : candidates) {
            if (canExecute(candidate)) {
                return candidate;
            }
        }
        return List.of();
    }

    private List<String> parseCommand(String command) {
        return Arrays.stream(command.trim().split("\\s+"))
                .filter(token -> !token.isBlank())
                .toList();
    }

    private boolean canExecute(List<String> command) {
        try {
            List<String> probe = new ArrayList<>(command);
            probe.add("--version");
            Process process = new ProcessBuilder(probe).redirectErrorStream(true).start();
            boolean finished = process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return false;
            }
            return process.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private String envFolder(DetectionEnvironment environment) {
        return environment.name().toLowerCase(Locale.ROOT);
    }

    private double parseDouble(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (Exception e) {
            return 0.0;
        }
    }

    private double riskForLabel(String label) {
        return switch (String.valueOf(label)) {
            case "ideology" -> 0.95;
            case "pornography" -> 0.93;
            case "insult" -> 0.80;
            case "ad_spam" -> 0.76;
            default -> 0.10;
        };
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}

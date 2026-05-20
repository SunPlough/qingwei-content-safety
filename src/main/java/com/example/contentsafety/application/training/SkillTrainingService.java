package com.example.contentsafety.application.training;

import com.example.contentsafety.config.ContentSafetyProperties;
import com.example.contentsafety.controller.dto.TrainingAssetRequest;
import com.example.contentsafety.controller.dto.TrainingItemDetailResponse;
import com.example.contentsafety.controller.dto.TrainingItemSummaryResponse;
import com.example.contentsafety.domain.enums.DetectionEnvironment;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

@Service
public class SkillTrainingService {

    private final ContentSafetyProperties properties;
    private final AtomicReference<Map<String, Object>> jobStatus = new AtomicReference<>(Map.of(
            "state", "idle",
            "message", "尚未开始训练",
            "updatedAt", Instant.now().toString(),
            "log", ""
    ));
    private final AtomicBoolean trainingRunning = new AtomicBoolean(false);

    public SkillTrainingService(ContentSafetyProperties properties) {
        this.properties = properties;
        ensureDirectories();
    }

    public Map<String, Object> status() {
        return jobStatus.get();
    }

    public void startTraining(String skill, boolean resetBeforeTrain) {
        if (!properties.getTrainer().isEnabled()) {
            jobStatus.set(statusMap("disabled", "训练器未启用"));
            return;
        }
        if (!trainingRunning.compareAndSet(false, true)) {
            appendStatus("running", "已有训练任务正在执行，请稍候");
            return;
        }
        CompletableFuture.runAsync(() -> {
            try {
                runTraining(skill, resetBeforeTrain);
            } finally {
                trainingRunning.set(false);
            }
        });
    }

    public void reset(String skill, boolean clearAssets) {
        List<DetectionEnvironment> targets = resolveTargets(skill);
        for (DetectionEnvironment environment : targets) {
            Path modelDir = Path.of(properties.getTrainer().getModelDir(), envFolder(environment));
            deleteRecursively(modelDir);
            Path tritonDir = Path.of(properties.getTrainer().getTritonRepositoryDir(), properties.getTrainer().getTritonModelPrefix() + envFolder(environment) + "_moderation");
            deleteRecursively(tritonDir);
        }
        if (clearAssets) {
            deleteRecursively(Path.of(properties.getTrainer().getAssetDir()));
            ensureDirectories();
        }
        jobStatus.set(statusMap("reset", clearAssets ? "已重置模型与导入/手工训练资产" : "已重置模型训练痕迹"));
    }

    public void appendAsset(TrainingAssetRequest request) {
        ensureDirectories();
        String skill = normalizeSingleSkill(request.skill());
        Path assetFile = Path.of(properties.getTrainer().getAssetDir(), skill + "_manual_assets.jsonl");
        String jsonLine = toJsonLine(skill, request.text(), request.context(), request.label(), request.reason(), "manual", assetFile.getFileName().toString());
        try {
            Files.writeString(assetFile, jsonLine + System.lineSeparator(), StandardCharsets.UTF_8,
                    Files.exists(assetFile) ? java.nio.file.StandardOpenOption.APPEND : java.nio.file.StandardOpenOption.CREATE);
            jobStatus.set(statusMap("asset_saved", "已写入训练资产，可用于加强训练"));
        } catch (IOException e) {
            jobStatus.set(statusMap("asset_error", "训练资产写入失败: " + e.getMessage()));
        }
    }

    public Map<String, Object> importDataset(String skill, MultipartFile file) {
        ensureDirectories();
        String normalizedSkill = normalizeSingleSkill(skill);
        if (file == null || file.isEmpty()) {
            return Map.of("imported", false, "message", "未选择文件");
        }
        String originalName = Optional.ofNullable(file.getOriginalFilename()).orElse("dataset.jsonl");
        String extension = getExtension(originalName);
        if (!List.of("jsonl", "csv").contains(extension)) {
            return Map.of("imported", false, "message", "仅支持 .jsonl 或 .csv 数据集文件");
        }
        String safeName = originalName.replaceAll("[^a-zA-Z0-9._-]", "_");
        String targetName = normalizedSkill + "_import_" + DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(java.time.ZoneOffset.UTC).format(Instant.now()) + "_" + safeName;
        Path target = Path.of(properties.getTrainer().getAssetDir(), targetName);
        try {
            List<TrainingRow> rows = parseUploadedRows(file, normalizedSkill, extension);
            if (rows.isEmpty()) {
                return Map.of("imported", false, "message", "文件中没有可用样本");
            }
            List<String> lines = rows.stream()
                    .map(row -> toJsonLine(row.skill(), row.text(), row.context(), row.label(), row.reason(), "imported", target.getFileName().toString()))
                    .toList();
            Files.write(target, lines, StandardCharsets.UTF_8);
            jobStatus.set(statusMap("imported", "已导入 " + rows.size() + " 条训练样本"));
            return Map.of("imported", true, "skill", normalizedSkill, "file", target.getFileName().toString(), "count", rows.size());
        } catch (Exception e) {
            jobStatus.set(statusMap("import_error", "导入失败: " + e.getMessage()));
            return Map.of("imported", false, "message", e.getMessage());
        }
    }

    public List<String> datasetPreview(String skill) {
        Path path = Path.of(properties.getTrainer().getDatasetDir(), normalizeSingleSkill(skill) + ".jsonl");
        if (!Files.exists(path)) {
            return List.of();
        }
        try {
            return Files.readAllLines(path, StandardCharsets.UTF_8).stream().limit(12).toList();
        } catch (IOException e) {
            return List.of("读取失败: " + e.getMessage());
        }
    }

    public List<TrainingItemSummaryResponse> listItems(String skill) {
        return loadRows(normalizeSingleSkill(skill)).stream()
                .map(row -> new TrainingItemSummaryResponse(
                        row.id(),
                        row.skill(),
                        row.label(),
                        row.source(),
                        row.sourceFile(),
                        preview(row.text()),
                        row.context() != null && !row.context().isBlank()
                ))
                .toList();
    }

    public TrainingItemDetailResponse findItem(String skill, String id) {
        return loadRows(normalizeSingleSkill(skill)).stream()
                .filter(row -> row.id().equals(id))
                .findFirst()
                .map(row -> new TrainingItemDetailResponse(
                        row.id(),
                        row.skill(),
                        row.label(),
                        row.source(),
                        row.sourceFile(),
                        row.text(),
                        row.context(),
                        row.reason()
                ))
                .orElse(null);
    }

    private void runTraining(String skill, boolean resetBeforeTrain) {
        jobStatus.set(statusMap("running", "训练任务已启动: " + normalizeSkillArg(skill)));
        try {
            if (resetBeforeTrain) {
                reset(skill, false);
                appendStatus("running", "已重置旧模型，准备开始训练");
            }
            List<String> command = buildTrainingCommand(skill);
            appendStatus("running", "执行命令: " + String.join(" ", command));
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.directory(Path.of(".").toFile());
            builder.redirectErrorStream(true);
            builder.environment().put("PYTHONUNBUFFERED", "1");
            appendStatus("running", "已启动 Python 进程，开始执行训练脚本");
            Process process = builder.start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.isBlank()) {
                        appendStatus("running", line);
                    }
                }
            }
            int exit = process.waitFor();
            if (exit == 0) {
                appendStatus("success", "训练完成");
            } else {
                appendStatus("failed", "训练失败，退出码: " + exit);
            }
        } catch (Exception e) {
            appendStatus("failed", "训练执行异常: " + e.getMessage());
        }
    }

    private List<String> buildTrainingCommand(String skill) {
        List<String> pythonCommand = resolvePythonCommand();
        if (pythonCommand.isEmpty()) {
            throw new IllegalStateException("未找到可用的 Python 运行环境。请安装 Python，或在 application.yml 中将 content-safety.trainer.python-executable 设置为 py / python / python3 的可用命令。");
        }
        List<String> command = new ArrayList<>(pythonCommand);
        command.add(properties.getTrainer().getScriptPath());
        command.add("--dataset-dir");
        command.add(properties.getTrainer().getDatasetDir());
        command.add("--private-dir");
        command.add(properties.getEnhancement().getDatasets().getPrivateDir());
        command.add("--toxicn-dir");
        command.add(properties.getEnhancement().getDatasets().getToxicnDir());
        command.add("--fused-dir");
        command.add(properties.getEnhancement().getDatasets().getFusedDir());
        command.add("--asset-dir");
        command.add(properties.getTrainer().getAssetDir());
        command.add("--model-dir");
        command.add(properties.getTrainer().getModelDir());
        command.add("--epochs");
        command.add(String.valueOf(properties.getTrainer().getEpochs()));
        command.add("--batch-size");
        command.add(String.valueOf(properties.getTrainer().getBatchSize()));
        command.add("--learning-rate");
        command.add(String.valueOf(properties.getTrainer().getLearningRate()));
        command.add("--base-model");
        command.add(properties.getTrainer().getBaseModel());
        command.add("--use-peft");
        command.add(String.valueOf(properties.getTrainer().isUsePeft()));
        command.add("--lora-rank");
        command.add(String.valueOf(properties.getTrainer().getLoraRank()));
        command.add("--embedding-dim");
        command.add(String.valueOf(properties.getTrainer().getEmbeddingDim()));
        command.add("--max-seq-len");
        command.add(String.valueOf(properties.getTrainer().getMaxSeqLen()));
        command.add("--export-onnx");
        command.add(String.valueOf(properties.getTrainer().isExportOnnx()));
        command.add("--build-triton-repo");
        command.add(String.valueOf(properties.getTrainer().isBuildTritonRepository()));
        command.add("--triton-repo-dir");
        command.add(properties.getTrainer().getTritonRepositoryDir());
        command.add("--triton-model-prefix");
        command.add(properties.getTrainer().getTritonModelPrefix());
        command.add("--skills");
        command.add(normalizeSkillArg(skill));
        return command;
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
        return Arrays.stream(command.trim().split("\s+"))
                .filter(token -> !token.isBlank())
                .toList();
    }

    private boolean canExecute(List<String> command) {
        try {
            List<String> probe = new ArrayList<>(command);
            probe.add("--version");
            Process process = new ProcessBuilder(probe)
                    .directory(Path.of(".").toFile())
                    .redirectErrorStream(true)
                    .start();
            boolean finished = process.waitFor(5, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return false;
            }
            return process.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    private synchronized void appendStatus(String state, String message) {
        Map<String, Object> current = new LinkedHashMap<>(jobStatus.get());
        String oldLog = String.valueOf(current.getOrDefault("log", ""));
        String newLog = oldLog.isBlank() ? message : oldLog + System.lineSeparator() + message;
        current.put("state", state);
        current.put("message", message);
        current.put("updatedAt", Instant.now().toString());
        current.put("log", newLog);
        jobStatus.set(Map.copyOf(current));
    }

    private List<TrainingRow> loadRows(String skill) {
        List<TrainingRow> rows = new ArrayList<>();
        Path samplePath = Path.of(properties.getTrainer().getDatasetDir(), skill + ".jsonl");
        rows.addAll(readRowsFromJsonl(samplePath, skill, "sample", samplePath.getFileName().toString()));
        Path assetDir = Path.of(properties.getTrainer().getAssetDir());
        if (Files.exists(assetDir)) {
            try (Stream<Path> stream = Files.list(assetDir)) {
                stream.filter(p -> p.getFileName().toString().startsWith(skill + "_"))
                        .sorted(Comparator.comparing(Path::getFileName))
                        .forEach(p -> rows.addAll(readRowsFromJsonl(p, skill, inferSource(p.getFileName().toString()), p.getFileName().toString())));
            } catch (IOException ignored) {
            }
        }
        return rows;
    }

    private String inferSource(String fileName) {
        if (fileName.contains("_import_")) return "imported";
        if (fileName.contains("manual")) return "manual";
        return "asset";
    }

    private List<TrainingRow> readRowsFromJsonl(Path path, String defaultSkill, String defaultSource, String sourceFile) {
        if (path == null || !Files.exists(path)) {
            return List.of();
        }
        List<TrainingRow> rows = new ArrayList<>();
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            int lineNo = 0;
            for (String line : lines) {
                lineNo++;
                String trimmed = line == null ? "" : line.trim();
                if (trimmed.isEmpty()) continue;
                Map<String, String> map = parseSimpleJsonLine(trimmed);
                String skill = Optional.ofNullable(map.get("skill")).filter(s -> !s.isBlank()).orElse(defaultSkill);
                if (!normalizeSingleSkill(skill).equals(defaultSkill)) continue;
                String text = Optional.ofNullable(map.get("text")).orElse("");
                String context = Optional.ofNullable(map.get("context")).orElse("");
                String label = Optional.ofNullable(map.get("label")).orElse("normal");
                String reason = Optional.ofNullable(map.get("reason")).orElse("");
                String source = Optional.ofNullable(map.get("source")).orElse(defaultSource);
                rows.add(new TrainingRow(makeId(defaultSkill, sourceFile, lineNo), defaultSkill, label, source, sourceFile, text, context, reason));
            }
        } catch (IOException ignored) {
        }
        return rows;
    }

    private List<TrainingRow> parseUploadedRows(MultipartFile file, String defaultSkill, String extension) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            if ("jsonl".equals(extension)) {
                List<TrainingRow> rows = new ArrayList<>();
                String line;
                int lineNo = 0;
                while ((line = reader.readLine()) != null) {
                    lineNo++;
                    String trimmed = line.trim();
                    if (trimmed.isEmpty()) continue;
                    Map<String, String> map = parseSimpleJsonLine(trimmed);
                    String skill = normalizeSingleSkill(Optional.ofNullable(map.get("skill")).orElse(defaultSkill));
                    String text = Optional.ofNullable(map.get("text")).orElse("").trim();
                    if (text.isBlank()) continue;
                    String context = Optional.ofNullable(map.get("context")).orElse("");
                    String label = normalizeLabel(Optional.ofNullable(map.get("label")).orElse("normal"));
                    String reason = Optional.ofNullable(map.get("reason")).orElse("");
                    rows.add(new TrainingRow(makeId(skill, "upload", lineNo), skill, label, "imported", "upload", text, context, reason));
                }
                return rows;
            }
            // csv
            List<TrainingRow> rows = new ArrayList<>();
            String headerLine = reader.readLine();
            if (headerLine == null) return rows;
            List<String> headers = parseCsvLine(headerLine).stream().map(h -> h.trim().toLowerCase(Locale.ROOT)).toList();
            String line;
            int lineNo = 1;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (line.trim().isEmpty()) continue;
                List<String> values = parseCsvLine(line);
                Map<String, String> rowMap = new LinkedHashMap<>();
                for (int i = 0; i < Math.min(headers.size(), values.size()); i++) rowMap.put(headers.get(i), values.get(i));
                String skill = normalizeSingleSkill(Optional.ofNullable(rowMap.get("skill")).orElse(defaultSkill));
                String text = Optional.ofNullable(rowMap.get("text")).orElse("").trim();
                if (text.isBlank()) continue;
                String context = Optional.ofNullable(rowMap.get("context")).orElse("");
                String label = normalizeLabel(Optional.ofNullable(rowMap.get("label")).orElse("normal"));
                String reason = Optional.ofNullable(rowMap.get("reason")).orElse("");
                rows.add(new TrainingRow(makeId(skill, "upload", lineNo), skill, label, "imported", "upload", text, context, reason));
            }
            return rows;
        }
    }

    private List<String> parseCsvLine(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    sb.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                out.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        out.add(sb.toString());
        return out;
    }

    private Map<String, String> parseSimpleJsonLine(String json) {
        Map<String, String> map = new LinkedHashMap<>();
        String trimmed = json.trim();
        if (trimmed.startsWith("{")) trimmed = trimmed.substring(1);
        if (trimmed.endsWith("}")) trimmed = trimmed.substring(0, trimmed.length() - 1);
        List<String> parts = splitJsonPairs(trimmed);
        for (String part : parts) {
            int idx = indexOfColon(part);
            if (idx < 0) continue;
            String key = unquote(part.substring(0, idx).trim());
            String value = unquote(part.substring(idx + 1).trim());
            map.put(key, value);
        }
        return map;
    }

    private List<String> splitJsonPairs(String body) {
        List<String> parts = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        boolean escape = false;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (escape) {
                sb.append(c);
                escape = false;
                continue;
            }
            if (c == '\\') {
                sb.append(c);
                escape = true;
                continue;
            }
            if (c == '"') {
                inQuotes = !inQuotes;
                sb.append(c);
                continue;
            }
            if (c == ',' && !inQuotes) {
                parts.add(sb.toString());
                sb.setLength(0);
                continue;
            }
            sb.append(c);
        }
        if (!sb.isEmpty()) parts.add(sb.toString());
        return parts;
    }

    private int indexOfColon(String part) {
        boolean inQuotes = false;
        boolean escape = false;
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (escape) {
                escape = false;
                continue;
            }
            if (c == '\\') {
                escape = true;
                continue;
            }
            if (c == '"') {
                inQuotes = !inQuotes;
                continue;
            }
            if (c == ':' && !inQuotes) return i;
        }
        return -1;
    }

    private String unquote(String value) {
        String s = value;
        if (s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2) {
            s = s.substring(1, s.length() - 1);
        }
        return s.replace("\\n", "\n").replace("\\r", "").replace("\\\"", "\"").replace("\\\\", "\\");
    }

    private String toJsonLine(String skill, String text, String context, String label, String reason, String source, String sourceFile) {
        return String.format(Locale.ROOT,
                "{\"skill\":\"%s\",\"text\":\"%s\",\"context\":\"%s\",\"label\":\"%s\",\"reason\":\"%s\",\"source\":\"%s\",\"sourceFile\":\"%s\"}",
                escapeJson(skill), escapeJson(text), escapeJson(context == null ? "" : context), escapeJson(label), escapeJson(reason == null ? "" : reason), escapeJson(source), escapeJson(sourceFile));
    }

    private String normalizeLabel(String label) {
        String value = label == null ? "normal" : label.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "normal", "insult", "ad_spam", "pornography", "ideology" -> value;
            default -> "normal";
        };
    }

    private String preview(String text) {
        if (text == null) return "";
        String compact = text.replaceAll("\\s+", " ").trim();
        return compact.length() <= 36 ? compact : compact.substring(0, 36) + "...";
    }

    private String makeId(String skill, String sourceFile, int lineNo) {
        return UUID.nameUUIDFromBytes((skill + "|" + sourceFile + "|" + lineNo).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private String getExtension(String name) {
        int idx = name.lastIndexOf('.');
        return idx < 0 ? "" : name.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", " ").replace("\n", "\\n");
    }

    private List<DetectionEnvironment> resolveTargets(String skill) {
        if (skill == null || skill.isBlank() || "all".equalsIgnoreCase(skill)) {
            return List.of(DetectionEnvironment.GAMING, DetectionEnvironment.TRADING_PLATFORM, DetectionEnvironment.SOCIAL_PLATFORM);
        }
        return List.of(toEnvironment(skill));
    }

    private DetectionEnvironment toEnvironment(String skill) {
        return switch (normalizeSingleSkill(skill)) {
            case "gaming" -> DetectionEnvironment.GAMING;
            case "trading_platform" -> DetectionEnvironment.TRADING_PLATFORM;
            case "social_platform" -> DetectionEnvironment.SOCIAL_PLATFORM;
            default -> DetectionEnvironment.GAMING;
        };
    }

    private String normalizeSkillArg(String skill) {
        if (skill == null || skill.isBlank() || "all".equalsIgnoreCase(skill)) {
            return "all";
        }
        return normalizeSingleSkill(skill);
    }

    private String normalizeSingleSkill(String skill) {
        if (skill == null || skill.isBlank() || "all".equalsIgnoreCase(skill)) {
            return "gaming";
        }
        return skill.trim().toLowerCase(Locale.ROOT);
    }

    private String envFolder(DetectionEnvironment environment) {
        return environment.name().toLowerCase(Locale.ROOT);
    }

    private void ensureDirectories() {
        try {
            Files.createDirectories(Path.of(properties.getTrainer().getDatasetDir()));
            Files.createDirectories(Path.of(properties.getTrainer().getAssetDir()));
            Files.createDirectories(Path.of(properties.getTrainer().getModelDir()));
            Files.createDirectories(Path.of(properties.getTrainer().getTritonRepositoryDir()));
        } catch (IOException ignored) {
        }
    }

    private void deleteRecursively(Path path) {
        if (path == null || !Files.exists(path)) {
            return;
        }
        try {
            Files.walk(path)
                    .sorted(Comparator.reverseOrder())
                    .forEach(p -> {
                        try {
                            Files.deleteIfExists(p);
                        } catch (IOException ignored) {
                        }
                    });
        } catch (IOException ignored) {
        }
    }

    private Map<String, Object> statusMap(String state, String message) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("state", state);
        map.put("message", message);
        map.put("updatedAt", Instant.now().toString());
        map.put("log", message);
        return map;
    }

    private record TrainingRow(
            String id,
            String skill,
            String label,
            String source,
            String sourceFile,
            String text,
            String context,
            String reason
    ) {
        private TrainingRow {
            Objects.requireNonNull(id);
            Objects.requireNonNull(skill);
            Objects.requireNonNull(label);
            Objects.requireNonNull(source);
            Objects.requireNonNull(sourceFile);
            text = text == null ? "" : text;
            context = context == null ? "" : context;
            reason = reason == null ? "" : reason;
        }
    }
}

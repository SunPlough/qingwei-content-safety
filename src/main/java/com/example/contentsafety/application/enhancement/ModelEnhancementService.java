package com.example.contentsafety.application.enhancement;

import com.example.contentsafety.config.ContentSafetyProperties;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

@Service
public class ModelEnhancementService {

    private final ContentSafetyProperties properties;
    private final AtomicReference<Map<String, Object>> taskStatus = new AtomicReference<>(Map.of(
            "state", "idle",
            "message", "尚未执行模型增强任务",
            "updatedAt", Instant.now().toString(),
            "log", ""
    ));
    private final AtomicBoolean running = new AtomicBoolean(false);

    public ModelEnhancementService(ContentSafetyProperties properties) {
        this.properties = properties;
        ensureDirs();
    }

    public Map<String, Object> status() {
        return taskStatus.get();
    }

    public List<Map<String, Object>> datasetInventory() {
        List<Map<String, Object>> results = new ArrayList<>();
        results.add(scanDir("private", properties.getEnhancement().getDatasets().getPrivateDir()));
        results.add(scanDir("toxicn", properties.getEnhancement().getDatasets().getToxicnDir()));
        results.add(scanDir("toxicloakcn", properties.getEnhancement().getDatasets().getToxicloakcnDir()));
        results.add(scanDir("pcr-toxicn", properties.getEnhancement().getDatasets().getPcrToxicnDir()));
        results.add(scanDir("fused", properties.getEnhancement().getDatasets().getFusedDir()));
        return results;
    }

    public void buildTrainingSet(String skill, boolean includePrivate, boolean includeToxiCN, boolean forceRebuild) {
        execute("build_dataset", buildCommand("trainer/prepare_skill_dataset.py", skill,
                "--private-dir", properties.getEnhancement().getDatasets().getPrivateDir(),
                "--toxicn-dir", properties.getEnhancement().getDatasets().getToxicnDir(),
                "--fused-dir", properties.getEnhancement().getDatasets().getFusedDir(),
                "--include-private", String.valueOf(includePrivate),
                "--include-toxicn", String.valueOf(includeToxiCN),
                "--force-rebuild", String.valueOf(forceRebuild)
        ));
    }

    public void runAdversarialEvaluation(String skill) {
        execute("adversarial_eval", buildCommand("trainer/run_adversarial_eval.py", skill,
                "--model-dir", properties.getTrainer().getModelDir(),
                "--toxicloakcn-dir", properties.getEnhancement().getDatasets().getToxicloakcnDir(),
                "--pcr-toxicn-dir", properties.getEnhancement().getDatasets().getPcrToxicnDir(),
                "--output-dir", properties.getEnhancement().getEvaluation().getOutputDir()
        ));
    }

    public void runTeacherReview(String skill) {
        execute("teacher_review", buildCommand("trainer/run_qwen3guard_teacher.py", skill,
                "--asset-dir", properties.getTrainer().getAssetDir(),
                "--output-dir", properties.getEnhancement().getTeacher().getOutputDir(),
                "--api-base", properties.getEnhancement().getTeacher().getApiBase(),
                "--api-key", properties.getEnhancement().getTeacher().getApiKey(),
                "--model", properties.getEnhancement().getTeacher().getModel(),
                "--max-cases", String.valueOf(properties.getEnhancement().getTeacher().getMaxCases()),
                "--batch-size", String.valueOf(properties.getEnhancement().getTeacher().getBatchSize())
        ));
    }

    private void execute(String taskName, List<String> command) {
        if (!running.compareAndSet(false, true)) {
            append("running", "已有模型增强任务运行中");
            return;
        }
        CompletableFuture.runAsync(() -> {
            try {
                taskStatus.set(statusMap("running", "任务已启动: " + taskName));
                append("running", "执行命令: " + String.join(" ", command));
                ProcessBuilder builder = new ProcessBuilder(command);
                builder.directory(Path.of(".").toFile());
                builder.redirectErrorStream(true);
                Process process = builder.start();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        if (!line.isBlank()) {
                            append("running", line);
                        }
                    }
                }
                int exit = process.waitFor();
                if (exit == 0) {
                    append("success", "任务完成");
                } else {
                    append("failed", "任务失败，退出码: " + exit);
                }
            } catch (Exception e) {
                append("failed", "执行异常: " + e.getMessage());
            } finally {
                running.set(false);
            }
        });
    }

    private List<String> buildCommand(String scriptPath, String skill, String... extraArgs) {
        List<String> python = resolvePythonCommand();
        if (python.isEmpty()) {
            throw new IllegalStateException("未找到可用的 Python 运行环境");
        }
        List<String> command = new ArrayList<>(python);
        command.add(scriptPath);
        command.add("--skill");
        command.add(skill == null || skill.isBlank() ? "all" : skill);
        for (String arg : extraArgs) {
            command.add(arg);
        }
        return command;
    }

    private List<String> resolvePythonCommand() {
        String configured = Optional.ofNullable(properties.getTrainer().getPythonExecutable()).orElse("auto").trim();
        List<List<String>> candidates = new ArrayList<>();
        if (!configured.isBlank() && !"auto".equalsIgnoreCase(configured)) {
            candidates.add(List.of(configured));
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

    private Map<String, Object> scanDir(String name, String dir) {
        Path path = Path.of(dir);
        long files = 0;
        try {
            if (Files.exists(path)) {
                try (Stream<Path> stream = Files.walk(path)) {
                    files = stream.filter(Files::isRegularFile).count();
                }
            }
        } catch (IOException ignored) {
        }
        return Map.of("name", name, "dir", dir, "exists", Files.exists(path), "files", files);
    }

    private void ensureDirs() {
        try {
            Files.createDirectories(Path.of(properties.getEnhancement().getDatasets().getFusedDir()));
            Files.createDirectories(Path.of(properties.getEnhancement().getEvaluation().getOutputDir()));
            Files.createDirectories(Path.of(properties.getEnhancement().getTeacher().getOutputDir()));
        } catch (IOException ignored) {
        }
    }

    private void append(String state, String line) {
        taskStatus.updateAndGet(old -> {
            String log = old.getOrDefault("log", "").toString();
            if (!log.isBlank()) {
                log += System.lineSeparator();
            }
            log += line;
            return statusMap(state, line, log);
        });
    }

    private Map<String, Object> statusMap(String state, String message) {
        return statusMap(state, message, message);
    }

    private Map<String, Object> statusMap(String state, String message, String log) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("state", state);
        map.put("message", message);
        map.put("updatedAt", Instant.now().toString());
        map.put("log", log);
        return map;
    }
}

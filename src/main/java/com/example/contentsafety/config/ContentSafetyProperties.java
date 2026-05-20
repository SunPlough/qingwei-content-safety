package com.example.contentsafety.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

@ConfigurationProperties(prefix = "content-safety")
public class ContentSafetyProperties {

    private final Rule rule = new Rule();
    private final Decision decision = new Decision();
    private final Ui ui = new Ui();
    private final Trainer trainer = new Trainer();
    private final Reflection reflection = new Reflection();
    private final Enhancement enhancement = new Enhancement();

    public Rule getRule() { return rule; }
    public Decision getDecision() { return decision; }
    public Ui getUi() { return ui; }
    public Trainer getTrainer() { return trainer; }
    public Reflection getReflection() { return reflection; }
    public Enhancement getEnhancement() { return enhancement; }

    public static class Rule {
        private Map<String, String> categories = new LinkedHashMap<>();
        private String allowList;
        private String homophoneMap;
        public Map<String, String> getCategories() { return categories; }
        public void setCategories(Map<String, String> categories) { this.categories = categories; }
        public String getAllowList() { return allowList; }
        public void setAllowList(String allowList) { this.allowList = allowList; }
        public String getHomophoneMap() { return homophoneMap; }
        public void setHomophoneMap(String homophoneMap) { this.homophoneMap = homophoneMap; }
    }

    public static class Decision {
        private double rejectThreshold = 0.80;
        private double reviewThreshold = 0.45;
        public double getRejectThreshold() { return rejectThreshold; }
        public void setRejectThreshold(double rejectThreshold) { this.rejectThreshold = rejectThreshold; }
        public double getReviewThreshold() { return reviewThreshold; }
        public void setReviewThreshold(double reviewThreshold) { this.reviewThreshold = reviewThreshold; }
    }

    public static class Ui {
        private String mode = "moderation";
        public String getMode() { return mode; }
        public void setMode(String mode) { this.mode = mode; }
    }


    public static class Reflection {
        private boolean enabled = true;
        private int maxCasesPerRun = 24;
        private String outputDir = "runtime/reflection";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public int getMaxCasesPerRun() { return maxCasesPerRun; }
        public void setMaxCasesPerRun(int maxCasesPerRun) { this.maxCasesPerRun = maxCasesPerRun; }
        public String getOutputDir() { return outputDir; }
        public void setOutputDir(String outputDir) { this.outputDir = outputDir; }
    }

    public static class Enhancement {
        private final Datasets datasets = new Datasets();
        private final Evaluation evaluation = new Evaluation();
        private final Teacher teacher = new Teacher();
        private final C2tu c2tu = new C2tu();

        public Datasets getDatasets() { return datasets; }
        public Evaluation getEvaluation() { return evaluation; }
        public Teacher getTeacher() { return teacher; }
        public C2tu getC2tu() { return c2tu; }
    }

    public static class Datasets {
        private String privateDir = "datasets/private";
        private String toxicnDir = "datasets/external/toxicn";
        private String toxicloakcnDir = "datasets/benchmarks/toxicloakcn";
        private String pcrToxicnDir = "datasets/benchmarks/pcr-toxicn";
        private String fusedDir = "runtime/datasets/fused";

        public String getPrivateDir() { return privateDir; }
        public void setPrivateDir(String privateDir) { this.privateDir = privateDir; }
        public String getToxicnDir() { return toxicnDir; }
        public void setToxicnDir(String toxicnDir) { this.toxicnDir = toxicnDir; }
        public String getToxicloakcnDir() { return toxicloakcnDir; }
        public void setToxicloakcnDir(String toxicloakcnDir) { this.toxicloakcnDir = toxicloakcnDir; }
        public String getPcrToxicnDir() { return pcrToxicnDir; }
        public void setPcrToxicnDir(String pcrToxicnDir) { this.pcrToxicnDir = pcrToxicnDir; }
        public String getFusedDir() { return fusedDir; }
        public void setFusedDir(String fusedDir) { this.fusedDir = fusedDir; }
    }

    public static class Evaluation {
        private boolean enabled = true;
        private String outputDir = "runtime/evaluation";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getOutputDir() { return outputDir; }
        public void setOutputDir(String outputDir) { this.outputDir = outputDir; }
    }

    public static class Teacher {
        private boolean enabled = false;
        private String apiBase = "http://localhost:8000/v1";
        private String apiKey = "EMPTY";
        private String model = "Qwen/Qwen3Guard-4B";
        private int maxCases = 64;
        private int batchSize = 8;
        private String outputDir = "runtime/teacher_review";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getApiBase() { return apiBase; }
        public void setApiBase(String apiBase) { this.apiBase = apiBase; }
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public int getMaxCases() { return maxCases; }
        public void setMaxCases(int maxCases) { this.maxCases = maxCases; }
        public int getBatchSize() { return batchSize; }
        public void setBatchSize(int batchSize) { this.batchSize = batchSize; }
        public String getOutputDir() { return outputDir; }
        public void setOutputDir(String outputDir) { this.outputDir = outputDir; }
    }

    public static class C2tu {
        private boolean enabled = true;
        private String toxicLexicon = "dict/c2tu-toxic-lexicon.txt";
        private String homographMap = "dict/c2tu-homograph-map.properties";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getToxicLexicon() { return toxicLexicon; }
        public void setToxicLexicon(String toxicLexicon) { this.toxicLexicon = toxicLexicon; }
        public String getHomographMap() { return homographMap; }
        public void setHomographMap(String homographMap) { this.homographMap = homographMap; }
    }

    public static class Trainer {
        private boolean enabled = true;
        private String pythonExecutable = "auto";
        private String scriptPath = "trainer/train_skill_models_enhanced.py";
        private String inferenceScriptPath = "trainer/run_skill_inference.py";
        private String baseModel = "hfl/chinese-roberta-wwm-ext-large";
        private boolean usePeft = true;
        private int loraRank = 16;
        private String datasetDir = "datasets/samples";
        private String assetDir = "runtime/training/assets";
        private String modelDir = "runtime/models";
        private String inferenceProvider = "onnx_local_python"; // onnx_local_python | triton_http
        private String tritonUrl = "http://localhost:8000";
        private String tritonRepositoryDir = "runtime/triton_model_repository";
        private String tritonModelPrefix = "cs_";
        private boolean exportOnnx = true;
        private boolean buildTritonRepository = true;
        private int inferenceTimeoutSeconds = 30;
        private int epochs = 4;
        private int batchSize = 8;
        private double learningRate = 2.0e-5;
        private int embeddingDim = 32;
        private int maxSeqLen = 192;

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getPythonExecutable() { return pythonExecutable; }
        public void setPythonExecutable(String pythonExecutable) { this.pythonExecutable = pythonExecutable; }
        public String getScriptPath() { return scriptPath; }
        public void setScriptPath(String scriptPath) { this.scriptPath = scriptPath; }
        public String getInferenceScriptPath() { return inferenceScriptPath; }
        public void setInferenceScriptPath(String inferenceScriptPath) { this.inferenceScriptPath = inferenceScriptPath; }
        public String getBaseModel() { return baseModel; }
        public void setBaseModel(String baseModel) { this.baseModel = baseModel; }
        public boolean isUsePeft() { return usePeft; }
        public void setUsePeft(boolean usePeft) { this.usePeft = usePeft; }
        public int getLoraRank() { return loraRank; }
        public void setLoraRank(int loraRank) { this.loraRank = loraRank; }
        public String getDatasetDir() { return datasetDir; }
        public void setDatasetDir(String datasetDir) { this.datasetDir = datasetDir; }
        public String getAssetDir() { return assetDir; }
        public void setAssetDir(String assetDir) { this.assetDir = assetDir; }
        public String getModelDir() { return modelDir; }
        public void setModelDir(String modelDir) { this.modelDir = modelDir; }
        public String getInferenceProvider() { return inferenceProvider; }
        public void setInferenceProvider(String inferenceProvider) { this.inferenceProvider = inferenceProvider; }
        public String getTritonUrl() { return tritonUrl; }
        public void setTritonUrl(String tritonUrl) { this.tritonUrl = tritonUrl; }
        public String getTritonRepositoryDir() { return tritonRepositoryDir; }
        public void setTritonRepositoryDir(String tritonRepositoryDir) { this.tritonRepositoryDir = tritonRepositoryDir; }
        public String getTritonModelPrefix() { return tritonModelPrefix; }
        public void setTritonModelPrefix(String tritonModelPrefix) { this.tritonModelPrefix = tritonModelPrefix; }
        public boolean isExportOnnx() { return exportOnnx; }
        public void setExportOnnx(boolean exportOnnx) { this.exportOnnx = exportOnnx; }
        public boolean isBuildTritonRepository() { return buildTritonRepository; }
        public void setBuildTritonRepository(boolean buildTritonRepository) { this.buildTritonRepository = buildTritonRepository; }
        public int getInferenceTimeoutSeconds() { return inferenceTimeoutSeconds; }
        public void setInferenceTimeoutSeconds(int inferenceTimeoutSeconds) { this.inferenceTimeoutSeconds = inferenceTimeoutSeconds; }
        public int getEpochs() { return epochs; }
        public void setEpochs(int epochs) { this.epochs = epochs; }
        public int getBatchSize() { return batchSize; }
        public void setBatchSize(int batchSize) { this.batchSize = batchSize; }
        public double getLearningRate() { return learningRate; }
        public void setLearningRate(double learningRate) { this.learningRate = learningRate; }
        public int getEmbeddingDim() { return embeddingDim; }
        public void setEmbeddingDim(int embeddingDim) { this.embeddingDim = embeddingDim; }
        public int getMaxSeqLen() { return maxSeqLen; }
        public void setMaxSeqLen(int maxSeqLen) { this.maxSeqLen = maxSeqLen; }
    }
}

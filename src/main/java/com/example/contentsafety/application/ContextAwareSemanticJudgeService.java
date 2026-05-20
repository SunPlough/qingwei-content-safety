package com.example.contentsafety.application;

import com.example.contentsafety.application.semantic.C2tuInspiredCloakRecoveryService;
import com.example.contentsafety.application.semantic.ConversationStructureFeatureService;
import com.example.contentsafety.application.semantic.EnvironmentSkillRouter;
import com.example.contentsafety.application.semantic.SkillModelInferenceService;
import com.example.contentsafety.controller.dto.ModerationRequest;
import com.example.contentsafety.domain.enums.DecisionAction;
import com.example.contentsafety.domain.enums.DetectionEnvironment;
import com.example.contentsafety.domain.enums.RuleCategory;
import com.example.contentsafety.domain.model.*;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class ContextAwareSemanticJudgeService implements SemanticJudgeService {

    private final EnvironmentSkillRouter environmentSkillRouter;
    private final SkillModelInferenceService skillModelInferenceService;
    private final C2tuInspiredCloakRecoveryService cloakRecoveryService;
    private final ConversationStructureFeatureService conversationStructureFeatureService;

    public ContextAwareSemanticJudgeService(EnvironmentSkillRouter environmentSkillRouter,
                                            SkillModelInferenceService skillModelInferenceService,
                                            C2tuInspiredCloakRecoveryService cloakRecoveryService,
                                            ConversationStructureFeatureService conversationStructureFeatureService) {
        this.environmentSkillRouter = environmentSkillRouter;
        this.skillModelInferenceService = skillModelInferenceService;
        this.cloakRecoveryService = cloakRecoveryService;
        this.conversationStructureFeatureService = conversationStructureFeatureService;
    }

    @Override
    public SemanticAssessment assess(ModerationRequest request, List<RuleHit> hits) {
        EnvironmentSelection selection = environmentSkillRouter.select(request, hits);
        String text = request.text() == null ? "" : request.text();
        CloakRecoveryResult recoveryResult = cloakRecoveryService.recover(text);

        double base = hits.stream().mapToDouble(hit -> switch (hit.category()) {
            case PORNOGRAPHY, IDEOLOGY -> 0.92;
            case INSULT -> 0.72;
            case AD_SPAM, CONTACT_OR_URL -> 0.60;
            default -> 0.40;
        }).max().orElse(0.08);
        String rationale = hits.isEmpty() ? "规则层未直接判定违规，进入 Skill 模型精判" : "规则层提供候选证据，进入 Skill 模型精判";

        List<DetectionEnvironment> candidates = candidateEnvironments(request, selection);
        Map<String, Object> aggregated = runSkillAggregation(candidates, request, text, recoveryResult);
        @SuppressWarnings("unchecked")
        List<String> modelEvidence = (List<String>) aggregated.getOrDefault("modelEvidence", new ArrayList<String>());
        String modelStatus = String.valueOf(aggregated.getOrDefault("modelStatus", "unavailable"));
        String modelLabel = String.valueOf(aggregated.getOrDefault("modelLabel", "normal"));
        double modelConfidence = (double) aggregated.getOrDefault("modelConfidence", 0.0d);
        double modelRisk = (double) aggregated.getOrDefault("modelRisk", 0.0d);
        DetectionEnvironment triggeredEnvironment = (DetectionEnvironment) aggregated.getOrDefault("triggeredEnvironment", selection.primaryEnvironment());
        @SuppressWarnings("unchecked")
        List<String> evaluatedSkills = (List<String>) aggregated.getOrDefault("evaluatedSkills", List.of(selection.primaryEnvironment().name()));

        if (modelRisk > 0.0) {
            base = Math.max(base, modelRisk);
            rationale = switch (modelLabel) {
                case "insult" -> "Skill 神经模型在当前语境下判定为辱骂/攻击";
                case "ad_spam" -> "Skill 神经模型在当前语境下判定为广告导流";
                case "pornography" -> "Skill 神经模型在当前语境下判定为色情低俗";
                case "ideology" -> "Skill 神经模型在当前语境下判定为传播违规思想/高风险表达";
                default -> rationale + "；模型整体倾向正常/边界样本";
            };
            if (evaluatedSkills.size() > 1) {
                rationale += "；多 Skill 风险聚合后以 " + triggeredEnvironment.name() + " 为触发 Skill";
            }
        }

        if (recoveryResult.recovered()) {
            base = Math.max(base, 0.66);
            modelEvidence.addAll(recoveryResult.evidence());
            if (!recoveryResult.recoveredCandidates().isEmpty()) {
                modelEvidence.add("C2TU候选恢复=" + String.join(",", recoveryResult.recoveredCandidates()));
            }
        }
        if (hits.stream().anyMatch(RuleHit::normalized)) {
            base = Math.min(0.98, base + 0.04);
            modelEvidence.add("规则层存在规避式归一化命中");
        }
        if (hits.stream().anyMatch(hit -> hit.category() == RuleCategory.PORNOGRAPHY || hit.category() == RuleCategory.IDEOLOGY)) {
            base = Math.max(base, 0.92);
        }

        return new SemanticAssessment(
                round(base),
                rationale,
                triggeredEnvironment,
                selection.confidence(),
                evaluatedSkills,
                selection.evidence(),
                selection.memoryHints(),
                selection.environmentScores(),
                modelStatus,
                modelLabel,
                round(modelConfidence),
                modelEvidence.stream().filter(Objects::nonNull).distinct().limit(12).toList()
        );
    }

    @Override
    public void remember(ModerationRequest request, SemanticAssessment assessment, DecisionAction finalAction) {
        environmentSkillRouter.remember(request,
                new EnvironmentSelection(
                        assessment.primaryEnvironment(),
                        assessment.environmentConfidence(),
                        assessment.environmentScores(),
                        assessment.matchedSkills(),
                        assessment.environmentEvidence(),
                        assessment.memoryHints()),
                finalAction);
    }

    private Map<String, Object> runSkillAggregation(List<DetectionEnvironment> candidates,
                                                    ModerationRequest request,
                                                    String text,
                                                    CloakRecoveryResult recoveryResult) {
        List<SkillModelPrediction> predictions = new ArrayList<>();
        for (DetectionEnvironment candidate : candidates) {
            List<String> contextLines = new ArrayList<>(request.contextLines());
            ConversationStructureFeatures conversationFeatures = conversationStructureFeatureService.extract(candidate, request.contextLines());
            contextLines.addAll(conversationFeatures.featureTokens());
            if (recoveryResult.recovered() && recoveryResult.recoveredText() != null && !recoveryResult.recoveredText().equals(text)) {
                contextLines.add("[C2TU_RECOVERED] " + recoveryResult.recoveredText());
            }
            SkillModelPrediction prediction = skillModelInferenceService.predict(candidate, text, contextLines);
            List<String> enrichedEvidence = new ArrayList<>(prediction.evidence());
            enrichedEvidence.addAll(conversationFeatures.evidence());
            predictions.add(new SkillModelPrediction(
                    prediction.available(),
                    candidate.name(),
                    prediction.predictedLabel(),
                    prediction.confidence(),
                    adjustedRisk(candidate, prediction, text, contextLines),
                    enrichedEvidence,
                    prediction.status()
            ));
        }

        SkillModelPrediction triggered = predictions.stream()
                .filter(SkillModelPrediction::available)
                .filter(item -> !"normal".equalsIgnoreCase(item.predictedLabel()))
                .max(Comparator.comparingDouble(this::aggregationPriority))
                .orElseGet(() -> predictions.stream().filter(SkillModelPrediction::available)
                        .max(Comparator.comparingDouble(SkillModelPrediction::riskScore))
                        .orElse(SkillModelPrediction.unavailable("NONE", "no_model_output")));

        double modelRisk = triggered.available() ? triggered.riskScore() : 0.0;
        if (predictions.stream().filter(SkillModelPrediction::available).filter(item -> item.riskScore() >= 0.60).count() >= 2) {
            modelRisk = Math.max(modelRisk, 0.78);
        }

        List<String> modelEvidence = new ArrayList<>();
        for (SkillModelPrediction prediction : predictions) {
            modelEvidence.add("Skill=" + prediction.skill() + " label=" + prediction.predictedLabel() + " risk=" + round(prediction.riskScore()) + " conf=" + round(prediction.confidence()));
            modelEvidence.addAll(prediction.evidence().stream().limit(3).toList());
        }
        String modelStatus = predictions.stream().map(SkillModelPrediction::status).distinct().collect(Collectors.joining(" | "));
        DetectionEnvironment triggeredEnvironment = parseEnvironment(triggered.skill());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("modelEvidence", modelEvidence);
        result.put("modelStatus", modelStatus);
        result.put("modelLabel", triggered.predictedLabel());
        result.put("modelConfidence", triggered.confidence());
        result.put("modelRisk", round(modelRisk));
        result.put("triggeredEnvironment", triggeredEnvironment);
        result.put("evaluatedSkills", predictions.stream().map(SkillModelPrediction::skill).distinct().toList());
        return result;
    }

    private double aggregationPriority(SkillModelPrediction prediction) {
        double base = prediction.riskScore();
        if (prediction.confidence() >= 0.80) base += 0.06;
        if (!"normal".equalsIgnoreCase(prediction.predictedLabel())) base += 0.03;
        return base;
    }

    private double adjustedRisk(DetectionEnvironment environment, SkillModelPrediction prediction, String text, List<String> contextLines) {
        double risk = prediction.riskScore();
        String corpus = ((text == null ? "" : text) + "\n" + String.join("\n", contextLines)).toLowerCase(Locale.ROOT);
        if (environment == DetectionEnvironment.GAMING && looksLikeGameAttack(corpus) && "insult".equals(prediction.predictedLabel())) {
            risk = Math.max(risk, 0.84);
        }
        if (environment == DetectionEnvironment.TRADING_PLATFORM && looksLikeTradeDiversion(corpus) && "ad_spam".equals(prediction.predictedLabel())) {
            risk = Math.max(risk, 0.86);
        }
        if (environment == DetectionEnvironment.SOCIAL_PLATFORM && looksLikeSocialAttack(corpus) && "insult".equals(prediction.predictedLabel())) {
            risk = Math.max(risk, 0.80);
        }
        return round(risk);
    }

    private List<DetectionEnvironment> candidateEnvironments(ModerationRequest request, EnvironmentSelection selection) {
        if (!request.safeSkill().isBlank()) {
            return List.of(parseEnvironment(request.safeSkill()));
        }
        List<DetectionEnvironment> candidates = new ArrayList<>();
        selection.environmentScores().entrySet().stream()
                .filter(entry -> !"GENERAL".equals(entry.getKey()))
                .filter(entry -> entry.getValue() >= 0.12)
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(2)
                .forEach(entry -> candidates.add(parseEnvironment(entry.getKey())));
        if (candidates.isEmpty()) {
            candidates.add(selection.primaryEnvironment());
        }
        return candidates.stream().filter(env -> env != DetectionEnvironment.GENERAL).distinct().toList();
    }

    private DetectionEnvironment parseEnvironment(String value) {
        try {
            return DetectionEnvironment.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return DetectionEnvironment.GAMING;
        }
    }

    private boolean looksLikeGameAttack(String corpus) {
        return corpus.contains("队友") || corpus.contains("送人头") || corpus.contains("排位") || corpus.contains("挂机") || corpus.contains("菜");
    }

    private boolean looksLikeTradeDiversion(String corpus) {
        return corpus.contains("加微") || corpus.contains("vx") || corpus.contains("wx") || corpus.contains("qq") || corpus.contains("私聊") || corpus.contains("下单") || corpus.contains("货源") || corpus.contains("站外");
    }

    private boolean looksLikeSocialAttack(String corpus) {
        return corpus.contains("评论区") || corpus.contains("互喷") || corpus.contains("挂人") || corpus.contains("网暴") || corpus.contains("喷");
    }

    private double round(double value) { return Math.round(value * 100.0) / 100.0; }
}

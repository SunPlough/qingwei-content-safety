# 模型增强后端说明

本版本将后端从“轻量演示训练器”升级为“可接入外部中文安全数据集、可运行专项对抗评测、可调用 Qwen3Guard 离线教师”的工程骨架。

## 已接入的增强方向

1. **ToxiCN + 私有数据融合训练**
   - 私有数据目录：`datasets/private/`
   - ToxiCN 目录：`datasets/external/toxicn/`
   - 融合输出目录：`runtime/datasets/fused/`
   - 通过 `trainer/prepare_skill_dataset.py` 构建融合训练集。

2. **ToxiCloakCN + PCR-ToxiCN 对抗评测**
   - 评测数据目录：
     - `datasets/benchmarks/toxicloakcn/`
     - `datasets/benchmarks/pcr-toxicn/`
   - 通过 `trainer/run_adversarial_eval.py` 执行专项评测准备与结果汇总。

3. **Qwen3Guard 离线教师复判**
   - 教师复判脚本：`trainer/run_qwen3guard_teacher.py`
   - 支持 OpenAI-compatible API 方式接入本地部署的 Qwen3Guard / vLLM 服务。
   - 复判产物输出到 `runtime/teacher_review/`。

4. **社交平台 Skill 的会话结构建模**
   - 新增 `ConversationStructureFeatureService`
   - 将回复链、@提及、争执/挂人信号转成特征 token 注入二层模型输入。

5. **C2TU 风格 cloak 恢复**
   - 新增 `C2tuInspiredCloakRecoveryService`
   - 位于 L1 与 L2 之间，用于识别并恢复同音/近形 cloak 表达。

## 推荐运行顺序

1. 导入私有训练数据到 `datasets/private/`
2. 放入 ToxiCN 数据到 `datasets/external/toxicn/`
3. 点击训练台上的“构建融合训练集”
4. 点击“开始训练”或“加强训练”
5. 放入 ToxiCloakCN / PCR-ToxiCN 数据后运行“对抗评测”
6. 配置 Qwen3Guard API 后运行“离线教师复判”

## 训练栈说明

默认训练脚本已切换到 `trainer/train_skill_models_enhanced.py`：
- 优先使用 `Transformers + PEFT`
- 若缺少依赖，则自动回退到内置轻量训练器，保证原型阶段仍可运行

增强依赖见：`trainer/requirements-enhanced.txt`

## 关键配置

见 `application.yml` 中：
- `content-safety.trainer.*`
- `content-safety.enhancement.datasets.*`
- `content-safety.enhancement.evaluation.*`
- `content-safety.enhancement.teacher.*`
- `content-safety.enhancement.c2tu.*`

# 内容安全项目当前实现（v0.6）

当前项目主链路已经调整为：

规则召回 → Skill 模型精判 → 大模型离线反思 → 少量人工校验 → 训练资产生成

## 1. 在线检测

- L1：`SensitiveWordIsolatedRuleCore` + 结构化规则 + C2TU 风格 cloak 恢复
- L2：语境路由 + 多 Skill 风险聚合
  - `gaming`
  - `trading_platform`
  - `social_platform`
- L3：策略处置（PASS / REVIEW / REJECT）

说明：不再引入“强裁决模型”在线裁决，改为多 Skill 风险聚合。
任一 Skill 高置信高风险命中即可违规；多 Skill 中低置信时进入 REVIEW。

## 2. 离线反思

- 在线样本会以轻标注形式写入 `ReflectionMemory`
- 通过 `/api/v1/reflection/run` 执行离线反思
- 当前内置的是工程骨架与启发式反思，后续可替换为 DeepSeek / Qwen3Guard 等教师模型

反思输出：
- correctedLabel
- rootCause
- speechAct
- targetType
- variants
- shouldTrain
- requiresHumanCheck

## 3. 少量人工校验

- 对 `requiresHumanCheck=true` 的反思资产，走 `/api/v1/human-review/submit`
- 人工校验通过后的样本会写入 `runtime/training/assets/*_reflection_assets.jsonl`
- 后续训练可以直接复用这批训练资产

## 4. 训练与推理

- 训练：Transformers / PEFT / ONNX 导出脚本骨架已接入
- 推理：支持 `onnx_local_python` / `triton_http`
- 运行期如未训练出 ONNX/Triton 产物，会回退到旧版 manifest 推理

## 5. 前端

前端只保留两个页面：

- `/index.html`：检测台
- `/trainer.html`：训练台

离线反思与人工校验当前仅提供后端接口，不在前端暴露复杂操作。

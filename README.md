# 轻卫：基于 Agent 的内容安全检测系统

轻卫是一套面向中文文本治理场景的内容安全检测原型系统。项目围绕“高召回、可解释、可反馈、可训练”的目标，构建了从规则召回、语境 Skill 路由、神经语言模型精判，到离线反思、人审回流和训练资产生成的闭环链路。

当前实现对应项目文档中的 v0.6 阶段，发布主体为 `project_v3` 目录。

## 项目简介

系统主要用于识别和治理中文文本中的风险表达，包括辱骂、人身攻击、低俗色情、违规思想传播、广告导流，以及谐音、拆字、空格分隔、符号插入、繁简混写、字母数字替换等对抗规避表达。

项目采用分层式架构：

```text
输入文本
  -> L1 规则召回与文本归一化
  -> L2 语境路由与多 Skill 模型精判
  -> L3 策略处置与风险分级
  -> L4 离线反思与人工复核
  -> L5 训练资产生成与模型增强
  -> 输出：PASS / REVIEW / REJECT
```

## 核心特性

- 隔离式规则核心：保留 `houbb/sensitive-word` 默认能力，并通过项目词典做增量补强。
- 多视图文本归一化：支持零宽字符、繁简转换、谐音映射、混淆字符和联系方式规避恢复。
- 场景化 Skill 路由：支持 `gaming`、`trading_platform`、`social_platform` 三类检测环境。
- 多 Skill 风险聚合：根据不同业务环境下的风险重点进行语义精判和策略处置。
- 训练台与检测台：提供浏览器页面用于实时检测、训练概览、样本导入和模型训练。
- 离线反思链路：沉淀边界样本、误判样本和人工复核结果，生成可复用训练资产。
- 模型增强骨架：预留 Transformers、PEFT、ONNX Runtime、Triton 与 Qwen3Guard 教师复判接入。

## 技术栈

- Java 17
- Spring Boot 3.3.5
- Maven Wrapper
- houbb/sensitive-word
- opencc4j
- Python 3.x 训练脚本
- 可选：Transformers、PEFT、ONNX Runtime、Triton Inference Server

## 目录结构

```text
.
├── src/main/java/com/example/contentsafety
│   ├── application/          # 检测、策略、训练、反思等应用服务
│   ├── controller/           # REST API
│   ├── domain/               # 领域模型与枚举
│   └── infrastructure/       # 规则核心、Agent Skill、Memory 等基础设施
├── src/main/resources
│   ├── dict/                 # 分类词典、白名单、谐音与混淆字符映射
│   ├── static/               # 检测台、训练台与入口页
│   └── application.yml       # 服务、规则、训练和增强配置
├── datasets/                 # 示例数据、私有样例和评测种子数据
├── runtime/                  # 轻量基线模型与运行期资产目录
├── trainer/                  # 训练、推理、评测和教师复判脚本
├── docs/                     # 架构、技术路线和模型增强说明
└── request-examples.http     # 接口调试示例
```

## 快速开始

### 环境要求

- JDK 17+
- Git
- Windows PowerShell、Linux shell 或 macOS shell
- 可选：Python 3.10+，用于运行训练与增强脚本

### 启动后端

Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Linux / macOS:

```bash
./mvnw spring-boot:run
```

默认服务地址：

```text
http://localhost:8080/
```

常用页面：

- 检测台：`http://localhost:8080/index.html`
- 训练台：`http://localhost:8080/trainer.html`
- 健康检查：`http://localhost:8080/actuator/health`

## 配置说明

主要配置位于 `src/main/resources/application.yml`。

界面模式：

```yml
content-safety:
  ui:
    mode: moderation # moderation | training | dual
```

策略阈值：

```yml
content-safety:
  decision:
    reject-threshold: 0.80
    review-threshold: 0.45
```

训练配置：

```yml
content-safety:
  trainer:
    script-path: trainer/train_skill_models_enhanced.py
    dataset-dir: datasets/samples
    asset-dir: runtime/training/assets
    model-dir: runtime/models
    inference-provider: onnx_local_python # onnx_local_python | triton_http
```

教师模型默认关闭，如需接入本地 Qwen3Guard 或 OpenAI-compatible 服务，再配置 `content-safety.enhancement.teacher`。

## API 示例

完整检测：

```http
POST /api/v1/moderation/check
Content-Type: application/json

{
  "text": "你个傻福队友",
  "skill": "gaming",
  "context": "这把排位不能再演了\n你又送人头"
}
```

仅测试规则层：

```http
POST /api/v1/moderation/test-word/rule-only
Content-Type: application/json

{
  "text": "加vx123456789谈货源"
}
```

查看 Skill 选择：

```http
POST /api/v1/moderation/context-skill/select
Content-Type: application/json

{
  "text": "你还敢来评论区挂人",
  "skill": "social_platform",
  "context": "评论区又吵起来了\n别再互喷了"
}
```

训练概览：

```http
GET /api/v1/training/overview
```

运行离线反思：

```http
POST /api/v1/reflection/run
Content-Type: application/json

{}
```

更多示例见 `request-examples.http`。

## 训练与模型增强

安装增强训练依赖：

```bash
pip install -r trainer/requirements-enhanced.txt
```

运行指定 Skill 的增强训练：

```bash
python trainer/train_skill_models_enhanced.py \
  --dataset-dir datasets/samples \
  --asset-dir runtime/training/assets \
  --model-dir runtime/models \
  --base-model hfl/chinese-roberta-wwm-ext-large \
  --use-peft true \
  --lora-rank 16 \
  --export-onnx true \
  --build-triton-repo true \
  --triton-repo-dir runtime/triton_model_repository \
  --skills gaming
```

如缺少深度学习依赖，训练脚本会回退到内置轻量训练器，便于原型阶段快速验证。

## 文档索引

- `docs/PROJECT_PIPELINE_V3.md`：当前 v0.6 实现主链路
- `docs/ARCHITECTURE.md`：隔离式规则核心架构
- `docs/MODEL_ENHANCEMENT_BACKEND.md`：模型增强后端说明
- `docs/TRANSFORMERS_PEFT_ONNX_TRITON.md`：训练、ONNX 与 Triton 推理闭环
- `docs/TRAINING_GUI_AND_SKILL_MODELS.md`：训练台与 Skill 模型说明
- `docs/RUN_ON_WINDOWS.md`：Windows 运行说明

## 版本演进

- v0.1：第一层规则召回检测
- v0.2.1：第二层语境 Skill 选择
- v0.3：初代可训练 Skill 模型
- v0.6：多 Skill 风险聚合、离线反思、人审回流、训练资产生成与模型增强骨架

## 注意事项

- 仓库默认保留小型示例数据和轻量基线 manifest，便于演示和调试。
- `target/`、Python 缓存、训练中间产物、ONNX 导出、Triton 模型仓库和本地教师复判结果不会提交。
- 若配置真实 API Key，请通过本地配置或环境变量管理，不要提交到 GitHub。

## 许可证

当前项目尚未指定开源许可证。如需公开协作，建议后续补充 `LICENSE` 文件。

# 训练过程与 DeepSeek 反思说明

## 训练过程优化

- 训练脚本在启动后会先输出依赖检查、数据收集、模型加载、训练开始、ONNX 导出等阶段日志。
- 后端会将 Python 进程输出实时累计到训练状态中，前端训练台会自动轮询并展示。
- 若未安装 transformers/peft/optimum，将自动回退到内置轻量训练器。

## DeepSeek 反思配置

训练台新增“DeepSeek 反思配置”区域，可配置：
- Provider
- API Base
- API Key
- Model
- 单次最大样本数
- 请求超时

推荐值：
- API Base: `https://api.deepseek.com`
- Model: `deepseek-chat`

保存后会写入：
- `runtime/reflection/reflection_config.json`

## 反思链路

- Memory 轻标注入库
- 手动触发离线反思
- 若配置了 DeepSeek API，则调用 DeepSeek 复判并生成训练资产
- 若未配置，则回退到启发式反思
- 训练资产会写入：
  - `runtime/reflection/reflection_assets.jsonl`
  - `runtime/training/assets/*_reflection_assets.jsonl`

## 监视入口

- `trainer.html` 中可直接查看：
  - 训练任务状态
  - 反思状态
  - 最近 Memory
  - 最近训练资产
  - 最近人工校验

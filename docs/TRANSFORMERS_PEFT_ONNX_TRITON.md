# Transformers/PEFT + ONNX/Triton 推理闭环

这版后端将运行期 Skill 模型从旧版轻量 `model_manifest.json` 推理升级为：

1. `Transformers + PEFT(LoRA)` 训练
2. 导出本地 `ONNX` 模型目录
3. 本地 `ONNX Runtime`（通过 Python helper）推理
4. 可选构建 `Triton` Python backend 模型仓库并通过 HTTP 推理

## 目录结构

```text
runtime/models/{skill}/
  adapter/
  merged/
  onnx/
    model.onnx
    tokenizer.json
  deployment_manifest.json

runtime/triton_model_repository/
  cs_{skill}_moderation/
    config.pbtxt
    1/
      model.py
      assets/
        labels.json
        onnx_model/
```

## 训练依赖

安装：

```bash
pip install -r trainer/requirements-enhanced.txt
```

## 训练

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

## 运行期推理模式

在 `application.yml` 中配置：

```yml
content-safety:
  trainer:
    inference-provider: onnx_local_python # onnx_local_python | triton_http
    triton-url: http://localhost:8000
```

- `onnx_local_python`：Java 后端调用 `trainer/run_skill_inference.py`，在本地使用 ONNX Runtime 推理。
- `triton_http`：Java 后端向 Triton 的 `v2/models/{model}/infer` 发起请求。

## Triton 启动示例

```bash
tritonserver --model-repository runtime/triton_model_repository
```

> 当前 Triton 模式通过 Python backend 封装 ONNX 模型与 tokenizer，输入为原始 `TEXT` 与 `CONTEXT` 字符串，便于与现有 Java 后端对接。

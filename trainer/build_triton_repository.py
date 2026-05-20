#!/usr/bin/env python3
import json
import shutil
from pathlib import Path
from typing import List

PREPROCESSOR = '''# placeholder; single python backend performs preprocessing + ONNX inference + postprocessing
'''

MODEL_PY = r'''import json
import os
import numpy as np
import triton_python_backend_utils as pb_utils
from transformers import AutoTokenizer
from optimum.onnxruntime import ORTModelForSequenceClassification


class TritonPythonModel:
    def initialize(self, args):
        model_dir = args["model_repository"] + "/" + args["model_name"] + "/" + args["model_version"]
        assets_dir = os.path.join(model_dir, "assets")
        with open(os.path.join(assets_dir, "labels.json"), "r", encoding="utf-8") as f:
            self.labels = json.load(f)
        self.tokenizer = AutoTokenizer.from_pretrained(os.path.join(assets_dir, "onnx_model"), trust_remote_code=True)
        self.model = ORTModelForSequenceClassification.from_pretrained(os.path.join(assets_dir, "onnx_model"))

    def execute(self, requests):
        responses = []
        for request in requests:
            text_tensor = pb_utils.get_input_tensor_by_name(request, "TEXT")
            context_tensor = pb_utils.get_input_tensor_by_name(request, "CONTEXT")
            text = text_tensor.as_numpy()[0].decode("utf-8") if text_tensor is not None else ""
            context = context_tensor.as_numpy()[0].decode("utf-8") if context_tensor is not None else ""
            corpus = (text + "\n" + context).strip()
            inputs = self.tokenizer(corpus, truncation=True, padding=True, return_tensors="np")
            outputs = self.model(**inputs)
            logits = outputs.logits[0]
            exp = np.exp(logits - np.max(logits))
            probs = exp / np.sum(exp)
            best = int(np.argmax(probs))
            label = self.labels[best]
            confidence = float(probs[best])
            risk = {"ideology": 0.95, "pornography": 0.93, "insult": 0.80, "ad_spam": 0.76}.get(label, 0.10)
            out_label = pb_utils.Tensor("LABEL", np.array([label.encode("utf-8")], dtype=np.object_))
            out_conf = pb_utils.Tensor("CONFIDENCE", np.array([confidence], dtype=np.float32))
            out_risk = pb_utils.Tensor("RISK", np.array([risk], dtype=np.float32))
            out_status = pb_utils.Tensor("STATUS", np.array([b"triton_python_onnx"], dtype=np.object_))
            responses.append(pb_utils.InferenceResponse(output_tensors=[out_label, out_conf, out_risk, out_status]))
        return responses
'''

CONFIG_TEMPLATE = '''name: "{model_name}"
backend: "python"
max_batch_size: 0
input [
  {{ name: "TEXT" data_type: TYPE_STRING dims: [ 1 ] }},
  {{ name: "CONTEXT" data_type: TYPE_STRING dims: [ 1 ] }}
]
output [
  {{ name: "LABEL" data_type: TYPE_STRING dims: [ 1 ] }},
  {{ name: "CONFIDENCE" data_type: TYPE_FP32 dims: [ 1 ] }},
  {{ name: "RISK" data_type: TYPE_FP32 dims: [ 1 ] }},
  {{ name: "STATUS" data_type: TYPE_STRING dims: [ 1 ] }}
]
instance_group [ {{ kind: KIND_CPU }} ]
'''


def build_repository(skill: str, onnx_dir: Path, repo_dir: Path, model_prefix: str, labels: List[str]) -> bool:
    try:
        model_name = f'{model_prefix}{skill}_moderation'
        target = repo_dir / model_name / '1'
        assets = target / 'assets'
        onnx_assets = assets / 'onnx_model'
        if target.exists():
            shutil.rmtree(target.parent)
        onnx_assets.mkdir(parents=True, exist_ok=True)
        for item in onnx_dir.iterdir():
            dest = onnx_assets / item.name
            if item.is_dir():
                shutil.copytree(item, dest, dirs_exist_ok=True)
            else:
                shutil.copy2(item, dest)
        (assets / 'labels.json').write_text(json.dumps(labels, ensure_ascii=False, indent=2), encoding='utf-8')
        (target / 'model.py').write_text(MODEL_PY, encoding='utf-8')
        (target.parent / 'config.pbtxt').write_text(CONFIG_TEMPLATE.format(model_name=model_name), encoding='utf-8')
        return True
    except Exception:
        return False


if __name__ == '__main__':
    import argparse
    ap = argparse.ArgumentParser()
    ap.add_argument('--skill', required=True)
    ap.add_argument('--onnx-dir', required=True)
    ap.add_argument('--repo-dir', required=True)
    ap.add_argument('--model-prefix', default='cs_')
    ap.add_argument('--labels', default='normal,insult,ad_spam,pornography,ideology')
    args = ap.parse_args()
    ok = build_repository(args.skill, Path(args.onnx_dir), Path(args.repo_dir), args.model_prefix, [x for x in args.labels.split(',') if x])
    raise SystemExit(0 if ok else 1)

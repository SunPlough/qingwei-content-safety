#!/usr/bin/env python3
import argparse
import json
import sys
from pathlib import Path


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--model-root', required=True)
    ap.add_argument('--skill', required=True)
    args = ap.parse_args()

    try:
        payload = json.loads(sys.stdin.read() or '{}')
        text = str(payload.get('text', '') or '')
        context_lines = payload.get('contextLines') or []
        if not isinstance(context_lines, list):
            context_lines = [str(context_lines)]
        context = '\n'.join([str(x) for x in context_lines if str(x).strip()])
        onnx_dir = Path(args.model_root) / args.skill / 'onnx'
        if not (onnx_dir / 'model.onnx').exists():
            print(json.dumps({'available': False, 'status': 'onnx_missing', 'label': 'unavailable', 'confidence': 0.0, 'risk': 0.0}, ensure_ascii=False))
            return
        from transformers import AutoTokenizer
        from optimum.onnxruntime import ORTModelForSequenceClassification
        tokenizer = AutoTokenizer.from_pretrained(str(onnx_dir), trust_remote_code=True)
        model = ORTModelForSequenceClassification.from_pretrained(str(onnx_dir))
        corpus = (text + '\n' + context).strip()
        inputs = tokenizer(corpus, truncation=True, padding=True, return_tensors='pt')
        outputs = model(**inputs)
        import torch
        probs = torch.softmax(outputs.logits, dim=-1)[0].detach().cpu().numpy().tolist()
        best = max(range(len(probs)), key=lambda i: probs[i])
        labels = ['normal', 'insult', 'ad_spam', 'pornography', 'ideology']
        label = labels[best] if best < len(labels) else 'normal'
        risk = {'ideology': 0.95, 'pornography': 0.93, 'insult': 0.80, 'ad_spam': 0.76}.get(label, 0.10)
        print(json.dumps({'available': True, 'status': 'onnx_local_python', 'label': label, 'confidence': float(probs[best]), 'risk': risk}, ensure_ascii=False))
    except Exception as exc:
        print(json.dumps({'available': False, 'status': f'error: {exc}', 'label': 'unavailable', 'confidence': 0.0, 'risk': 0.0}, ensure_ascii=False))


if __name__ == '__main__':
    main()

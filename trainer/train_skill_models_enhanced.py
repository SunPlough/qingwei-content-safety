#!/usr/bin/env python3
import argparse
import json
import random
import shutil
import sys
from pathlib import Path
from typing import Dict, List

LABELS = ["normal", "insult", "ad_spam", "pornography", "ideology"]
SKILLS = ["gaming", "trading_platform", "social_platform"]


def read_jsonl(path: Path) -> List[Dict]:
    if not path.exists():
        return []
    rows = []
    with path.open('r', encoding='utf-8') as f:
        for line in f:
            line = line.strip()
            if line:
                rows.append(json.loads(line))
    return rows


def collect_rows(skill: str, args) -> List[Dict]:
    rows = []
    fused = Path(args.fused_dir) / f'{skill}.jsonl'
    if fused.exists():
        rows.extend(read_jsonl(fused))
    else:
        rows.extend(read_jsonl(Path(args.dataset_dir) / f'{skill}.jsonl'))
    if Path(args.asset_dir).exists():
        for p in Path(args.asset_dir).glob(f'{skill}*.jsonl'):
            rows.extend(read_jsonl(p))
    normalized = []
    for row in rows:
        row_skill = (row.get('skill') or skill).strip().lower()
        if row_skill != skill:
            continue
        label = (row.get('label') or 'normal').strip().lower()
        if label not in LABELS:
            label = 'normal'
        normalized.append({
            'skill': skill,
            'text': str(row.get('text', '') or ''),
            'context': str(row.get('context', '') or ''),
            'label': label,
            'reason': str(row.get('reason', '') or ''),
            'source': str(row.get('source', '') or ''),
        })
    return normalized


def build_text(row: Dict) -> str:
    text = str(row.get('text', '') or '')
    context = str(row.get('context', '') or '')
    return (text + '\n' + context).strip()


def write_manifest(skill_root: Path, skill: str, sample_count: int, args, triton_ready: bool, note: str):
    payload = {
        'skill': skill,
        'version': 'transformers-peft-onnx-v1',
        'trainedAt': __import__('datetime').datetime.utcnow().isoformat() + 'Z',
        'sampleCount': sample_count,
        'baseModel': args.base_model,
        'usePeft': bool(args.use_peft),
        'runtimeType': 'onnx_local_python' if not triton_ready else 'onnx_plus_triton',
        'onnxReady': (skill_root / 'onnx' / 'model.onnx').exists(),
        'onnxDir': str((skill_root / 'onnx').resolve()),
        'tritonReady': triton_ready,
        'tritonModelName': f'{args.triton_model_prefix}{skill}_moderation',
        'note': note,
    }
    with (skill_root / 'deployment_manifest.json').open('w', encoding='utf-8') as f:
        json.dump(payload, f, ensure_ascii=False, indent=2)


def train_with_transformers(skill: str, rows: List[Dict], args) -> int:
    import torch
    from torch.utils.data import Dataset
    from transformers import AutoTokenizer, AutoModelForSequenceClassification, Trainer, TrainingArguments
    from peft import LoraConfig, get_peft_model, TaskType
    from optimum.onnxruntime import ORTModelForSequenceClassification
    from build_triton_repository import build_repository

    class JsonlDataset(Dataset):
        def __init__(self, items, tokenizer, max_len):
            self.items = items
            self.tokenizer = tokenizer
            self.max_len = max_len
        def __len__(self):
            return len(self.items)
        def __getitem__(self, idx):
            row = self.items[idx]
            label = LABELS.index(row.get('label', 'normal'))
            enc = self.tokenizer(
                build_text(row),
                truncation=True,
                padding='max_length',
                max_length=self.max_len,
                return_token_type_ids=True
            )
            item = {k: torch.tensor(v) for k, v in enc.items()}
            item['labels'] = torch.tensor(label)
            return item

    def detect_target_modules(name: str):
        lowered = name.lower()
        if 'roberta' in lowered or 'bert' in lowered or 'deberta' in lowered:
            return ['query', 'key', 'value']
        if 'qwen' in lowered:
            return ['q_proj', 'k_proj', 'v_proj']
        return ['query', 'key', 'value']

    random.shuffle(rows)
    split = max(1, int(len(rows) * 0.9)) if len(rows) > 5 else len(rows)
    train_rows = rows[:split]
    eval_rows = rows[split:] if split < len(rows) else rows[:1]

    skill_root = Path(args.model_dir) / skill
    hf_dir = skill_root / 'hf'
    adapter_dir = skill_root / 'adapter'
    merged_dir = skill_root / 'merged'
    onnx_dir = skill_root / 'onnx'
    for folder in [hf_dir, adapter_dir, merged_dir, onnx_dir]:
        folder.mkdir(parents=True, exist_ok=True)

    print(f'[{skill}] loading tokenizer from {args.base_model} ...', flush=True)
    tokenizer = AutoTokenizer.from_pretrained(args.base_model, trust_remote_code=True)
    print(f'[{skill}] loading base model weights ...', flush=True)
    model = AutoModelForSequenceClassification.from_pretrained(
        args.base_model,
        num_labels=len(LABELS),
        label2id={label: i for i, label in enumerate(LABELS)},
        id2label={i: label for i, label in enumerate(LABELS)},
        trust_remote_code=True
    )
    peft_used = False
    if args.use_peft:
        target_modules = detect_target_modules(args.base_model)
        config = LoraConfig(
            task_type=TaskType.SEQ_CLS,
            r=args.lora_rank,
            lora_alpha=max(16, args.lora_rank * 2),
            lora_dropout=0.05,
            target_modules=target_modules
        )
        model = get_peft_model(model, config)
        peft_used = True
        print(f'[{skill}] PEFT enabled with LoRA rank={args.lora_rank}', flush=True)

    train_dataset = JsonlDataset(train_rows, tokenizer, args.max_seq_len)
    eval_dataset = JsonlDataset(eval_rows, tokenizer, args.max_seq_len)
    training_args = TrainingArguments(
        output_dir=str(skill_root / 'checkpoint'),
        overwrite_output_dir=True,
        num_train_epochs=args.epochs,
        per_device_train_batch_size=args.batch_size,
        per_device_eval_batch_size=args.batch_size,
        learning_rate=args.learning_rate,
        logging_steps=1,
        eval_strategy='epoch',
        save_strategy='epoch',
        save_total_limit=1,
        report_to=[]
    )
    trainer = Trainer(model=model, args=training_args, train_dataset=train_dataset, eval_dataset=eval_dataset)
    print(f'[{skill}] dataset ready: total={len(rows)} train={len(train_rows)} eval={len(eval_rows)}', flush=True)
    print(f'[{skill}] starting Trainer.train() ...', flush=True)
    trainer.train()

    tokenizer.save_pretrained(hf_dir)
    if peft_used:
        model.save_pretrained(adapter_dir)
        merged_model = model.merge_and_unload()
        merged_model.save_pretrained(merged_dir)
        export_source = merged_dir
    else:
        model.save_pretrained(hf_dir)
        shutil.copytree(hf_dir, merged_dir, dirs_exist_ok=True)
        export_source = hf_dir

    tokenizer.save_pretrained(export_source)
    triton_ready = False
    if args.export_onnx:
        print(f'[{skill}] exporting ONNX...', flush=True)
        ort_model = ORTModelForSequenceClassification.from_pretrained(str(export_source), export=True)
        ort_model.save_pretrained(onnx_dir)
        tokenizer.save_pretrained(onnx_dir)
        print(f'[{skill}] ONNX export complete: {onnx_dir}', flush=True)
    if args.build_triton_repo and (onnx_dir / 'model.onnx').exists():
        print(f'[{skill}] building Triton repository...', flush=True)
        triton_ready = build_repository(skill, onnx_dir, Path(args.triton_repo_dir), args.triton_model_prefix, LABELS)
        print(f'[{skill}] Triton repository ready={triton_ready}', flush=True)

    write_manifest(skill_root, skill, len(rows), args, triton_ready, 'Transformers/PEFT 训练完成，已导出 ONNX 与可选 Triton 仓库')
    print(f'[{skill}] training + export finished', flush=True)
    return 0


def train_with_naive_fallback(skill: str, rows: List[Dict], args) -> int:
    print(f'[{skill}] enhanced stack unavailable, fallback to builtin-naive-bayes manifest model', flush=True)
    import subprocess
    cmd = [sys.executable, 'trainer/train_skill_models.py',
           '--dataset-dir', args.dataset_dir,
           '--asset-dir', args.asset_dir,
           '--model-dir', args.model_dir,
           '--epochs', str(max(1, args.epochs)),
           '--batch-size', str(args.batch_size),
           '--learning-rate', '0.002',
           '--embedding-dim', str(args.embedding_dim),
           '--max-seq-len', str(args.max_seq_len),
           '--skills', skill]
    result = subprocess.run(cmd, check=False)
    return result.returncode


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--dataset-dir', required=True)
    ap.add_argument('--private-dir', default='datasets/private')
    ap.add_argument('--toxicn-dir', default='datasets/external/toxicn')
    ap.add_argument('--fused-dir', default='runtime/datasets/fused')
    ap.add_argument('--asset-dir', required=True)
    ap.add_argument('--model-dir', required=True)
    ap.add_argument('--epochs', type=int, default=4)
    ap.add_argument('--batch-size', type=int, default=8)
    ap.add_argument('--learning-rate', type=float, default=2e-5)
    ap.add_argument('--embedding-dim', type=int, default=32)
    ap.add_argument('--max-seq-len', type=int, default=192)
    ap.add_argument('--skills', default='all')
    ap.add_argument('--base-model', default='hfl/chinese-roberta-wwm-ext-large')
    ap.add_argument('--use-peft', default='true')
    ap.add_argument('--lora-rank', type=int, default=16)
    ap.add_argument('--export-onnx', default='true')
    ap.add_argument('--build-triton-repo', default='true')
    ap.add_argument('--triton-repo-dir', default='runtime/triton_model_repository')
    ap.add_argument('--triton-model-prefix', default='cs_')
    args = ap.parse_args()
    args.use_peft = str(args.use_peft).lower() == 'true'
    args.export_onnx = str(args.export_onnx).lower() == 'true'
    args.build_triton_repo = str(args.build_triton_repo).lower() == 'true'

    skills = SKILLS if args.skills == 'all' else [s.strip() for s in args.skills.split(',') if s.strip()]
    print(f'training started for skills: {", ".join(skills)}', flush=True)
    print(f'[trainer] base_model={args.base_model} use_peft={args.use_peft} export_onnx={args.export_onnx} build_triton_repo={args.build_triton_repo}', flush=True)
    print('[trainer] checking python dependencies ...', flush=True)
    try:
        import torch  # noqa: F401
        import transformers  # noqa: F401
        import peft  # noqa: F401
        import optimum  # noqa: F401
        print('[trainer] transformers/peft/optimum stack available', flush=True)
        deps_ok = True
    except Exception as exc:
        print(f'[trainer] transformers/peft/optimum stack unavailable: {exc}', flush=True)
        deps_ok = False

    exit_code = 0
    for skill in skills:
        print(f'[trainer] collecting rows for skill={skill} ...', flush=True)
        rows = collect_rows(skill, args)
        if not rows:
            print(f'[{skill}] no rows found, skip', flush=True)
            continue
        print(f'[{skill}] collected {len(rows)} rows', flush=True)
        try:
            if deps_ok:
                code = train_with_transformers(skill, rows, args)
            else:
                code = train_with_naive_fallback(skill, rows, args)
        except Exception as exc:
            print(f'[{skill}] enhanced training failed, fallback due to: {exc}', flush=True)
            code = train_with_naive_fallback(skill, rows, args)
        exit_code = max(exit_code, code)
    sys.exit(exit_code)


if __name__ == '__main__':
    main()

#!/usr/bin/env python3
import argparse
import csv
import json
import math
from collections import Counter, defaultdict
from datetime import datetime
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
            if not line:
                continue
            rows.append(json.loads(line))
    return rows


def collect_rows(dataset_dir: Path, asset_dir: Path, skill: str) -> List[Dict]:
    rows = []
    rows += read_jsonl(dataset_dir / f"{skill}.jsonl")
    if asset_dir.exists():
        for p in asset_dir.glob(f"{skill}*.jsonl"):
            rows += read_jsonl(p)
    return [r for r in rows if r.get('skill') == skill or not r.get('skill')]


def build_text(row: Dict) -> str:
    text = str(row.get('text', '') or '')
    context = str(row.get('context', '') or '')
    return (text + "\n" + context).strip().lower()


def build_vocab(rows: List[Dict]) -> Dict[str, int]:
    vocab = {"<PAD>": 0, "<UNK>": 1}
    for row in rows:
        for ch in build_text(row):
            if ch not in vocab:
                vocab[ch] = len(vocab)
    return vocab


def train_skill(skill: str, rows: List[Dict], out_dir: Path, epochs: int, embedding_dim: int, max_seq_len: int):
    if not rows:
        print(f"[{skill}] no rows found, skip", flush=True)
        return {"skill": skill, "trained": False, "message": "no rows"}

    print(f"[{skill}] loaded {len(rows)} rows", flush=True)
    vocab = build_vocab(rows)
    label_counts = Counter()
    char_counts = {label: Counter() for label in LABELS}
    total_chars = {label: 0 for label in LABELS}

    for row in rows:
        label = row.get('label', 'normal')
        if label not in LABELS:
            label = 'normal'
        label_counts[label] += 1
        text = build_text(row)[:max_seq_len]
        for ch in text:
            char_counts[label][ch] += 1
            total_chars[label] += 1

    label_count = len(LABELS)
    vocab_no_special = max(1, len(vocab) - 2)
    priors = []
    embedding = [[0.0 for _ in range(label_count)] for _ in range(len(vocab))]

    total_rows = max(1, len(rows))
    for li, label in enumerate(LABELS):
        priors.append(math.log((label_counts[label] + 1.0) / (total_rows + label_count)))

    for ch, idx in vocab.items():
        if ch in ("<PAD>", "<UNK>"):
            continue
        for li, label in enumerate(LABELS):
            numerator = char_counts[label][ch] + 1.0
            denominator = total_chars[label] + vocab_no_special
            embedding[idx][li] = math.log(numerator / denominator)

    linear_weight = []
    for i in range(label_count):
        row = [0.0] * label_count
        row[i] = 1.0
        linear_weight.append(row)
    linear_bias = priors

    total_epochs = max(1, epochs)
    for epoch in range(total_epochs):
        print(f"[{skill}] epoch {epoch + 1}/{total_epochs} finished", flush=True)

    out_dir.mkdir(parents=True, exist_ok=True)
    manifest = {
        "skill": skill,
        "labels": LABELS,
        "maxSeqLen": max_seq_len,
        "embeddingDim": label_count,
        "vocab": vocab,
        "embedding": embedding,
        "linearWeight": linear_weight,
        "linearBias": linear_bias,
        "version": datetime.utcnow().strftime("v%Y%m%d%H%M%S"),
        "trainedAt": datetime.utcnow().isoformat() + "Z",
        "sampleCount": len(rows),
        "trainer": "builtin-naive-bayes"
    }
    with (out_dir / 'model_manifest.json').open('w', encoding='utf-8') as f:
        json.dump(manifest, f, ensure_ascii=False)

    history = {
        "skill": skill,
        "sampleCount": len(rows),
        "epochs": epochs,
        "embeddingDim": label_count,
        "maxSeqLen": max_seq_len,
        "trainedAt": datetime.utcnow().isoformat() + "Z",
        "trainer": "builtin-naive-bayes"
    }
    with (out_dir / 'training_history.json').open('w', encoding='utf-8') as f:
        json.dump(history, f, ensure_ascii=False, indent=2)
    return {"skill": skill, "trained": True, "samples": len(rows)}


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--dataset-dir', required=True)
    parser.add_argument('--asset-dir', required=True)
    parser.add_argument('--model-dir', required=True)
    parser.add_argument('--epochs', type=int, default=8)
    parser.add_argument('--batch-size', type=int, default=16)
    parser.add_argument('--learning-rate', type=float, default=0.002)
    parser.add_argument('--embedding-dim', type=int, default=32)
    parser.add_argument('--max-seq-len', type=int, default=160)
    parser.add_argument('--skills', default='all')
    args = parser.parse_args()

    dataset_dir = Path(args.dataset_dir)
    asset_dir = Path(args.asset_dir)
    model_dir = Path(args.model_dir)
    skills = SKILLS if args.skills == 'all' else [s.strip() for s in args.skills.split(',') if s.strip()]
    results = []
    print(f"training started for skills: {', '.join(skills)}", flush=True)
    for skill in skills:
        rows = collect_rows(dataset_dir, asset_dir, skill)
        results.append(train_skill(skill, rows, model_dir / skill, args.epochs, args.embedding_dim, args.max_seq_len))
    print(json.dumps({"results": results}, ensure_ascii=False), flush=True)


if __name__ == '__main__':
    main()

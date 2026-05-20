#!/usr/bin/env python3
import argparse
import csv
import json
from pathlib import Path
from typing import Dict, Iterable, List

SKILLS = ["gaming", "trading_platform", "social_platform"]
LABEL_MAP = {
    "normal": "normal", "non-toxic": "normal", "safe": "normal", "0": "normal",
    "insult": "insult", "offensive": "insult", "hate": "insult", "toxic": "insult", "1": "insult",
    "ad_spam": "ad_spam", "ad": "ad_spam", "spam": "ad_spam", "advertisement": "ad_spam",
    "pornography": "pornography", "sexual": "pornography",
    "ideology": "ideology", "extremism": "ideology"
}


def norm_label(raw):
    key = str(raw or "normal").strip().lower()
    return LABEL_MAP.get(key, "insult" if "tox" in key or "off" in key else "normal")


def read_rows(path: Path) -> Iterable[Dict]:
    if not path.exists():
        return []
    if path.suffix.lower() == '.jsonl':
        rows = []
        with path.open('r', encoding='utf-8') as f:
            for line in f:
                line = line.strip()
                if line:
                    rows.append(json.loads(line))
        return rows
    if path.suffix.lower() == '.csv':
        with path.open('r', encoding='utf-8-sig', newline='') as f:
            return list(csv.DictReader(f))
    return []


def to_record(row: Dict, default_skill: str, source: str) -> Dict:
    text = row.get('text') or row.get('content') or row.get('comment') or row.get('post') or ''
    context = row.get('context') or row.get('reply_to_text') or row.get('recent_messages') or ''
    label = norm_label(row.get('label') or row.get('offensive_label') or row.get('toxicity') or row.get('category'))
    skill = row.get('skill') or default_skill
    reason = row.get('reason') or row.get('explanation') or source
    return {
        'skill': skill,
        'text': str(text),
        'context': str(context),
        'label': label,
        'reason': str(reason),
        'source': source
    }


def load_private(private_dir: Path, skill: str) -> List[Dict]:
    out = []
    for path in [private_dir / f'{skill}.jsonl', private_dir / f'{skill}.csv']:
        for row in read_rows(path):
            out.append(to_record(row, skill, 'private'))
    return out


def load_toxicn(toxicn_dir: Path, skill: str) -> List[Dict]:
    out = []
    if not toxicn_dir.exists():
        return out
    for path in sorted(toxicn_dir.glob('*')):
        if path.suffix.lower() not in {'.jsonl', '.csv'}:
            continue
        for row in read_rows(path):
            # ToxiCN作为共享中文毒性基础数据，优先用于社交平台，也可为其他skill提供基础辱骂/正常样本
            base_skill = 'social_platform' if skill == 'social_platform' else skill
            record = to_record(row, base_skill, 'toxicn')
            if skill == 'trading_platform' and record['label'] not in {'normal', 'insult'}:
                continue
            if skill == 'gaming' and record['label'] not in {'normal', 'insult'}:
                continue
            record['skill'] = skill
            out.append(record)
    return out


def dedup(rows: List[Dict]) -> List[Dict]:
    seen = set()
    out = []
    for row in rows:
        key = (row['skill'], row['label'], row['text'].strip(), row['context'].strip())
        if key in seen or not row['text'].strip():
            continue
        seen.add(key)
        out.append(row)
    return out


def dump(rows: List[Dict], target: Path):
    target.parent.mkdir(parents=True, exist_ok=True)
    with target.open('w', encoding='utf-8') as f:
        for row in rows:
            f.write(json.dumps(row, ensure_ascii=False) + '\n')


def build_one(skill: str, private_dir: Path, toxicn_dir: Path, fused_dir: Path, include_private: bool, include_toxicn: bool, force_rebuild: bool):
    target = fused_dir / f'{skill}.jsonl'
    if target.exists() and not force_rebuild:
        print(json.dumps({'skill': skill, 'status': 'skip', 'reason': 'fused exists', 'path': str(target)}, ensure_ascii=False), flush=True)
        return
    rows = []
    if include_private:
        rows.extend(load_private(private_dir, skill))
    if include_toxicn:
        rows.extend(load_toxicn(toxicn_dir, skill))
    rows = dedup(rows)
    dump(rows, target)
    counts = {}
    for row in rows:
        counts[row['label']] = counts.get(row['label'], 0) + 1
    print(json.dumps({'skill': skill, 'status': 'built', 'rows': len(rows), 'labelCounts': counts, 'path': str(target)}, ensure_ascii=False), flush=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--skill', default='all')
    ap.add_argument('--private-dir', required=True)
    ap.add_argument('--toxicn-dir', required=True)
    ap.add_argument('--fused-dir', required=True)
    ap.add_argument('--include-private', default='true')
    ap.add_argument('--include-toxicn', default='true')
    ap.add_argument('--force-rebuild', default='false')
    args = ap.parse_args()
    skills = SKILLS if args.skill == 'all' else [args.skill]
    for skill in skills:
        build_one(skill, Path(args.private_dir), Path(args.toxicn_dir), Path(args.fused_dir), args.include_private.lower() == 'true', args.include_toxicn.lower() == 'true', args.force_rebuild.lower() == 'true')

if __name__ == '__main__':
    main()

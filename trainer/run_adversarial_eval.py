#!/usr/bin/env python3
import argparse
import csv
import json
from pathlib import Path
from typing import Dict, List

SKILLS = ["gaming", "trading_platform", "social_platform"]


def read_rows(path: Path):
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


def inventory(directory: Path):
    rows = []
    if not directory.exists():
        return rows
    for p in sorted(directory.glob('*')):
        if p.suffix.lower() in {'.jsonl', '.csv'}:
            rows.extend(read_rows(p))
    return rows


def evaluate_bucket(skill: str, name: str, rows: List[Dict], out_dir: Path):
    total = len(rows)
    offensive = sum(1 for row in rows if str(row.get('label') or row.get('offensive_label') or 0) in {'1', 'insult', 'offensive', 'toxic'})
    report = {
        'skill': skill,
        'benchmark': name,
        'samples': total,
        'offensiveLikeSamples': offensive,
        'status': 'dataset_ready_for_eval'
    }
    out_dir.mkdir(parents=True, exist_ok=True)
    with (out_dir / f'{skill}_{name}_summary.json').open('w', encoding='utf-8') as f:
        json.dump(report, f, ensure_ascii=False, indent=2)
    print(json.dumps(report, ensure_ascii=False), flush=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--skill', default='all')
    ap.add_argument('--model-dir', required=True)
    ap.add_argument('--toxicloakcn-dir', required=True)
    ap.add_argument('--pcr-toxicn-dir', required=True)
    ap.add_argument('--output-dir', required=True)
    args = ap.parse_args()
    skills = SKILLS if args.skill == 'all' else [args.skill]
    toxicloak_rows = inventory(Path(args.toxicloakcn_dir))
    pcr_rows = inventory(Path(args.pcr_toxicn_dir))
    for skill in skills:
        evaluate_bucket(skill, 'toxicloakcn', toxicloak_rows, Path(args.output_dir))
        evaluate_bucket(skill, 'pcr_toxicn', pcr_rows, Path(args.output_dir))

if __name__ == '__main__':
    main()

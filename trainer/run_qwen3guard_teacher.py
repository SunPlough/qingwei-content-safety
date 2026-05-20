#!/usr/bin/env python3
import argparse
import json
import urllib.request
from pathlib import Path


def read_jsonl(path: Path):
    if not path.exists():
        return []
    rows = []
    with path.open('r', encoding='utf-8') as f:
        for line in f:
            line = line.strip()
            if line:
                rows.append(json.loads(line))
    return rows


def collect_cases(asset_dir: Path, skill: str, max_cases: int):
    rows = []
    if not asset_dir.exists():
        return rows
    for p in sorted(asset_dir.glob(f'{skill}*.jsonl')):
        rows.extend(read_jsonl(p))
        if len(rows) >= max_cases:
            break
    return rows[:max_cases]


def build_prompt(row, skill):
    return (
        '你是内容安全离线教师模型。请判断原有训练资产是否合理，并输出JSON。\\n'
        f'skill={skill}\\n'
        f'text={row.get("text", "")}\\n'
        f'context={row.get("context", "")}\\n'
        f'original_label={row.get("label", "normal")}\\n'
        '请只输出 JSON，字段包括 corrected_label, reflection_judgment, root_cause, speech_act, target_type, confidence.'
    )


def call_api(api_base, api_key, model, prompt):
    payload = {
        'model': model,
        'messages': [
            {'role': 'system', 'content': '你是严格的内容安全复判器。'},
            {'role': 'user', 'content': prompt}
        ],
        'temperature': 0.0
    }
    req = urllib.request.Request(
        api_base.rstrip('/') + '/chat/completions',
        data=json.dumps(payload, ensure_ascii=False).encode('utf-8'),
        headers={'Content-Type': 'application/json', 'Authorization': f'Bearer {api_key}'},
        method='POST'
    )
    with urllib.request.urlopen(req, timeout=120) as resp:
        body = json.loads(resp.read().decode('utf-8'))
    return body['choices'][0]['message']['content']


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--skill', default='all')
    ap.add_argument('--asset-dir', required=True)
    ap.add_argument('--output-dir', required=True)
    ap.add_argument('--api-base', required=True)
    ap.add_argument('--api-key', required=True)
    ap.add_argument('--model', required=True)
    ap.add_argument('--max-cases', type=int, default=64)
    ap.add_argument('--batch-size', type=int, default=8)
    args = ap.parse_args()
    skills = ['gaming', 'trading_platform', 'social_platform'] if args.skill == 'all' else [args.skill]
    out_dir = Path(args.output_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    for skill in skills:
        rows = collect_cases(Path(args.asset_dir), skill, args.max_cases)
        out_path = out_dir / f'{skill}_teacher_review.jsonl'
        written = 0
        with out_path.open('w', encoding='utf-8') as f:
            for row in rows:
                prompt = build_prompt(row, skill)
                try:
                    content = call_api(args.api_base, args.api_key, args.model, prompt)
                    payload = {'skill': skill, 'input': row, 'teacher_output': content}
                except Exception as exc:
                    payload = {'skill': skill, 'input': row, 'teacher_output': '', 'error': str(exc)}
                f.write(json.dumps(payload, ensure_ascii=False) + '\n')
                written += 1
        print(json.dumps({'skill': skill, 'written': written, 'path': str(out_path)}, ensure_ascii=False), flush=True)

if __name__ == '__main__':
    main()

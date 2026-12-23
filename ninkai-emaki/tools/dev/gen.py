#!/usr/bin/env python3
"""言語/サウンド定義の断片を統合し、mods.toml を展開する（Gradle の mergeFragments と同じ処理の高速版）。

usage: gen.py <project root> <output resources dir>
"""
import json, os, re, sys

root, out = sys.argv[1], sys.argv[2]


def merge(d):
    merged, origin = {}, {}
    for name in sorted(os.listdir(d)):
        if not name.endswith('.json'):
            continue
        with open(os.path.join(d, name), encoding='utf-8') as f:
            try:
                data = json.load(f)
            except json.JSONDecodeError as e:
                sys.exit(f'[gen] JSON構文エラー {d}/{name}: {e}')
        for k, v in data.items():
            if k in merged:
                sys.exit(f'[gen] 重複キー {k!r}: {origin[k]} と {name}')
            merged[k], origin[k] = v, name
    return dict(sorted(merged.items()))


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    if os.path.exists(path):
        with open(path, encoding='utf-8') as f:
            if f.read() == text:
                return
    with open(path, 'w', encoding='utf-8') as f:
        f.write(text)


lang = os.path.join(root, 'src/main/lang')
for loc in sorted(os.listdir(lang)):
    d = os.path.join(lang, loc)
    if os.path.isdir(d):
        write(f'{out}/assets/ninkai/lang/{loc}.json', json.dumps(merge(d), ensure_ascii=False, indent=1))
write(f'{out}/assets/ninkai/sounds.json', json.dumps(merge(os.path.join(root, 'src/main/sounds')), ensure_ascii=False, indent=1))

props = {}
with open(os.path.join(root, 'gradle.properties'), encoding='utf-8') as f:
    for line in f:
        if '=' in line and not line.startswith('#'):
            k, v = line.rstrip('\n').split('=', 1)
            props[k] = v
with open(os.path.join(root, 'src/main/templates/META-INF/neoforge.mods.toml'), encoding='utf-8') as f:
    text = re.sub(r'\$\{(\w+)\}', lambda m: props[m.group(1)], f.read())
write(f'{out}/META-INF/neoforge.mods.toml', text)

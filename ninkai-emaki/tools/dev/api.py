#!/usr/bin/env python3
"""クラスの公開メソッドと説明を一覧する: api.py Hit JutsuZone FxDraw …（ソースを開かずに使い方を調べる）"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2] / 'src'


def show(path):
    print(f'\n== {path.relative_to(ROOT.parent)}')
    doc, inside = [], False
    for line in path.read_text(encoding='utf-8').splitlines():
        s = line.strip()
        if s.startswith('/**'):
            doc, inside = [], not s.endswith('*/')
            t = s[3:].removesuffix('*/').strip()
            if t:
                doc.append(t)
        elif inside:
            inside = not s.endswith('*/')
            t = s.lstrip('*').removesuffix('*/').strip()
            if t and t != '/':
                doc.append(t)
        elif re.match(r'(public|protected)\b', s) or re.match(r'(static|default|void|[A-Z]\w*(<.*>)?) .*\(.*\)( \{|;)', s) and 'interface' in path.read_text(encoding='utf-8')[:3000]:
            sig = re.sub(r'\s*(\{.*|=.*|;)$', '', s)
            sig = re.sub(r'^(public|protected) ', '', sig)
            pad = '' if re.search(r'\b(class|interface|enum|record)\b', sig) else '  '
            print(f'{pad}{sig}' + (f'   // {" ".join(re.sub(r"[{]@(?:link|code) ([^}]*)[}]", r"\1", d) for d in doc)[:260]}' if doc else ''))
            doc = []
        elif s and not s.startswith(('@', '//')):
            doc = []


for name in sys.argv[1:]:
    hits = sorted(ROOT.rglob(name + '.java'))
    if not hits:
        print(f'見つからない: {name}')
    for h in hits:
        show(h)

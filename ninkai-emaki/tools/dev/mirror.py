#!/usr/bin/env python3
"""rsync -a --delete 相当の差分ミラー。usage: mirror.py <src> <dst> [保護する相対パス...]"""
import os, shutil, sys

src, dst, keep = sys.argv[1], sys.argv[2], set(sys.argv[3:])


def protected(rel):
    return any(rel == k or rel.startswith(k + '/') for k in keep)


seen = set()
for base, _, files in os.walk(src):
    for name in files:
        s = os.path.join(base, name)
        rel = os.path.relpath(s, src)
        seen.add(rel)
        d = os.path.join(dst, rel)
        st = os.stat(s)
        if os.path.exists(d):
            dt = os.stat(d)
            if dt.st_size == st.st_size and int(dt.st_mtime) == int(st.st_mtime):
                continue
        os.makedirs(os.path.dirname(d), exist_ok=True)
        shutil.copy2(s, d)
for base, _, files in os.walk(dst):
    for name in files:
        d = os.path.join(base, name)
        rel = os.path.relpath(d, dst)
        if rel not in seen and not protected(rel):
            os.remove(d)

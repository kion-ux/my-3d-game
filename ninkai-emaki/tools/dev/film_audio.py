#!/usr/bin/env python3
"""撮影中に鳴った音の記録から、映像と同じ長さの音声を組み立てる。

  film_audio.py 撮影の出力先 名前 秒数 出力.wav

SoundTrack が書いた <名前>.sounds.tsv（鳴った音）/.listener.tsv（聞き手の向き）/.loops.tsv（鳴り続けた音）と、
書き出された ogg を使う。距離による減衰・左右の振り分け・高さの変化はゲームと同じ決まりで計算する。
"""
import functools
import subprocess
import sys

import numpy as np

SR = 48000


@functools.lru_cache(None)
def ogg(path):
    raw = subprocess.run(['ffmpeg', '-v', 'error', '-i', path, '-f', 'f32le', '-ac', '2', '-ar', str(SR), '-'], capture_output=True, check=True).stdout
    return np.frombuffer(raw, '<f4').reshape(-1, 2)


def rows(path):
    try:
        return [l.rstrip('\n').split('\t') for l in open(path, encoding='utf-8') if l.strip()]
    except FileNotFoundError:
        return []


def place(ear, xyz, rng, spread=.62):
    """減衰と左右の強さ。ear=[x,y,z,左向き]"""
    d = np.asarray(xyz) - ear[:3]
    dist = float(np.linalg.norm(d))
    if rng <= 0:
        return 1.0, 1.0
    g = max(0.0, 1 - dist / rng) ** .75
    p = float(np.dot(d, ear[3:6])) / dist * min(1, dist / 2) * spread if dist > 1e-3 else 0.0
    a = (1 - p) * np.pi / 4  # p>0 が左
    return g * np.cos(a) * 1.414, g * np.sin(a) * 1.414


def mix(folder, name, sec, vanilla=.55):
    n = int(sec * SR)
    out = np.zeros((n, 2), np.float64)
    ear = np.array([[float(v) for v in r] for r in rows(f'{folder}/{name}.listener.tsv')])
    at = lambda t: ear[min(len(ear) - 1, int(np.searchsorted(ear[:, 0], t)))][1:]
    looped, seen = {}, []
    for r in rows(f'{folder}/{name}.sounds.tsv'):
        t, sid, path, vol, pitch, rng = float(r[0]), r[1], r[2], float(r[3]), float(r[4]), float(r[5])
        xyz, rel, kind = [float(v) for v in r[6:9]], r[9] == 'true', r[11] if len(r) > 11 else 'once'
        if path == '-' or t >= sec:
            continue
        seen.append((t, sid))
        src = f'{folder}/sounds/{path}'
        g0 = 1.0 if sid.startswith('ninkai:') else vanilla
        if kind.startswith('loop'):
            looped[kind[4:]] = (src, rng, g0)
            continue
        x = ogg(src)
        pitch = min(2, max(.5, pitch))
        m = int(len(x) / pitch)
        if m < 2:
            continue
        q = np.arange(m) * pitch
        y = np.stack([np.interp(q, np.arange(len(x)), x[:, c]) for c in (0, 1)], 1)
        l, rr = (1, 1) if rel else place(at(t), xyz, rng)
        i = int(t * SR)
        e = min(n, i + m)
        out[i:e] += y[:e - i] * min(1, vol) * g0 * np.array([l, rr])
    track = {}
    for r in rows(f'{folder}/{name}.loops.tsv'):
        track.setdefault(r[1], []).append([float(r[0])] + [float(v) for v in r[2:7]])
    for k, v in track.items():
        if k not in looped:
            continue
        src, rng, g0 = looped[k]
        v = np.array(v)
        x = ogg(src)
        i, e = int(v[0, 0] * SR), min(n, int(v[-1, 0] * SR) + 1)
        if e - i < 64:
            continue
        t = np.arange(i, e) / SR
        gains = np.array([place(at(w[0]), w[3:6], rng) for w in v]) * np.minimum(1, v[:, 1:2]) * g0
        ph = np.cumsum(np.interp(t, v[:, 0], np.clip(v[:, 2], .5, 2))) % len(x)
        for c in (0, 1):
            out[i:e, c] += np.interp(ph, np.arange(len(x)), x[:, c]) * np.interp(t, v[:, 0], gains[:, c])
    return out, seen


def save(path, x):
    x = np.clip(x, -1, 1).astype('<f4')
    subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 'f32le', '-ac', '2', '-ar', str(SR), '-i', '-', '-c:a', 'pcm_s24le', path], input=x.tobytes(), check=True)


if __name__ == '__main__':
    y, heard = mix(sys.argv[1], sys.argv[2], float(sys.argv[3]))
    save(sys.argv[4], y * min(1, .98 / (np.abs(y).max() + 1e-9)))
    for t, s in heard:
        print(f'{t:7.2f}  {s}')
    print(f'最大 {np.abs(y).max():.2f}  実効 {20 * np.log10(np.sqrt((y ** 2).mean()) + 1e-9):.1f} dB')

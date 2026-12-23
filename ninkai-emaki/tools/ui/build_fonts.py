#!/usr/bin/env python3
"""同梱フォントを作る（OFL フォントの部分集合化と、筆文字の肉付け）。

usage: build_fonts.py <元のTTFを置いたフォルダ>      (pip install fonttools pyclipper)
  必要: YujiBoku.ttf(筆) ReggaeOne.ttf(筆の欧文) KaiseiTokumin.ttf(明朝 ExtraBold)。入手元は docs/CREDITS.md。
  出力: assets/ninkai/font/fude.ttf  … 佑字 朴 を太らせた大筆。術名・里名
        assets/ninkai/font/fude_latin.ttf … 術名の英数字（和文の筆と太さを合わせる）
        assets/ninkai/font/midashi.ttf … 解星 特ミン。見出し・数字
JIS第1・第2水準＋かな＋ラテン文字に絞る。画面では JSON (fude.json など) を通して読む。
"""
import glob, os, sys
from fontTools import subset
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, '../..'))
OUT = os.path.join(ROOT, 'src/main/resources/assets/ninkai/font')


def charset():
    s = set(range(0x20, 0x7F)) | set(range(0xA0, 0x180)) | set(range(0x3000, 0x3100))
    s |= {ord(c) for c in '–—‘’“”…‥•※→←↑↓○●◎□■△▲▽▼☆★♪×÷±∞≪≫〈〉《》「」『』【】〔〕！？（）［］｛｝，．：；／＼～ー・％＆＋－＝＜＞＊＃＠'}
    s |= {ord(c) for c in '０１２３４５６７８９ＡＢＣＤＥＦＧＨＩＪＫＬＭＮＯＰＱＲＳＴＵＶＷＸＹＺ'}
    for hi in range(0x30, 0x75):                      # JIS X 0208 漢字 16〜84区
        for lo in range(0x21, 0x7F):
            try:
                s.add(ord(bytes([hi | 0x80, lo | 0x80]).decode('euc_jp')))
            except UnicodeDecodeError:
                pass
    # 水準外でも、設計書や言語ファイルで使っている字は必ず入れる
    for pat in ('docs/*.md', 'tools/data/*.json', 'src/main/lang/*/*.json'):
        for f in glob.glob(os.path.join(ROOT, pat)):
            with open(f, encoding='utf-8') as fp:
                s |= {ord(c) for c in fp.read() if ord(c) > 0x20}
    return s


def flatten(g, glyf, step=9):
    """二次ベジェの輪郭を折れ線にする"""
    coords, ends, flags = g.getCoordinates(glyf)
    out, st = [], 0
    for e in ends:
        pts = [(coords[i], flags[i] & 1) for i in range(st, e + 1)]
        st = e + 1
        full = []
        for i, (p, on) in enumerate(pts):              # 省略された中点を補う
            full.append((p, on))
            q, on2 = pts[(i + 1) % len(pts)]
            if not on and not on2:
                full.append((((p[0] + q[0]) / 2, (p[1] + q[1]) / 2), 1))
        k = next(i for i, (_, on) in enumerate(full) if on)
        full = full[k:] + full[:k] + [full[k]]
        poly, i = [full[0][0]], 1
        while i < len(full):
            p, on = full[i]
            if on:
                poly.append(p)
                i += 1
            else:
                a, c = poly[-1], full[i + 1][0]
                n = max(2, min(8, int((abs(a[0] - c[0]) + abs(a[1] - c[1])) / step)))
                for j in range(1, n + 1):
                    t = j / n
                    poly.append(((1 - t) ** 2 * a[0] + 2 * t * (1 - t) * p[0] + t * t * c[0],
                                 (1 - t) ** 2 * a[1] + 2 * t * (1 - t) * p[1] + t * t * c[1]))
                i += 2
        out.append(poly)
    return out


def embolden(font, strength):
    """輪郭を外へ広げて「墨をたっぷり含んだ太筆」にする。画数の多い字ほど控えめにして潰れを防ぐ。"""
    import pyclipper
    glyf = font['glyf']
    for name in font.getGlyphOrder():
        g = glyf[name]
        if g.numberOfContours <= 0:
            continue
        polys = pyclipper.SimplifyPolygons([[(int(x * 16), int(y * 16)) for x, y in c] for c in flatten(g, glyf) if len(c) > 2],
                                           pyclipper.PFT_NONZERO)
        area = abs(sum(pyclipper.Area(c) for c in polys)) / 256
        # 墨の占める割合が高い字（画数が多い字）は控えめに
        k = strength * max(0.45, min(1.0, 1.55 - area / 330000))
        co = pyclipper.PyclipperOffset(2.0, 6.0)
        co.AddPaths(polys, pyclipper.JT_ROUND, pyclipper.ET_CLOSEDPOLYGON)
        new = pyclipper.CleanPolygons(co.Execute(k * 16), 26.0)
        pen = TTGlyphPen(None)
        for c in new:
            if len(c) < 3 or abs(pyclipper.Area(c)) < 256 * 60:
                continue
            c = [(round(x / 16), round(y / 16)) for x, y in c][::-1]   # TrueType は外側が時計回り
            pen.moveTo(c[0])
            for p in c[1:]:
                pen.lineTo(p)
            pen.closePath()
        ng = pen.glyph()
        ng.recalcBounds(glyf)
        glyf[name] = ng


def build(src, dst, family, bold, only=None):
    font = TTFont(src)
    order = font.getGlyphOrder()
    chars = only or charset()
    have = set(font.getBestCmap())
    opt = subset.Options()
    opt.layout_features = []
    opt.hinting = False
    opt.glyph_names = False
    opt.notdef_outline = True
    opt.name_IDs = [0, 1, 2, 4, 5, 6, 13, 14]
    opt.drop_tables += ['BASE', 'GSUB', 'GPOS', 'GDEF', 'vhea', 'vmtx', 'gasp']
    s = subset.Subsetter(opt)
    s.populate(unicodes=chars & have)
    font.glyphOrder = order
    s.subset(font)
    if bold:
        embolden(font, bold)
    for n in font['name'].names:                        # 改変版と分かる名前にする（OFL の作法）
        if n.nameID in (1, 4):
            n.string = family
        elif n.nameID == 6:
            n.string = family.replace(' ', '')
    font.save(dst)
    cm = set(TTFont(dst).getBestCmap())
    jp = {c for c in chars if c > 0x3000}
    print(f'{os.path.basename(dst)}: {len(cm)}字 {os.path.getsize(dst) / 1e6:.2f}MB 不足: {"".join(chr(c) for c in sorted(jp - cm))}')


if __name__ == '__main__':
    d = sys.argv[1]
    os.makedirs(OUT, exist_ok=True)
    build(os.path.join(d, 'YujiBoku.ttf'), os.path.join(OUT, 'fude.ttf'), 'Ninkai Fude', 13)
    latin = set(range(0x20, 0x7F)) | set(range(0xA0, 0x180)) | {0x2013, 0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2026, 0xD7}
    build(os.path.join(d, 'ReggaeOne.ttf'), os.path.join(OUT, 'fude_latin.ttf'), 'Ninkai Fude Latin', 0, latin)
    build(os.path.join(d, 'KaiseiTokumin.ttf'), os.path.join(OUT, 'midashi.ttf'), 'Ninkai Midashi', 0)

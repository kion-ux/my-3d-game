"""最小のNBT読み書き(gzip)。型はPythonの型と小さな包みで表す。"""
import gzip
import io
import struct


class Byte(int): pass
class Short(int): pass
class Long(int): pass
class Double(float): pass
class Float(float): pass


class IntArray(list): pass
class ByteArray(bytes): pass
class LongArray(list): pass


def _tid(v):
    if isinstance(v, bool) or isinstance(v, Byte): return 1
    if isinstance(v, Short): return 2
    if isinstance(v, Long): return 4
    if isinstance(v, Float): return 5
    if isinstance(v, int): return 3
    if isinstance(v, float): return 6
    if isinstance(v, (ByteArray, bytes)): return 7
    if isinstance(v, str): return 8
    if isinstance(v, IntArray): return 11
    if isinstance(v, LongArray): return 12
    if isinstance(v, (list, tuple)): return 9
    if isinstance(v, dict): return 10
    raise TypeError(type(v))


def _str(o, s):
    b = s.encode("utf-8")
    o.write(struct.pack(">H", len(b)) + b)


def _w(o, v, t):
    if t == 1: o.write(struct.pack(">b", int(v)))
    elif t == 2: o.write(struct.pack(">h", v))
    elif t == 3: o.write(struct.pack(">i", v))
    elif t == 4: o.write(struct.pack(">q", v))
    elif t == 5: o.write(struct.pack(">f", v))
    elif t == 6: o.write(struct.pack(">d", v))
    elif t == 7: o.write(struct.pack(">i", len(v)) + bytes(v))
    elif t == 8: _str(o, v)
    elif t == 9:
        e = _tid(v[0]) if len(v) else 0
        o.write(struct.pack(">bi", e, len(v)))
        for x in v: _w(o, x, e)
    elif t == 10:
        for k, x in v.items():
            if x is None: continue
            e = _tid(x)
            o.write(struct.pack(">b", e)); _str(o, k); _w(o, x, e)
        o.write(b"\0")
    elif t == 11: o.write(struct.pack(f">i{len(v)}i", len(v), *v))
    elif t == 12: o.write(struct.pack(f">i{len(v)}q", len(v), *v))


def dump(path, root):
    o = io.BytesIO()
    o.write(b"\x0a"); _str(o, ""); _w(o, root, 10)
    with open(path, "wb") as f, gzip.GzipFile(filename="", mode="wb", fileobj=f, mtime=0) as g:   # mtime固定=同じ設計図なら同じファイル
        g.write(o.getvalue())


def load(path):
    raw = open(path, "rb").read()
    if raw[:2] == b"\x1f\x8b": raw = gzip.decompress(raw)
    b = io.BytesIO(raw)

    def rd(f):
        s = struct.calcsize(f)
        return struct.unpack(f, b.read(s))

    def st(): return b.read(rd(">H")[0]).decode("utf-8")

    def r(t):
        if t == 1: return Byte(rd(">b")[0])
        if t == 2: return Short(rd(">h")[0])
        if t == 3: return rd(">i")[0]
        if t == 4: return Long(rd(">q")[0])
        if t == 5: return Float(rd(">f")[0])
        if t == 6: return rd(">d")[0]
        if t == 7: return ByteArray(b.read(rd(">i")[0]))
        if t == 8: return st()
        if t == 9:
            e, n = rd(">bi")
            return [r(e) for _ in range(n)]
        if t == 10:
            d = {}
            while True:
                e = rd(">b")[0]
                if e == 0: return d
                k = st(); d[k] = r(e)
        if t == 11: n = rd(">i")[0]; return IntArray(rd(f">{n}i"))
        if t == 12: n = rd(">i")[0]; return LongArray(rd(f">{n}q"))
        raise ValueError(t)

    t = rd(">b")[0]; st()
    return r(t)

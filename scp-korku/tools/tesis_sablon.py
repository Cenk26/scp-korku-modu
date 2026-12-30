"""Tesis Atölyesi'nde kaydedilen tesis şablonlarını moda aktarır.

Kullanıcı atölyede structure block'larla SAVE eder (scpkorku:tesis/muhafaza ve scpkorku:tesis/yuzey); bu betik
şablonları dünyanın generated klasöründen alır, dış havayı ayıklar ve src/main/resources/data/scpkorku/structures/tesis
altına yazar. Dış hava = şablonun yan yüzlerinden hava boyunca ulaşılan bloklar; silinince orada arazi kalır (yer altında
tesisin çevresi oyulmaz). Yüzey şablonunda yalnız zeminin (y=8) altındaki dış hava silinir; üstündeki hava bahçeyi açar.

Kullanım (scp-korku klasöründe):  py -3 tools/tesis_sablon.py
"""
import collections
import gzip
import os
import struct
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, '..', 'run', 'saves', 'tesis-atolyesi', 'generated', 'scpkorku', 'structures', 'tesis')
DST = os.path.join(HERE, '..', 'src', 'main', 'resources', 'data', 'scpkorku', 'structures', 'tesis')
# şablon adı -> zemin yüksekliği (bunun altındaki dış hava silinir; None: hepsi)
TEMPLATES = {'muhafaza': None, 'yuzey': 8}


def read(d):
    i = [0]
    def u(f, n): v = struct.unpack_from('>' + f, d, i[0]); i[0] += n; return v[0]
    def s(): n = u('H', 2); v = d[i[0]:i[0] + n]; i[0] += n; return v
    def p(t):
        if t == 1: return u('b', 1)
        if t == 2: return u('h', 2)
        if t == 3: return u('i', 4)
        if t == 4: return u('q', 8)
        if t == 5: return u('f', 4)
        if t == 6: return u('d', 8)
        if t == 7: n = u('i', 4); v = d[i[0]:i[0] + n]; i[0] += n; return v
        if t == 8: return s()
        if t == 9: et = u('b', 1); n = u('i', 4); return (et, [p(et) for _ in range(n)])
        if t == 10:
            o = []
            while True:
                tt = u('b', 1)
                if tt == 0: return o
                o.append([tt, s(), p(tt)])
        if t == 11: n = u('i', 4); return [u('i', 4) for _ in range(n)]
        if t == 12: n = u('i', 4); return [u('q', 8) for _ in range(n)]
    t = u('b', 1); name = s(); return t, name, p(t)
def write(t, name, v):
    out = []
    def w(f, x): out.append(struct.pack('>' + f, x))
    def s(b): w('H', len(b)); out.append(b)
    def p(t, v):
        if t == 1: w('b', v)
        elif t == 2: w('h', v)
        elif t == 3: w('i', v)
        elif t == 4: w('q', v)
        elif t == 5: w('f', v)
        elif t == 6: w('d', v)
        elif t == 7: w('i', len(v)); out.append(v)
        elif t == 8: s(v)
        elif t == 9:
            et, items = v; w('b', et); w('i', len(items))
            for x in items: p(et, x)
        elif t == 10:
            for tt, k, x in v: w('b', tt); s(k); p(tt, x)
            w('b', 0)
        elif t == 11: w('i', len(v)); [w('i', x) for x in v]
        elif t == 12: w('i', len(v)); [w('q', x) for x in v]
    w('b', t); s(name); p(t, v); return b''.join(out)


def strip(src, dst, ground):
    t, name, root = read(gzip.open(src).read())
    get = lambda c, k: next(e for e in c if e[1] == k)
    sx, sy, sz = get(root, b'size')[2][1]
    palette = get(root, b'palette')[2][1]
    blocks = get(root, b'blocks')[2][1]
    air = {i for i, p in enumerate(palette) if get(p, b'Name')[2] in (b'minecraft:air', b'minecraft:cave_air')}
    cell = {tuple(get(b, b'pos')[2][1]): i for i, b in enumerate(blocks)}
    ok = lambda p: p in cell and get(blocks[cell[p]], b'state')[2] in air and (ground is None or p[1] < ground)
    seen = {p for p in cell if (p[0] in (0, sx - 1) or p[2] in (0, sz - 1)) and ok(p)}
    q = collections.deque(seen)
    while q:
        x, y, z = q.popleft()
        for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            n = (x + d[0], y + d[1], z + d[2])
            if n not in seen and ok(n):
                seen.add(n)
                q.append(n)
    drop = {cell[p] for p in seen}
    get(root, b'blocks')[2] = (10, [b for i, b in enumerate(blocks) if i not in drop])
    gzip.open(dst, 'wb').write(write(t, name, root))
    print(f'{os.path.basename(src)}: {len(blocks)} blok, {len(drop)} dış hava silindi')


if __name__ == '__main__':
    os.makedirs(DST, exist_ok=True)
    for n, g in TEMPLATES.items():
        src = os.path.join(SRC, n + '.nbt')
        if not os.path.exists(src):
            sys.exit(f'yok: {src} (atölyede structure block ile SAVE edildi mi?)')
        strip(src, os.path.join(DST, n + '.nbt'), g)

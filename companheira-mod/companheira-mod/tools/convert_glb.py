#!/usr/bin/env python3
"""Converte tools/model.glb -> companion.bin (malha) + companion.png (textura).
Uso: python3 tools/convert_glb.py   (rode na raiz do projeto)"""
import struct, json, io, sys
try:
    from PIL import Image
except ImportError:
    Image = None

glb = open('tools/model.glb', 'rb').read()
cl, _ = struct.unpack('<II', glb[12:20])
j = json.loads(glb[20:20 + cl])
off = 20 + cl
bl, _ = struct.unpack('<II', glb[off:off + 8])
bin_ = glb[off + 8: off + 8 + bl]

def read(acc_i):
    a = j['accessors'][acc_i]; bv = j['bufferViews'][a['bufferView']]
    n = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4}[a['type']]
    fmt = {5126: 'f', 5125: 'I', 5123: 'H', 5121: 'B'}[a['componentType']]
    size = struct.calcsize('<' + fmt) * n
    stride = bv.get('byteStride', size)
    base = bv.get('byteOffset', 0) + a.get('byteOffset', 0)
    return [struct.unpack_from('<' + fmt * n, bin_, base + i * stride) for i in range(a['count'])]

prim = j['meshes'][0]['primitives'][0]
at = prim['attributes']
pos = read(at['POSITION']); uv = read(at['TEXCOORD_0'])
idx = [i[0] for i in read(prim['indices'])]
nrm = read(at['NORMAL']) if 'NORMAL' in at else None
if nrm is None:
    acc = [[0.0, 0.0, 0.0] for _ in pos]
    for t in range(0, len(idx), 3):
        a, b, c = idx[t:t + 3]
        u = [pos[b][k] - pos[a][k] for k in range(3)]; v = [pos[c][k] - pos[a][k] for k in range(3)]
        n = [u[1]*v[2]-u[2]*v[1], u[2]*v[0]-u[0]*v[2], u[0]*v[1]-u[1]*v[0]]
        for i in (a, b, c):
            for k in range(3): acc[i][k] += n[k]
    nrm = []
    for n in acc:
        l = (n[0]**2 + n[1]**2 + n[2]**2) ** .5 or 1
        nrm.append((n[0]/l, n[1]/l, n[2]/l))

# centraliza X/Z e apoia os pés em Y=0
mn = [min(p[k] for p in pos) for k in range(3)]; mx = [max(p[k] for p in pos) for k in range(3)]
cx, cz = (mn[0] + mx[0]) / 2, (mn[2] + mx[2]) / 2
pos = [(p[0]-cx, p[1]-mn[1], p[2]-cz) for p in pos]

out = bytearray(struct.pack('<II', len(pos), len(idx)))
for p in pos: out += struct.pack('<3f', *p)
for n in nrm: out += struct.pack('<3f', *n)
for t in uv: out += struct.pack('<2f', *t)
out += struct.pack('<%dI' % len(idx), *idx)
open('src/main/resources/assets/companheira/models/companion.bin', 'wb').write(out)

img = j['images'][0]; bv = j['bufferViews'][img['bufferView']]
data = bin_[bv.get('byteOffset', 0): bv.get('byteOffset', 0) + bv['byteLength']]
dst = 'src/main/resources/assets/companheira/textures/entity/companion.png'
if data[:8] == b'\x89PNG\r\n\x1a\n':
    open(dst, 'wb').write(data)
elif Image:
    Image.open(io.BytesIO(data)).convert('RGBA').save(dst)
else:
    sys.exit('Textura não é PNG e Pillow não está instalado (pip install pillow)')
print('ok: %d vértices, %d triângulos, altura do modelo %.3f' % (len(pos), len(idx)//3, mx[1]-mn[1]))

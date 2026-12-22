#!/usr/bin/env python3
"""Models and renders portraits of invented people for this game.

The head is the CC0 base mesh of the MakeHuman project with its CC0 shape targets, mixed by the recipes in portraits.json. Skin, eyes, hair, uniform,
badge, light and background are made in this file. No photo, no scan and no picture of a real or known person is used.

Usage: python3 tools/art/render_portraits.py <mpfb2 checkout> <recipe id> out.png [--draft]     (needs the Python module bpy, tested with 5.3.1)
"""
import gzip, json, math, os, random, sys
import warnings; warnings.filterwarnings('ignore')
import bpy
import numpy as np
from mathutils import Vector
from mathutils.bvhtree import BVHTree

DATA = os.path.join(sys.argv[1], 'src/mpfb/data')
RECIPES = {r['id']: r for r in json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'portraits.json'), encoding='utf-8'))['people']}
ID, OUT, DRAFT = sys.argv[2], sys.argv[3], '--draft' in sys.argv
R = RECIPES[ID]
rnd = random.Random(R.get('seed', ID)); npr = np.random.default_rng(abs(hash(str(R.get('seed', 1)))) % 2**31 if False else int(R.get('seed', 1)))

# ---- shape -----------------------------------------------------------------------------------------------------------

def load_base():
    v, uv, faces, group = [], [], [], None
    for l in open(DATA + '/3dobjs/base.obj'):
        if l.startswith('v '): v.append([float(x) for x in l.split()[1:4]])
        elif l.startswith('vt '): uv.append([float(x) for x in l.split()[1:3]])
        elif l.startswith('g '): group = l.split()[1]
        elif l.startswith('f '):
            c = [p.split('/') for p in l.split()[1:]]
            faces.append((group, [int(a[0]) - 1 for a in c], [int(a[1]) - 1 for a in c]))
    return np.array(v), np.array(uv), faces

def target(v, name, amount):
    path = f'{DATA}/targets/{name}.target.gz'
    if abs(amount) < 1e-4: return
    for l in gzip.open(path, 'rt'):
        p = l.split()
        if len(p) == 4 and p[0].isdigit(): v[int(p[0])] += amount * np.array([float(x) for x in p[1:4]])

V, UV, F = load_base()
g, age = R['gender'], R['age']
old = min(1, max(0, (age - 25) / 60)); young = 1 - old
weight = R.get('weight', 0.0); muscle = R.get('muscle', 0.2)
for a, wa in (('young', young), ('old', old)):
    for race, wr in R['origin'].items(): target(V, f'macrodetails/{race}-{g}-{a}', wa * wr)
    wm = {'averagemuscle': 1 - abs(muscle), 'maxmuscle' if muscle > 0 else 'minmuscle': abs(muscle)}
    ww = {'averageweight': 1 - abs(weight), 'maxweight' if weight > 0 else 'minweight': abs(weight)}
    for m, x in wm.items():
        for w, y in ww.items(): target(V, f'macrodetails/universal-{g}-{a}-{m}-{w}', wa * x * y)
def shape(name, amount):
    """One feature between -1 and 1. The pairs are called decr/incr, down/up, in/out and so on in the data."""
    folder = name.split('/')[0]; files = [f[:-10] for f in os.listdir(f'{DATA}/targets/{folder}')]
    for prefix in ([''] if name.split('/')[1] + '-' in ''.join(f + '-' for f in files if f.startswith(name.split('/')[1])) else ['l-', 'r-']):
        stem = prefix + name.split('/')[1]
        for low, high in (('decr', 'incr'), ('down', 'up'), ('in', 'out'), ('concave', 'convex'), ('backward', 'forward'), ('compress', 'uncompress')):
            if f'{stem}-{high}' in files: target(V, f'{folder}/{stem}-{high if amount > 0 else low}', abs(amount)); break
        else:
            if stem in files: target(V, f'{folder}/{stem}', amount)
            elif prefix != '': raise SystemExit(f'unknown feature {name}')
for name, amount in {'mouth/mouth-angles': .45, 'eyebrows/eyebrows-angle': -.35, 'eyes/eye-height2': .25, **R.get('features', {})}.items(): shape(name, amount)
# Everybody is a little uneven.
V[:, 0] += 0.012 * np.sin(V[:, 1] * 1.7 + R.get('seed', 1)) * (V[:, 1] > 6.2)

P = np.stack([V[:, 0], -V[:, 2], V[:, 1]], 1) * 0.1
eyes = {s: P[sorted({i for gr, f, _ in F if gr == f'helper-{s}-eye' for i in f})] for s in 'lr'}
eye_z = float((eyes['l'].mean(0)[2] + eyes['r'].mean(0)[2]) / 2); eye_y = float(eyes['l'].mean(0)[1])
body = sorted({i for gr, f, _ in F if gr == 'body' for i in f})
top = P[body, 2].max(); chin_z = eye_z - 0.105
centre = Vector((0, 0.0 + float(P[[i for i in body if P[i, 2] > eye_z - .02], 1].mean()), eye_z + 0.02))

# ---- scene and materials ---------------------------------------------------------------------------------------------

bpy.ops.wm.read_factory_settings(use_empty=True)
S = bpy.context.scene
S.render.engine = 'CYCLES'; S.cycles.device = 'CPU'
S.world = bpy.data.worlds.new('w'); S.world.use_nodes = True
S.world.node_tree.nodes['Background'].inputs[0].default_value = (.02, .028, .045, 1); S.world.node_tree.nodes['Background'].inputs[1].default_value = .5

def mat(name): m = bpy.data.materials.new(name); m.use_nodes = True; return m, m.node_tree.nodes, m.node_tree.links, m.node_tree.nodes['Principled BSDF']
def plain(name, color, rough=.6, metal=0., bump=0., scale=900., emit=0., coat=0., sheen=0.):
    m, n, l, b = mat(name)
    b.inputs['Base Color'].default_value = (*color, 1); b.inputs['Roughness'].default_value = rough; b.inputs['Metallic'].default_value = metal; b.inputs['Coat Weight'].default_value = coat; b.inputs['Sheen Weight'].default_value = sheen
    if emit: b.inputs['Emission Color'].default_value = (*color, 1); b.inputs['Emission Strength'].default_value = emit
    if bump:
        c = n.new('ShaderNodeTexCoord'); t = n.new('ShaderNodeTexNoise'); t.inputs['Scale'].default_value = scale; t.inputs['Detail'].default_value = 4
        k = n.new('ShaderNodeBump'); k.inputs['Strength'].default_value = bump; k.inputs['Distance'].default_value = .0006
        l.new(c.outputs['Object'], t.inputs['Vector']); l.new(t.outputs[0], k.inputs['Height']); l.new(k.outputs[0], b.inputs['Normal'])
    return m

def srgb(h): return tuple(((int(h[i:i + 2], 16) / 255 + .055) / 1.055) ** 2.4 for i in (0, 2, 4))

def skin():
    m, n, l, b = mat('skin'); tone = tuple(x * f for x, f in zip(srgb(R['skin']), (.92, .84, .80)))
    uv = n.new('ShaderNodeUVMap'); co = n.new('ShaderNodeTexCoord')
    def mask(file):
        t = n.new('ShaderNodeTexImage'); t.image = bpy.data.images.load(f'{DATA}/textures/{file}'); t.image.colorspace_settings.name = 'Non-Color'; l.new(uv.outputs[0], t.inputs[0]); return t.outputs[0]
    def noise(scale, detail=6., rough=.6):
        t = n.new('ShaderNodeTexNoise'); t.inputs['Scale'].default_value = scale; t.inputs['Detail'].default_value = detail; t.inputs['Roughness'].default_value = rough; l.new(co.outputs['Object'], t.inputs['Vector']); return t.outputs[0]
    def ramp(x, a, b_, lo=0., hi=1.):
        r = n.new('ShaderNodeMapRange'); r.inputs[1].default_value = a; r.inputs[2].default_value = b_; r.inputs[3].default_value = lo; r.inputs[4].default_value = hi; l.new(x, r.inputs[0]); return r.outputs[0]
    def mix(a, color, fac, mode='MIX'):
        x = n.new('ShaderNodeMix'); x.data_type = 'RGBA'; x.blend_type = mode
        if hasattr(a, 'is_output'): l.new(a, x.inputs[6])
        else: x.inputs[6].default_value = (*a, 1)
        if hasattr(color, 'is_output'): l.new(color, x.inputs[7])
        else: x.inputs[7].default_value = (*color, 1)
        if hasattr(fac, 'is_output'): l.new(fac, x.inputs[0])
        else: x.inputs[0].default_value = fac
        return x.outputs[2]
    red = n.new('ShaderNodeVertexColor'); red.layer_name = 'flush'
    sep = n.new('ShaderNodeSeparateColor'); l.new(red.outputs[0], sep.inputs[0])
    dark = tuple(c * .62 for c in tone); warm = (min(1, tone[0] * 1.02), tone[1] * .66, tone[2] * .60)
    c = mix(tone, dark, ramp(noise(26), .42, .85, 0, .34))
    c = mix(c, warm, ramp(noise(75), .45, .8, 0, .30))
    c = mix(c, warm, sep.outputs[0])                                   # cheeks, nose, ears
    c = mix(c, tuple(x * .50 for x in tone), sep.outputs[1])           # shadow of a beard, rings under the eyes
    c = mix(c, tuple(x * .42 for x in tone), ramp(noise(330, 2), .70, .78, 0, .45 if age > 38 or R.get('freckles') else .18))
    sc = n.new('ShaderNodeVertexColor'); sc.layer_name = 'scalp'; ss = n.new('ShaderNodeSeparateColor'); l.new(sc.outputs[0], ss.inputs[0])
    c = mix(c, tuple(x * .45 for x in srgb(R['hair']['color'])) if R['hair'].get('grey', 0) < .6 else (.16, .15, .15), ss.outputs[0])
    lips = R.get('lips'); lipc = srgb(lips) if lips else (tone[0] * .80, tone[1] * .42, tone[2] * .42)
    c = mix(c, lipc, ramp(mask('mpfb_lips.jpg'), .25, .9, 0, .52 if g == 'male' else .66))
    l.new(c, b.inputs['Base Color'])
    b.inputs['Subsurface Weight'].default_value = .13; b.inputs['Subsurface Radius'].default_value = (1, .32, .16); b.inputs['Subsurface Scale'].default_value = .009
    l.new(ramp(noise(160), .3, .75, .36, .54), b.inputs['Roughness']); b.inputs['Specular IOR Level'].default_value = .42
    # Pores, fine lines and, with the years, deeper ones.
    add = n.new('ShaderNodeMath'); add.operation = 'ADD'
    v = n.new('ShaderNodeTexVoronoi'); v.inputs['Scale'].default_value = 950; l.new(co.outputs['Object'], v.inputs['Vector'])
    l.new(ramp(v.outputs[0], 0, .7, 0, .5), add.inputs[0]); l.new(ramp(noise(420, 8, .7), .3, .7, 0, .8), add.inputs[1])
    k = n.new('ShaderNodeBump'); k.inputs['Strength'].default_value = .50 + .35 * old; k.inputs['Distance'].default_value = .0011; l.new(add.outputs[0], k.inputs['Height'])
    mp = n.new('ShaderNodeMapping'); mp.inputs['Scale'].default_value = (22, 30, 210); l.new(co.outputs['Object'], mp.inputs[0])
    w = n.new('ShaderNodeTexNoise'); w.inputs['Scale'].default_value = 1; w.inputs['Detail'].default_value = 3; l.new(mp.outputs[0], w.inputs['Vector'])
    k2 = n.new('ShaderNodeBump'); k2.inputs['Strength'].default_value = min(.75, max(0, (age - 28) / 45)); k2.inputs['Distance'].default_value = .0022
    mu = n.new('ShaderNodeMath'); mu.operation = 'MULTIPLY'; l.new(ramp(w.outputs[0], .35, .62), mu.inputs[0]); l.new(sep.outputs[2], mu.inputs[1]); l.new(mu.outputs[0], k2.inputs['Height'])
    l.new(k.outputs[0], k2.inputs['Normal']); l.new(k2.outputs[0], b.inputs['Normal'])
    return m

def mesh(name, verts, faces, material, uvs=None, smooth=True, sub=0):
    me = bpy.data.meshes.new(name); me.from_pydata([tuple(v) for v in verts], [], faces); me.update()
    if uvs is not None:
        u = me.uv_layers.new(name='UVMap'); u.data.foreach_set('uv', np.array(uvs, dtype=np.float32).ravel())
    o = bpy.data.objects.new(name, me); S.collection.objects.link(o); me.materials.append(material)
    if smooth: me.polygons.foreach_set('use_smooth', [True] * len(me.polygons))
    if sub: x = o.modifiers.new('s', 'SUBSURF'); x.levels = 1; x.render_levels = sub
    return o

def part(name, keep, material, offset=0., sub=2):
    fs = [(f, t) for gr, f, t in F if gr in keep[0] and all(keep[1](P[i]) for i in f)]
    idx = sorted({i for f, _ in fs for i in f}); at = {i: k for k, i in enumerate(idx)}
    return mesh(name, P[idx], [[at[i] for i in f] for f, _ in fs], material, [UV[t] for _, ts in fs for t in ts], sub=sub), idx

head, idx = part('head', (('body',), lambda p: p[2] > .40 and abs(p[0]) < .30), skin(), sub=2 if DRAFT else 3)
def bump(p, c, r): return math.exp(-sum(((p[k] - c[k]) / r[k]) ** 2 for k in range(3)))
ex = abs(float(eyes['l'].mean(0)[0]))
flush = head.data.color_attributes.new('flush', 'FLOAT_COLOR', 'POINT')
nose_y = min(P[i][1] for i in idx if abs(P[i][0]) < .01 and abs(P[i][2] - (eye_z - .035)) < .02)
beard = R.get('stubble', 0.)
for k, i in enumerate(idx):
    p = P[i]; q = (abs(p[0]), p[1], p[2])
    blush = .42 * bump(q, (.045, eye_y - .005, eye_z - .037), (.022, .05, .018)) + .5 * bump(q, (0, nose_y, eye_z - .040), (.016, .022, .012)) + .5 * bump(q, (.075, centre.y, eye_z - .01), (.012, .035, .035))
    rings = (.16 + .3 * old) * bump(q, (ex, eye_y - .012, eye_z - .020), (.016, .03, .0055))
    jaw = beard * max(0., min(1., (eye_z - .052 - p[2]) / .02)) * max(0., min(1., (p[2] - chin_z + .035) / .03)) * (1 if p[1] < centre.y - .0 else 0) * (0 if bump(q, (0, nose_y + .012, eye_z - .069), (.021, .03, .0075)) > .5 else 1)
    lines = max(bump(q, (0, eye_y - .02, eye_z + .052), (.05, .06, .022)), .9 * bump(q, (ex + .026, eye_y + .01, eye_z - .003), (.012, .03, .014)))
    flush.data[k].color = (blush * R.get('flush', 1.), min(.8, rings + .62 * jaw), lines, 1)

deps = bpy.context.evaluated_depsgraph_get()
def tree(o):
    e = o.evaluated_get(bpy.context.evaluated_depsgraph_get()); m = e.to_mesh(); t = BVHTree.FromPolygons([v.co.copy() for v in m.vertices], [p.vertices[:] for p in m.polygons]); e.to_mesh_clear(); return t
bvh = tree(head)
SCALP = head.data.color_attributes.new('scalp', 'FLOAT_COLOR', 'POINT')

# ---- eyes ------------------------------------------------------------------------------------------------------------

def eye(side):
    c = eyes[side].mean(0); r = (eyes[side].max(0) - eyes[side].min(0)).mean() / 2
    m, n, l, b = mat('eye' + side); co = n.new('ShaderNodeTexCoord'); gm = n.new('ShaderNodeVectorMath'); gm.operation = 'NORMALIZE'; l.new(co.outputs['Object'], gm.inputs[0])
    a = math.radians(R.get('turn', 8)); gaze = (Vector((math.sin(a), -math.cos(a), .01)) + Vector(R.get('gaze', (0, 0, 0)))).normalized()
    d = n.new('ShaderNodeVectorMath'); d.operation = 'DOT_PRODUCT'; d.inputs[1].default_value = gaze; l.new(gm.outputs[0], d.inputs[0])
    ac = n.new('ShaderNodeMath'); ac.operation = 'ARCCOSINE'; l.new(d.outputs['Value'], ac.inputs[0])
    ramp = n.new('ShaderNodeValToRGB'); e = ramp.color_ramp.elements; iris = srgb(R['eyes'])
    norm = n.new('ShaderNodeMath'); norm.operation = 'DIVIDE'; norm.inputs[1].default_value = .9; l.new(ac.outputs[0], norm.inputs[0])
    st = n.new('ShaderNodeTexNoise'); st.inputs['Scale'].default_value = 9; st.inputs['Detail'].default_value = 8; l.new(gm.outputs[0], st.inputs['Vector'])
    e[0].position = 0; e[0].color = (.004, .004, .005, 1); e[1].position = 1; e[1].color = (.62, .56, .53, 1)
    for pos, col in ((.19, (.004, .004, .005)), (.23, tuple(x * 1.3 for x in iris)), (.42, iris), (.53, tuple(x * .22 for x in iris)), (.59, (.50, .45, .43)), (.80, (.50, .40, .37))):
        q = e.new(pos); q.color = (*[min(1, x) for x in col], 1)
    l.new(norm.outputs[0], ramp.inputs[0])
    mx = n.new('ShaderNodeMix'); mx.data_type = 'RGBA'; mx.blend_type = 'OVERLAY'; mx.inputs[0].default_value = .45; l.new(ramp.outputs[0], mx.inputs[6]); l.new(st.outputs[0], mx.inputs[7])
    l.new(mx.outputs[2], b.inputs['Base Color']); b.inputs['Roughness'].default_value = .06; b.inputs['Coat Weight'].default_value = 1; b.inputs['Coat Roughness'].default_value = .02; b.inputs['Subsurface Weight'].default_value = .05; b.inputs['Subsurface Scale'].default_value = .002
    bpy.ops.mesh.primitive_uv_sphere_add(segments=64, ring_count=48, radius=float(r) * .985, location=tuple(float(x) for x in c)); o = bpy.context.object; bpy.ops.object.shade_smooth(); o.data.materials.append(m)
for s in 'lr': eye(s)
lash, ln, ll, lb = mat('lash'); lb.inputs['Base Color'].default_value = (.012, .009, .008, 1); lb.inputs['Alpha'].default_value = .62 if g == 'female' else .38; lb.inputs['Roughness'].default_value = .8
part('lashes', (('helper-l-eyelashes-1', 'helper-l-eyelashes-2', 'helper-r-eyelashes-1', 'helper-r-eyelashes-2'), lambda p: True), lash, sub=1)

# ---- hair ------------------------------------------------------------------------------------------------------------

def strands(name, roots, step, length, radius, color, rough=.34, grey=0., lift=0., points=8, tip=.25):
    """Grows hair over the head. [step] tells the direction at a point, the hair keeps [lift] above the skin and never grows into it."""
    pts, rad, count = [], [], 0
    for root, normal, long, tall in roots:
        p = root.copy(); d = normal * .4 + step(p, normal); line = [p.copy()]
        for i in range(1, points):
            near = bvh.find_nearest(p); nn = near[1] if near[0] is not None else normal
            d = (d * .45 + step(p, nn) * .75); d.normalize(); p = p + d * (long / (points - 1))
            near = bvh.find_nearest(p)
            if near[0] is not None:
                h = (p - near[0]).dot(near[1]); want = tall * math.sin(min(1., i / (points - 1) * 1.6) * math.pi * .5) + .0006
                if h < want: p = p + near[1] * (want - h)
                elif h < .03 and p.z > chin_z and near[1].dot(d) < .3: p = p - near[1] * (h - want) * .55
            line.append(p.copy())
        pts += line; rad += [radius * (1 - (1 - tip) * (i / (points - 1)) ** 2) for i in range(points)]; count += 1
    if not count: return
    c = bpy.data.hair_curves.new(name); c.add_curves([points] * count)
    c.points.foreach_set('position', np.array([x for p in pts for x in p], dtype=np.float32)); 
    a = c.attributes.get('radius') or c.attributes.new('radius', 'FLOAT', 'POINT'); a.data.foreach_set('value', np.array(rad, dtype=np.float32))
    m = bpy.data.materials.new(name); m.use_nodes = True; n, l = m.node_tree.nodes, m.node_tree.links; n.clear(); out = n.new('ShaderNodeOutputMaterial'); h = n.new('ShaderNodeBsdfHairPrincipled')
    h.parametrization = 'COLOR'; h.inputs['Roughness'].default_value = rough; h.inputs['Radial Roughness'].default_value = .42; h.inputs['Random Roughness'].default_value = .2
    info = n.new('ShaderNodeHairInfo'); r = n.new('ShaderNodeValToRGB'); base = srgb(color); e = r.color_ramp.elements
    e[0].color = (*[x * .55 for x in base], 1); e[1].color = (*[min(1, x * 1.45) for x in base], 1)
    if grey > 0:
        silver = (.50, .50, .50); q = e.new(max(.01, 1 - grey)); q.color = (*[min(1, x * 1.3) for x in base], 1); q = e.new(min(.995, 1 - grey + .04)); q.color = (*silver, 1); e[len(e) - 1].color = (.72, .72, .72, 1)
    l.new(info.outputs['Random'], r.inputs[0]); l.new(r.outputs[0], h.inputs['Color']); l.new(h.outputs[0], out.inputs[0])
    o = bpy.data.objects.new(name, c); S.collection.objects.link(o); c.materials.append(m); return o

H = R['hair']; density = .35 if DRAFT else 1.
def hairline(az):
    """Lowest height of hair above the eyes for a direction: 0 is the face, 180 the back of the head."""
    a = abs(az); rec = H.get('recede', 0.) * .022
    if a < 32: return .062 + rec + .0015 * math.sin(math.radians(a * 11 + 40))
    if a < 62: return .062 + rec * 1.7 * (1 - (a - 32) / 40) - (a - 32) / 30 * .020
    if a < 84: return .040 - (a - 62) / 22 * .036
    if a < 112: return .004 + (a - 84) / 28 * .012
    return .016 - (a - 112) / 68 * .085
def scalp(n):
    out = []
    while len(out) < n:
        z = npr.uniform(-.55, 1); az = npr.uniform(-180, 180); s = math.sqrt(1 - z * z)
        d = Vector((s * math.sin(math.radians(az)), -s * math.cos(math.radians(az)), z)); hit = bvh.ray_cast(centre + d * .4, -d, .4)
        if hit[0] is None: continue
        p = hit[0]; edge = p.z - eye_z - hairline(math.degrees(math.atan2(p.x, -(p.y - centre.y)))) + npr.normal(0, .0030)
        if edge < 0 or abs(p.x) > .066 and p.z < eye_z + .012 and abs(p.y - centre.y) < .03: continue
        out.append((p, hit[1], edge))
    return out
style = H.get('style', 'short')
for k, i in enumerate(idx):
    q = P[i]; edge = q[2] - eye_z - hairline(math.degrees(math.atan2(q[0], -(q[1] - centre.y))))
    ear = abs(q[0]) > .068 and q[2] < eye_z + .014 and abs(q[1] - centre.y) < .035
    SCALP.data[k].color = (0 if ear or style == 'none' else min(1., max(0., (edge - .001) / .020)) ** .8 * {'shaved': .45, 'curly': .8}.get(style, .92), 0, 0, 1)
if style != 'none':
    part_x = H.get('part', -.025); L = H.get('length', .035); side = H.get('sides', .008); vol = H.get('volume', .008)
    roots = []
    for p, nn, edge in scalp(int(H.get('count', 60000 if style != 'shaved' else 30000) * density)):
        crown = max(0., min(1., (p.z - eye_z - .040) / .035)); fade = min(1., edge / .02)
        long = (side + (L - side) * crown) * npr.uniform(.72, 1.12) * (.55 + .45 * fade)
        roots.append((p, nn, long, vol * (crown if L < .09 else .45 + .55 * crown) * (.35 + .65 * fade) * npr.uniform(.35, 1.1) + .0008))
    noise_dir = lambda p: Vector((math.sin(p.z * 95 + p.y * 40), math.sin(p.x * 80 + 1), math.sin(p.x * 60 + p.z * 70))) * H.get('wild', .18)
    bun = centre + Vector((0, .105, H.get('bun', .035)))
    def comb(p, nn):
        if style == 'curly': want = Vector((math.sin(p.x * 420 + p.z * 300), math.sin(p.z * 390 + p.y * 210), math.cos(p.y * 400 + p.x * 260))) + nn * .9
        elif style == 'back': want = Vector((p.x * 2.5, 1, -.10 if p.z > eye_z + .06 else -.55))
        elif style == 'bun': want = (bun - p)
        elif style == 'part': want = Vector(((1 if p.x > part_x else -1) * 1.0, .45, -.35)) if p.z > eye_z + .035 else Vector((p.x * 3, .55, -1))
        elif style == 'forward': want = Vector((.35, -1, -.35)) if p.z > eye_z + .05 else Vector((0, .1, -1))
        elif style == 'bob': want = Vector(((1 if p.x > part_x else -1) * 1.0, .75, -.12)) if p.z > eye_z + .042 else Vector((p.x * (1.0 if p.z > eye_z - .02 else -2.2), .16 if p.y < centre.y else -.02, -1))
        else: want = Vector((p.x * 3, .7, .25 if p.z > eye_z + .06 else -1))
        want = want.normalized() + noise_dir(p); want -= nn * want.dot(nn) * (.85 if style not in ('curly', 'short') else .45); return want.normalized() if want.length > 1e-5 else nn
    strands('hair', roots, comb, L, .000062 if not DRAFT else .000105, H['color'], grey=H.get('grey', 0.), points=14 if L > .09 else 8)
    if style == 'bun':
        ball = [(bun + Vector((npr.normal(), npr.normal(), npr.normal())).normalized() * .027) for _ in range(int(5000 * density))]
        strands('bun', [(p, (p - bun).normalized(), .05, 0) for p in ball], lambda p, nn: (p - bun).cross(Vector((.3, 1, .2))).normalized(), .05, .00006, H['color'], grey=H.get('grey', 0.))

def brow(side):
    out = []; B = R.get('brows', {}); w = B.get('width', .0052 if g == 'male' else .0036)
    while len(out) < int((620 if g == 'male' else 520) * B.get('density', 1.)):
        t = npr.uniform(0, 1); x = side * (.0125 + t * .041); arch = B.get('height', .0170 if g == 'male' else .0190) + .0055 * math.sin(min(1, t * 1.25) * math.pi * .62) - .0055 * max(0, t - .62) / .38
        z = eye_z + arch + npr.normal(0, w * (.42 if t < .7 else .42 * (1 - t) / .3 + .06)); hit = bvh.ray_cast(Vector((x, -.4, z)), Vector((0, 1, 0)))
        if hit[0] is not None: out.append((hit[0], hit[1], npr.uniform(.006, .0095) * (1 - .3 * t), .0004))
    return out
for s in (-1, 1): strands('brow', brow(s), lambda p, nn, s=s: Vector((s * 1., .25, .38 if abs(p.x) < .024 else -.05)).normalized(), .008, .000075, R.get('brows', {}).get('color', H['color']), grey=H.get('grey', 0.) * .5, points=5)
if R.get('beard'):
    B = R['beard']; roots = []
    while len(roots) < int(B.get('count', 15000) * density):
        a = npr.uniform(-1.35, 1.35); z = npr.uniform(chin_z - .022, eye_z - .015); d = Vector((math.sin(a), -math.cos(a), 0)); hit = bvh.ray_cast(Vector((0, centre.y - .01, z)) + d * .3, -d, .3)
        if hit[0] is None: continue
        p = hit[0]; ax = abs(p.x); mouth = ((p.x / .027) ** 2 + ((p.z - (eye_z - .0695)) / .0085) ** 2) < 1
        line = eye_z - .048 - .0 * ax if ax < .032 else eye_z - .052 + (ax - .032) * 1.25
        if mouth or p.z > line or (ax < .012 and p.z > eye_z - .054) or (B.get('kind') == 'chin' and ax > .034): continue
        roots.append((p, hit[1], B.get('length', .006) * npr.uniform(.5, 1.2), .0012))
    strands('beard', roots, lambda p, nn: Vector((p.x * 2, -.15, -1)).normalized(), .006, .00005, B.get('color', H['color']), grey=B.get('grey', H.get('grey', 0.)), points=5)

# ---- clothes ---------------------------------------------------------------------------------------------------------

U = R['uniform']; cloth = plain('cloth', srgb(U['color']), .82, bump=.55, scale=1500, sheen=.25); trim = plain('trim', srgb(U.get('trim', '8a7a55')), .38, .75); inner = plain('inner', tuple(x * .45 for x in srgb(U['color'])), .85, bump=.4, scale=1500)
neck_z = U.get('neck', eye_z - (.142 if g == 'male' else .140))
torso, tidx = part('torso', (('body',), lambda p: .20 < p[2] < neck_z + .012 and abs(p[0]) < .34), cloth, sub=2)
for v in torso.data.vertices:
    # Shoulders of a tailored coat: a little wider and flatter than the body below.
    q = v.co; sh = max(0., min(1., (abs(q.x) - .09) / .08)) * max(0., min(1., (q.z - (neck_z - .20)) / .10)); q.z += .008 * sh; q.x *= (1 if g == 'male' else .93)
solid = torso.modifiers.new('off', 'DISPLACE'); solid.strength = U.get('loose', .010); solid.mid_level = 0
def ring(z, grow, tilt=0., n=72, lift=0.):
    pts = []
    c = Vector((0, float(np.mean([P[i][1] for i in idx if abs(P[i][2] - z) < .012 and abs(P[i][0]) < .075])), z))
    for k in range(n):
        a = 2 * math.pi * k / n; d = Vector((math.sin(a), -math.cos(a), 0)); hit = bvh.ray_cast(c, d, .3); r = min((hit[0] - c).length if hit[0] is not None else .06, .085)
        pts.append(c + d * (r + grow) + Vector((0, 0, tilt * math.cos(a) + lift)))
    # Cloth is smoother than a neck.
    return [(pts[k - 2] + pts[k - 1] * 2 + pts[k] * 3 + pts[(k + 1) % n] * 2 + pts[(k + 2) % n]) / 9 for k in range(n)]
def collar(z0, z1, grow, thick, material, gap=0, name='collar', tilt=.0):
    rows = [ring(z0, grow + .007, tilt), ring((z0 + z1) / 2, grow + .002, tilt), ring(z1, grow, tilt)]; rows += [[p + (p - Vector((0, p.y * 0 + rows[2][0].y * 0 + centre.y * .6, p.z))).normalized() * thick for p in r] for r in reversed(rows)]
    n = 72; v = [p for r in rows for p in r]; f = [[a * n + k, a * n + (k + 1) % n, ((a + 1) % 6) * n + (k + 1) % n, ((a + 1) % 6) * n + k] for a in range(6) for k in range(n) if not (gap and (k < gap or k >= n - gap))]
    return mesh(name, v, f, material, sub=1)
kind = U.get('kind', 'officer')
if kind == 'officer':
    collar(neck_z - .020, neck_z + .022, .0055, .0045, cloth, gap=1, tilt=-.010); collar(neck_z - .012, neck_z + .0245, .0030, .0014, inner, name='shirt', tilt=-.010)
elif kind == 'robe':
    collar(neck_z - .018, neck_z + .008, .006, .005, inner, name='inner'); collar(neck_z - .034, neck_z - .004, .014, .010, cloth, name='fold')
elif kind == 'civil':
    collar(neck_z - .020, neck_z + .009, .006, .0035, inner)
elif kind == 'work':
    collar(neck_z - .024, neck_z + .010, .012, .007, cloth, gap=4); collar(neck_z - .02, neck_z + .004, .003, .002, inner, name='shirt')
cb = tree(torso)
def onchest(x, z, out=.0): h = cb.ray_cast(Vector((x, -.6, z)), Vector((0, 1, 0))); return (h[0] + h[1] * out, h[1]) if h[0] is not None else (Vector((x, -.12, z)), Vector((0, -1, 0)))
def strip(points, width, thick, material, name):
    v, f = [], []
    for k, (p, nn) in enumerate(points):
        d = (points[min(k + 1, len(points) - 1)][0] - points[max(k - 1, 0)][0]).normalized(); s = d.cross(nn).normalized()
        v += [p - s * width / 2, p - s * width / 2 + nn * thick, p + s * width / 2 + nn * thick, p + s * width / 2]
        if k: b = 4 * k; f += [[b - 4 + a, b - 4 + (a + 1) % 4, b + (a + 1) % 4, b + a] for a in range(4)]
    f += [[0, 1, 2, 3], [len(v) - 1, len(v) - 2, len(v) - 3, len(v) - 4]]; return mesh(name, v, f, material, smooth=False)
if kind in ('officer', 'work'):
    strip([onchest(.012 if kind == 'officer' else 0, neck_z - .022 - k * .012, .0) for k in range(16)], .003, .0016, inner, 'seam')
if kind == 'officer':
    for s in (-1, 1): strip([onchest(s * (.040 + k * .0065), neck_z - .030 - k * .011 + .0, .0) for k in range(14)], .0022, .0012, inner, 'dart')
if kind in ('robe',):
    for s, off in ((1, .0), (-1, .004)): strip([onchest(s * (.050 - k * .0062), neck_z - .012 - k * .0115, .004 + off) for k in range(17)], .030, .006, cloth if s > 0 else inner, 'lapel')
# An own badge: a slim bar whose marks count the grade. It does not repeat the plates of the films.
if U.get('grade'):
    z, x0 = neck_z - .088, .052; p, nn = onchest(x0, z, .001); right = Vector((0, 0, 1)).cross(nn).normalized(); up = nn.cross(right).normalized()
    def slab(cx, cz, w, h, t, material, name):
        c = p + right * cx + up * cz; v = [c + right * a * w / 2 + up * b * h / 2 + nn * d for d in (0, t) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
        mesh(name, v, [[0, 3, 2, 1], [4, 5, 6, 7], [0, 1, 5, 4], [1, 2, 6, 5], [2, 3, 7, 6], [3, 0, 4, 7]], material, smooth=False).modifiers.new('b', 'BEVEL').width = .0004
    slab(0, 0, .036, .0085, .0016, plain('bar', (.03, .035, .045), .35, .8), 'bar')
    for k in range(U['grade']): slab(-.0135 + k * .0054, 0, .0026, .0052, .0026, plain('m', srgb(U.get('mark', 'd9b45a')), .25, .6, emit=.25), 'mark')
if R.get('cap'):
    C = R['cap']; cc = plain('cap', srgb(C.get('color', U['color'])), .8, bump=.5, scale=1500, sheen=.2); n = 72
    def loop(z, grow, tilt=.012):
        pts = []
        for k in range(n):
            a = 2 * math.pi * k / n; d = Vector((math.sin(a), -math.cos(a), 0)); c = Vector((0, centre.y, z)); hit = bvh.ray_cast(c + d * .3, -d, .3); r = (hit[0] - c).length if hit[0] is not None else .03; pts.append((r, d, c))
        r = [sum(pts[(k + j) % n][0] for j in range(-3, 4)) / 7 for k in range(n)]; return [pts[k][2] + pts[k][1] * (r[k] + grow) + Vector((0, 0, tilt * math.cos(2 * math.pi * k / n))) for k in range(n)]
    z = eye_z + .050; rows = [loop(z, .008), loop(z + .020, .009), loop(z + .036, .016), loop(min(z + .050, top - .01), .020)]; crown = [Vector((q.x * .86, centre.y + (q.y - centre.y) * .86, top + .020 + .008 * math.cos(2 * math.pi * k / n))) for k, q in enumerate(rows[-1])]; rows.append(crown); rows.append([Vector((q.x * .3, centre.y + (q.y - centre.y) * .3, top + .022)) for q in crown])
    v = [p for r in rows for p in r]; f = [[a * n + k, a * n + (k + 1) % n, (a + 1) * n + (k + 1) % n, (a + 1) * n + k] for a in range(len(rows) - 1) for k in range(n)] + [[(len(rows) - 1) * n + k for k in range(n)]]
    mesh('cap', v, f, cc, sub=2); band = rows[0]
    vis = [band[k % n] + Vector((0, -.030 * max(0, math.cos(2 * math.pi * k / n)) ** .8, -.010 * max(0, math.cos(2 * math.pi * k / n)))) for k in range(-15, 16)]; low = [band[k % n] for k in range(-15, 16)]
    m = len(vis); mesh('visor', low + vis, [[k, k + 1, m + k + 1, m + k] for k in range(m - 1)], plain('visor', (.012, .013, .016), .22, coat=.6), sub=1).modifiers.new('t', 'SOLIDIFY').thickness = .002

# ---- light, background, camera ---------------------------------------------------------------------------------------

def area(at, look, size, power, color):
    d = bpy.data.lights.new('a', 'AREA'); d.size = size; d.energy = power; d.color = color; o = bpy.data.objects.new('a', d); o.location = at; o.rotation_euler = (Vector(look) - Vector(at)).to_track_quat('-Z', 'Y').to_euler(); S.collection.objects.link(o)
face = (0, eye_y, eye_z - .03); side = R.get('light', 1)
area((side * .85, -.85, eye_z + .55), face, .32, 19, (1.0, .955, .90)); area((-side * 1.0, -.6, eye_z + .05), face, .8, 2.6, (.62, .78, 1.0))
area((-side * .65, .75, eye_z + .35), face, .35, 15, srgb(R.get('rim', '9cc4ff'))); area((side * .8, .7, eye_z + .1), face, .3, 5, (1, .82, .62)); area((0, -.8, eye_z - .55), (0, eye_y, eye_z - .08), .6, 1.4, (.8, .9, 1))
back = R.get('back', 'bridge'); wall = plain('wall', (.030, .042, .062) if back != 'civil' else (.060, .052, .045), .55, .2)
mesh('wall', [(-3, 2.4, -1), (3, 2.4, -1), (3, 2.4, 3), (-3, 2.4, 3)], [[0, 1, 2, 3]], wall)
def box(x, y, z, w, d, h, m): mesh('b', [(x + a * w / 2, y + b * d / 2, z + c * h / 2) for c in (-1, 1) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))], [[0, 3, 2, 1], [4, 5, 6, 7], [0, 1, 5, 4], [1, 2, 6, 5], [2, 3, 7, 6], [3, 0, 4, 7]], m, smooth=False)
glow = {'cold': plain('g1', (.35, .65, 1), emit=5), 'warm': plain('g2', (1, .62, .28), emit=4.5), 'white': plain('g3', (.8, .9, 1), emit=6), 'red': plain('g4', (1, .16, .10), emit=4)}
pal = {'bridge': ('cold', 'cold', 'white', 'warm'), 'hangar': ('white', 'warm', 'cold'), 'civil': ('warm', 'warm', 'white'), 'cis': ('red', 'cold', 'warm'), 'temple': ('warm', 'white')}[back]
rail = plain('rail', (.05, .065, .09), .4, .6)
for k in range(7): x = -1.05 + k * .35 + rnd.uniform(-.05, .05); box(x, 2.0, eye_z, .07, .1, 2.2, rail); box(x + rnd.uniform(.08, .2), 2.2, eye_z + rnd.uniform(-.35, .4), rnd.uniform(.012, .03), .03, rnd.uniform(.25, .7), glow[rnd.choice(pal)])
for k in range(26): box(rnd.uniform(-1.0, 1.0), rnd.uniform(1.3, 2.1), eye_z + rnd.uniform(-.55, .55), .018, .018, .012, glow[rnd.choice(pal)])
if back in ('bridge', 'cis'):
    for s in (-1, 1): box(s * .62, 1.7, eye_z - .16, .42, .02, .22, plain('screen', (.06, .16, .30) if back == 'bridge' else (.26, .07, .05), emit=1.6))
area((0, 1.0, eye_z + 1.3), (0, 2.4, eye_z), 1.0, 14, (.6, .75, 1) if back != 'civil' else (1, .8, .6))

cam = bpy.data.cameras.new('c'); co = bpy.data.objects.new('c', cam); S.collection.objects.link(co); S.camera = co
turn = math.radians(R.get('turn', 8)); dist = 1.18; aim = Vector((0, centre.y - .02, eye_z - .030))
co.location = aim + Vector((math.sin(turn) * dist, -math.cos(turn) * dist, R.get('camera', .015))); co.rotation_euler = (aim - co.location).to_track_quat('-Z', 'Y').to_euler()
cam.lens = 105; cam.sensor_width = 36; cam.dof.use_dof = True; cam.dof.focus_distance = dist - (aim.y - eye_y) - .006; cam.dof.aperture_fstop = 5.0
S.render.resolution_x = S.render.resolution_y = 384 if DRAFT else 512
S.cycles.samples = 40 if DRAFT else 110; S.cycles.use_denoising = True; S.cycles.max_bounces = 6; S.cycles.transparent_max_bounces = 12
S.view_settings.view_transform = 'AgX'; S.view_settings.look = 'AgX - High Contrast'; S.view_settings.exposure = R.get('exposure', .30)
S.render.image_settings.file_format = 'PNG'; S.render.filepath = OUT
bpy.ops.render.render(write_still=True)

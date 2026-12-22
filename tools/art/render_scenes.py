#!/usr/bin/env python3
"""Models and renders the pictures of duty: arrival, council, briefing, bridge, hangar, dockyard, ground operation, orbit.

Rooms, machines, ships and landscapes are built from solids in this file and in render_quarters.py. The figures are the CC0 base mesh of the
MakeHuman project in clothes made here. No photo, no film still, no design of a film and no picture from elsewhere is used.

Usage: python3 tools/art/render_scenes.py <mpfb2 checkout> <scene> out.png [--draft]     (needs the Python module bpy, tested with 5.3.1)
"""
import gzip, math, os, random, sys, warnings
warnings.filterwarnings('ignore')
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
import render_quarters as q
from render_quarters import material, box, cyl, ball, lamp, camera, soft, reset, WARM, SOFT, COOL
from mathutils import Matrix, Vector

# ---- people ----------------------------------------------------------------------------------------------------------

BODY = {}
def body(gender):
    if gender in BODY: return BODY[gender]
    data = os.path.join(sys.argv[1], 'src/mpfb/data'); v, f, joints, group = [], [], {}, None
    for l in open(data + '/3dobjs/base.obj'):
        if l.startswith('v '): v.append([float(x) for x in l.split()[1:4]])
        elif l.startswith('g '): group = l.split()[1]
        elif l.startswith('f '):
            ids = [int(p.split('/')[0]) - 1 for p in l.split()[1:]]
            if group == 'body': f.append(ids)
            elif group.startswith('joint-'): joints.setdefault(group[6:], set()).update(ids)
    for name in (f'caucasian-{gender}-young', f'universal-{gender}-young-averagemuscle-averageweight'):
        for l in gzip.open(f'{data}/targets/macrodetails/{name}.target.gz', 'rt'):
            p = l.split()
            if len(p) == 4 and p[0].isdigit():
                for k in range(3): v[int(p[0])][k] += float(p[k + 1])
    at = {j: [sum(v[i][k] for i in ids) / len(ids) for k in range(3)] for j, ids in joints.items()}
    BODY[gender] = (v, f, at); return BODY[gender]

def smooth(a, b, x): t = max(0., min(1., (x - a) / (b - a))); return t * t * (3 - 2 * t)

CLOTH = {}
def person(x, y, z=0., turn=0., coat=(.10, .11, .105), gender='male', arms=0., robe=False, skin=(.55, .33, .22), hair=(.03, .02, .015), point=False, scale=1., cap=None):
    """Stands at x, y and looks along -y, turned by [turn]. [arms]: 0 hanging, 1 held behind the back, 2 folded in front of the body."""
    cap = coat in (NAVY, GREY, WORK) if cap is None else cap
    v, f, at = body(gender); out = []; low = min(p[1] for p in v); sh = at['l-shoulder']; el = at['l-elbow']; ha = at['l-hand']
    base = math.atan2(ha[1] - sh[1], ha[0] - sh[0])
    for i, p in enumerate(v):
        px, py, pz = p; s = 1 if px >= 0 else -1; ax = abs(px)
        w = smooth(sh[0] - .25, sh[0] + .75, ax) if py > ha[1] - 2.2 and py > at['l-knee'][1] + 1.2 else 0
        if w > 0:
            hang = (-1.42 if not (point and s > 0) else -.35) - base; a = hang * w; dx, dy = ax - sh[0], py - sh[1]
            ax2 = sh[0] + dx * math.cos(a) - dy * math.sin(a); py = sh[1] + dx * math.sin(a) + dy * math.cos(a); px = s * ax2
            down = sh[1] - py; fore = smooth(1.6, 5.0, down); pz -= (ha[2] - sh[2]) * fore * w
            if arms == 1: b = smooth(2.0, 5.2, down); pz -= 1.75 * b; px -= s * 1.55 * b; py += .5 * b
            if arms == 2: b = smooth(2.3, 5.0, down); pz += 2.0 * b; px -= s * 1.45 * b; py += 1.7 * b
        out.append((px, py - low, pz))
    if robe:   # A long coat: everything below the hip widens into one skirt.
        hip = at['l-upper-leg'][1] - low + .4
        out = [((px * (1 + .10 * smooth(hip, 0, py)) if abs(px) > .1 else px), py, pz) for px, py, pz in out]
    key = (coat, robe, skin, hair)
    if key not in CLOTH:
        CLOTH[key] = [material('coat', coat, .85, grain=.25, scale=60, variation=.12), material('skin', skin, .5), material('hair', hair, .6), material('boots', tuple(c * .3 for c in coat), .4), material('belt', (.02, .02, .022), .4)]
    me = bpy.data.meshes.new('p'); me.from_pydata([(a * .1, -c * .1, b * .1) for a, b, c in out], [], f); me.update(); neck = at['neck'][1] - low; wrist = 2.2
    for m in CLOTH[key]: me.materials.append(m)
    head = at['head'][1] - low
    for poly in me.polygons:
        c = poly.center * 10; poly.use_smooth = True; up = c.z
        if up > neck + .15: poly.material_index = 2 if -c.y < -.45 and up > head - .3 else 1
        elif up < 3.6 and not robe: poly.material_index = 3
    for poly in me.polygons:
        if abs(v[poly.vertices[0]][0]) > ha[0] - .55: poly.material_index = 1
    # The jacket is wider than the body, so that nobody looks as if in a diving suit.
    normals = [n.vector.copy() for n in me.vertex_normals]; loose = {i for poly in me.polygons if poly.material_index in (0, 4) for i in poly.vertices}
    for i in loose:
        up = me.vertices[i].co.z * 10; me.vertices[i].co += normals[i] * (.018 if up > 9.3 else .024 if up > 3.6 else .01)
    place = Matrix.Translation((x, y, z)) @ Matrix.Rotation(turn, 4, 'Z') @ Matrix.Scale(scale, 4)
    def part(name, rings, m, n=40, thick=.008, fold=0.):
        vv = []; ff = []
        for j, (h, rx, ry, cy) in enumerate(rings):
            for k in range(n): a = 2 * math.pi * k / n; g = 1 + fold * math.sin(a * 9 + j) * j; vv.append((rx * g * math.cos(a), cy + ry * g * math.sin(a), h))
        ff = [(j * n + k, j * n + (k + 1) % n, (j + 1) * n + (k + 1) % n, (j + 1) * n + k) for j in range(len(rings) - 1) for k in range(n)]
        me2 = bpy.data.meshes.new(name); me2.from_pydata(vv, [], ff); me2.update(); o2 = bpy.data.objects.new(name, me2); bpy.context.collection.objects.link(o2); me2.materials.append(m)
        for poly in me2.polygons: poly.use_smooth = True
        o2.modifiers.new('s', 'SOLIDIFY').thickness = thick; o2.modifiers.new('u', 'SUBSURF').render_levels = 1; o2.matrix_world = place
    skull = [c for c in out if c[1] > head + .1]; hx = max(abs(c[0]) for c in skull) * .1; hf = -max(c[2] for c in skull) * .1; hb = -min(c[2] for c in skull) * .1; ht = max(c[1] for c in out) * .1; hy = (hf + hb) / 2; hr = (hb - hf) / 2
    mats = CLOTH[key]; waist = [c for c, rest in zip(out, v) if 9.9 < c[1] < 10.3 and abs(rest[0]) < 1.6 and abs(rest[0] - c[0]) < .3]; cy = -sum(c[2] for c in waist) / max(1, len(waist)) * .1
    if not robe:
        part('tunic', ((1.04, .165, .118, cy), (.99, .178, .132, cy), (.90, .196, .148, cy), (.80, .205, .156, cy)), mats[0], fold=.006); part('belt', ((1.035, .172, .126, cy), (.995, .180, .135, cy)), mats[4], thick=.012)
    if cap: part('cap', ((ht - .075, hx + .012, hr + .010, hy), (ht - .035, hx + .016, hr + .014, hy), (ht + .012, hx + .022, hr + .022, hy), (ht + .022, hx * .8, hr * .8, hy), (ht + .024, .004, .004, hy)), mats[0], thick=.006)
    else:
        part('hair', ((ht - .115, hx * .98, hr * .62, hy + hr * .42), (ht - .075, hx + .010, hr * .86, hy + hr * .20), (ht - .035, hx + .008, hr * .98, hy + .006), (ht - .002, hx * .80, hr * .82, hy + .004), (ht + .012, hx * .42, hr * .45, hy), (ht + .015, .004, .004, hy)), mats[2], thick=.012)
        if gender == 'female': ball(0, 0, 0, .042, .040, .042, mats[2]); bun = bpy.context.object; bun.matrix_world = place @ Matrix.Translation((0, hb + .02, ht - .10)) @ Matrix.Diagonal((.042, .038, .042, 1))
    o = bpy.data.objects.new('p', me); bpy.context.collection.objects.link(o)
    s = o.modifiers.new('s', 'SUBSURF'); s.levels = s.render_levels = 1
    if robe: part('skirt', ((1.10, .185, .135, cy), (.95, .205, .16, cy), (.6, .245, .21, cy), (.25, .285, .255, cy), (.04, .315, .285, cy)), mats[0], thick=.012, fold=.03); part('sash', ((1.10, .182, .135, cy), (1.02, .196, .150, cy)), mats[4], thick=.012)
    o.matrix_world = place; return o

NAVY = (.085, .098, .092); ARMY = (.15, .115, .09); BROWN = (.17, .10, .055); SAND = (.38, .29, .19); GREY = (.22, .24, .26); WORK = (.40, .19, .06); PLATE = (.62, .64, .66)

# ---- space and machines ----------------------------------------------------------------------------------------------

def node(m, kind, **inputs):
    n = m.node_tree.nodes.new(kind)
    for k, val in inputs.items(): n.inputs[k.replace('_', ' ')].default_value = val
    return n

def planet(x, y, z, r, land, sea, clouds=.55, sun=(1, -.6, .5), glow=(.25, .5, 1), rot=(.3, .2, .5), lights=False):
    m = bpy.data.materials.new('planet'); m.use_nodes = True; l = m.node_tree.links; b = m.node_tree.nodes['Principled BSDF']; b.inputs['Roughness'].default_value = .8
    c = node(m, 'ShaderNodeTexCoord'); a = node(m, 'ShaderNodeTexNoise', Scale=2.3, Detail=14, Roughness=.62); l.new(c.outputs['Object'], a.inputs['Vector'])
    r1 = node(m, 'ShaderNodeValToRGB'); e = r1.color_ramp.elements; e[0].position = .47; e[0].color = (*sea, 1); e[1].position = .56; e[1].color = (*land, 1); k = e.new(.74); k.color = (*[min(1, v * 1.7) for v in land], 1); l.new(a.outputs[0], r1.inputs[0])
    w = node(m, 'ShaderNodeTexNoise', Scale=3.4, Detail=15, Roughness=.66, Distortion=.9); l.new(c.outputs['Object'], w.inputs['Vector']); r2 = node(m, 'ShaderNodeMapRange'); r2.inputs[1].default_value = .62 - clouds * .16; r2.inputs[2].default_value = .72; l.new(w.outputs[0], r2.inputs[0])
    x1 = node(m, 'ShaderNodeMix'); x1.data_type = 'RGBA'; l.new(r2.outputs[0], x1.inputs[0]); l.new(r1.outputs[0], x1.inputs[6]); x1.inputs[7].default_value = (.82, .86, .9, 1); l.new(x1.outputs[2], b.inputs['Base Color'])
    bu = node(m, 'ShaderNodeBump', Strength=.35, Distance=r * .01); l.new(w.outputs[0], bu.inputs['Height']); l.new(bu.outputs[0], b.inputs['Normal']); n = m.node_tree.nodes; dt = n.new('ShaderNodeVectorMath'); dt.operation = 'DOT_PRODUCT'; l.new(bu.outputs[0], dt.inputs[0]); dt.inputs[1].default_value = Vector(sun).normalized(); br = n.new('ShaderNodeMapRange'); br.inputs[1].default_value = -.06; br.inputs[2].default_value = 1; br.inputs[3].default_value = 0; br.inputs[4].default_value = 1.15; l.new(dt.outputs['Value'], br.inputs[0]); em = n.new('ShaderNodeEmission'); l.new(x1.outputs[2], em.inputs[0]); l.new(br.outputs[0], em.inputs[1]); l.new(em.outputs[0], n['Material Output'].inputs[0])
    bpy.ops.mesh.primitive_uv_sphere_add(segments=192, ring_count=96, radius=1, location=(x, y, z), rotation=rot); o = bpy.context.object; o.scale = (r, r, r); o.data.materials.append(m); bpy.ops.object.shade_smooth()
    air = bpy.data.materials.new('air'); air.use_nodes = True; n = air.node_tree.nodes; l = air.node_tree.links; n.clear(); out = n.new('ShaderNodeOutputMaterial'); mix = n.new('ShaderNodeMixShader'); tr = n.new('ShaderNodeBsdfTransparent'); em = n.new('ShaderNodeEmission'); em.inputs[0].default_value = (*glow, 1); em.inputs[1].default_value = 1.6
    g = n.new('ShaderNodeNewGeometry'); d = n.new('ShaderNodeVectorMath'); d.operation = 'DOT_PRODUCT'; l.new(g.outputs['Normal'], d.inputs[0]); l.new(g.outputs['Incoming'], d.inputs[1])
    s = n.new('ShaderNodeVectorMath'); s.operation = 'DOT_PRODUCT'; l.new(g.outputs['Normal'], s.inputs[0]); s.inputs[1].default_value = Vector(sun).normalized()
    rim = n.new('ShaderNodeMapRange'); rim.inputs[1].default_value = 0; rim.inputs[2].default_value = .34; rim.inputs[3].default_value = 0; rim.inputs[4].default_value = 1; l.new(d.outputs['Value'], rim.inputs[0])
    fall = n.new('ShaderNodeMath'); fall.operation = 'PINGPONG'; fall.inputs[1].default_value = .5; l.new(rim.outputs[0], fall.inputs[0]); day = n.new('ShaderNodeMapRange'); day.inputs[1].default_value = -.25; day.inputs[2].default_value = .5; l.new(s.outputs['Value'], day.inputs[0])
    mu = n.new('ShaderNodeMath'); mu.operation = 'MULTIPLY'; l.new(fall.outputs[0], mu.inputs[0]); l.new(day.outputs[0], mu.inputs[1]); l.new(mu.outputs[0], mix.inputs[0]); l.new(tr.outputs[0], mix.inputs[1]); l.new(em.outputs[0], mix.inputs[2]); l.new(mix.outputs[0], out.inputs[0])
    bpy.ops.mesh.primitive_uv_sphere_add(segments=192, ring_count=96, radius=1.022, location=(x, y, z)); o = bpy.context.object; o.scale = (r, r, r); o.data.materials.append(air); bpy.ops.object.shade_smooth(); o.visible_shadow = False

def stars(seed=1, power=1.):
    w = bpy.context.scene.world; n = w.node_tree.nodes; l = w.node_tree.links; b = n['Background']; c = n.new('ShaderNodeTexCoord'); v = n.new('ShaderNodeTexVoronoi'); v.inputs['Scale'].default_value = 210; l.new(c.outputs['Generated'], v.inputs['Vector'])
    r = n.new('ShaderNodeMapRange'); r.inputs[1].default_value = .12; r.inputs[2].default_value = .02; r.inputs[3].default_value = 0; r.inputs[4].default_value = 1; l.new(v.outputs['Distance'], r.inputs[0])
    p = n.new('ShaderNodeMath'); p.operation = 'POWER'; p.inputs[1].default_value = 3; l.new(r.outputs[0], p.inputs[0]); s = n.new('ShaderNodeSeparateColor'); l.new(v.outputs['Color'], s.inputs[0]); t = n.new('ShaderNodeMath'); t.operation = 'MULTIPLY_ADD'; t.inputs[2].default_value = 0; g3 = n.new('ShaderNodeMath'); g3.operation = 'MULTIPLY'; g3.inputs[1].default_value = 3.5; l.new(p.outputs[0], g3.inputs[0]); l.new(g3.outputs[0], t.inputs[0]); l.new(s.outputs[0], t.inputs[1])
    ne = n.new('ShaderNodeTexNoise'); ne.inputs['Scale'].default_value = 2.1; ne.inputs['Detail'].default_value = 9; l.new(c.outputs['Generated'], ne.inputs['Vector']); rr = n.new('ShaderNodeValToRGB'); e = rr.color_ramp.elements; e[0].position = .45; e[0].color = (.002, .003, .007, 1); e[1].position = .8; e[1].color = (.022, .030, .058, 1); l.new(ne.outputs[0], rr.inputs[0])
    ad = n.new('ShaderNodeMix'); ad.data_type = 'RGBA'; ad.blend_type = 'ADD'; ad.inputs[0].default_value = 1; l.new(rr.outputs[0], ad.inputs[6]); l.new(t.outputs[0], ad.inputs[7]); l.new(ad.outputs[2], b.inputs[0]); b.inputs[1].default_value = power

def sunlight(direction, power, color=(1, .93, .84), size=.02):
    d = bpy.data.lights.new('sun', 'SUN'); d.energy = power; d.color = color; d.angle = size; o = bpy.data.objects.new('sun', d); o.rotation_euler = (-Vector(direction)).to_track_quat('-Z', 'Y').to_euler(); bpy.context.collection.objects.link(o)

def group(make, x, y, z, turn=0., scale=1., tilt=0.):
    before = set(bpy.data.objects); make(); bpy.context.view_layer.update()
    for o in set(bpy.data.objects) - before: o.matrix_world = Matrix.Translation((x, y, z)) @ Matrix.Rotation(turn, 4, 'Z') @ Matrix.Rotation(tilt, 4, 'Y') @ Matrix.Scale(scale, 4) @ o.matrix_world

def plated(color, size=1.4, rough=.42, metal=.5):
    """Painted metal of single plates: every plate a little different, thin dark seams."""
    m = bpy.data.materials.new('plated'); m.use_nodes = True; l = m.node_tree.links; b = m.node_tree.nodes['Principled BSDF']; b.inputs['Metallic'].default_value = metal; c = node(m, 'ShaderNodeTexCoord'); out = []
    for turn in ((0, 0, 0), (math.pi / 2, 0, math.pi / 2)):
        mp = node(m, 'ShaderNodeMapping'); mp.inputs['Rotation'].default_value = turn; l.new(c.outputs['Object'], mp.inputs[0]); g = node(m, 'ShaderNodeTexBrick'); g.inputs['Scale'].default_value = 1 / size; g.inputs['Mortar Size'].default_value = .008; g.inputs['Mortar Smooth'].default_value = .3; g.offset = .37
        g.inputs['Color1'].default_value = (*[v * .74 for v in color], 1); g.inputs['Color2'].default_value = (*[min(1, v * 1.16) for v in color], 1); g.inputs['Mortar'].default_value = (*[v * .16 for v in color], 1); g.inputs['Brick Width'].default_value = .9; g.inputs['Row Height'].default_value = .55; l.new(mp.outputs[0], g.inputs['Vector']); out.append(g)
    ge = node(m, 'ShaderNodeNewGeometry'); sp = node(m, 'ShaderNodeSeparateXYZ'); ab = node(m, 'ShaderNodeMath'); ab.operation = 'ABSOLUTE'; gt = node(m, 'ShaderNodeMath'); gt.operation = 'LESS_THAN'; gt.inputs[1].default_value = .5; l.new(ge.outputs['Normal'], sp.inputs[0]); l.new(sp.outputs[2], ab.inputs[0]); l.new(ab.outputs[0], gt.inputs[0])
    mx = node(m, 'ShaderNodeMix'); mx.data_type = 'RGBA'; l.new(gt.outputs[0], mx.inputs[0]); l.new(out[0].outputs[0], mx.inputs[6]); l.new(out[1].outputs[0], mx.inputs[7]); l.new(mx.outputs[2], b.inputs['Base Color'])
    no = node(m, 'ShaderNodeTexNoise', Scale=1.3, Detail=8); l.new(c.outputs['Object'], no.inputs['Vector']); mr = node(m, 'ShaderNodeMapRange'); mr.inputs[3].default_value = rough - .12; mr.inputs[4].default_value = rough + .16; l.new(no.outputs[0], mr.inputs[0]); l.new(mr.outputs[0], b.inputs['Roughness']); return m

def display(x, y, z, w, h, facing, seed=1, warm=False, tilt=0.):
    """A dark screen with lines, bars and a curve. facing: angle around z of the side one looks at, 0 is -y."""
    rnd = random.Random(seed); col = (1, .50, .14) if warm else (.22, .55, 1); base = material('sb', (.01, .02, .03), .25, emit=tuple(c * .16 for c in col), power=.35); line = material('sl', col, emit=col, power=1.9); weak = material('sw', col, emit=col, power=.55)
    def make():
        box(0, 0, -h / 2, w, .03, h, base, .004)
        for k in range(int(h / .085)):
            zz = h / 2 - .07 - k * .085; at = -w / 2 + .06
            while at < w * -.02: s = min(rnd.uniform(.04, w * .22), -at + .02); box(at + s / 2, -.02, zz, s, .006, .016, line if rnd.random() < .3 else weak, 0); at += s + .035
        n = 14
        for k in range(n): hh = h * (.12 + .5 * abs(math.sin(k * .55 + seed)) * rnd.uniform(.7, 1)); box(w * .06 + k * w * .40 / n, -.02, -h / 2 + .07, w * .40 / n * .55, .006, hh, line if k == n - 3 else weak, 0)
        box(w * .26, -.02, h / 2 - .09, w * .40, .006, .02, line, 0)
    before = set(bpy.data.objects); make(); bpy.context.view_layer.update()
    for o in set(bpy.data.objects) - before: o.matrix_world = Matrix.Translation((x, y, z)) @ Matrix.Rotation(facing, 4, 'Z') @ Matrix.Rotation(tilt, 4, 'X') @ o.matrix_world

def vessel(m, eng, seed=9):
    """An own warship: two slim hulls side by side, a rounded command body between them, engines in the back. Length about 14, bow towards -y."""
    rnd = random.Random(seed)
    def make():
        for s in (-1, 1):
            hull([(s * 1.75, -7), (s * 2.25, -5.6), (s * 2.6, 0), (s * 2.6, 5.4), (s * 1.1, 5.4), (s * 1.1, 0), (s * 1.35, -5.6)][::s], .95, m['skin'], .74, -.2, .06); hull([(s * 1.8, -5.5), (s * 2.3, 4.8), (s * 1.4, 4.8)][::s], .55, m['skin'], .6, -.72, .05)
            box(s * 1.85, .6, .74, .42, 6.4, .10, m['red'], .02); cyl(s * 1.85, 5.6, 0, .52, .5, m['dark'], .04, (math.pi / 2, 0, 0)).location = (s * 1.85, 5.6, .22); cyl(s * 1.85, 5.9, 0, .40, .06, eng, 0, (math.pi / 2, 0, 0)).location = (s * 1.85, 5.87, .22)
            for y in (-2.6, .6, 3.4): box(s * .75, y, .02, 1.1, .55, .30, m['dark'], .05)
            for y in (-4.2, -1.4, 1.6): cyl(s * 1.85, y, .74, .20, .16, m['dark'], .03); box(s * 1.85 - .05, y - .32, .82, .035, .55, .035, m['dark'], .01); box(s * 1.85 + .05, y - .32, .82, .035, .55, .035, m['dark'], .01)
            for k in range(9): box(s * 2.56, -1.6 + k * .7, .12, .06, .22, .05, m['light'], 0)
            for _ in range(16): y = rnd.uniform(-4.8, 4.8); box(s * (1.85 + rnd.uniform(-.35, .35)), y, .70, rnd.uniform(.08, .3), rnd.uniform(.1, .5), rnd.uniform(.04, .16), m['skin'] if rnd.random() < .6 else m['dark'], .01)
        hull([(-.42, -3.9), (.42, -3.9), (.85, -2.8), (.85, 4.4), (.5, 5.2), (-.5, 5.2), (-.85, 4.4), (-.85, -2.8)], .75, m['skin'], .8, -.05, .07); ball(0, -1.2, .72, .62, 1.5, .42, m['skin']); box(0, -2.35, .84, .72, .10, .07, m['light'], .01); cyl(0, 2.6, .7, .42, .35, m['skin'], .05, top=.3); cyl(0, 2.6, 1.05, .03, 1.1, m['dark'], 0)
        cyl(0, 5.3, 0, .36, .4, m['dark'], .04, (math.pi / 2, 0, 0)).location = (0, 5.3, .3); cyl(0, 5.5, 0, .28, .05, eng, 0, (math.pi / 2, 0, 0)).location = (0, 5.52, .3)
    return make

def hull(outline, height, m, taper=.72, z=0., bevel=.05):
    """A flat body from a plan view, narrower at the top."""
    n = len(outline); cx = sum(p[0] for p in outline) / n; cy = sum(p[1] for p in outline) / n
    v = [(a, b, z) for a, b in outline] + [(cx + (a - cx) * taper, cy + (b - cy) * taper, z + height) for a, b in outline]; f = [list(range(n))[::-1], list(range(n, 2 * n))] + [[k, (k + 1) % n, n + (k + 1) % n, n + k] for k in range(n)]
    me = bpy.data.meshes.new('hull'); me.from_pydata(v, [], f); me.update(); o = bpy.data.objects.new('hull', me); bpy.context.collection.objects.link(o); return q.finish(o, m, bevel)

def shuttle(skin, dark, glass, glow, trim):
    """An own small transport: a wedge body on four legs, two engine pods, a ramp at the back."""
    def make():
        hull([(-1.1, 2.6), (1.1, 2.6), (1.35, -1.0), (.75, -3.4), (-.75, -3.4), (-1.35, -1.0)], 1.25, skin, .78, .95, .09); hull([(-.85, 1.6), (.85, 1.6), (.8, -1.2), (.45, -2.6), (-.45, -2.6), (-.8, -1.2)], .55, skin, .7, 2.15, .08)
        hull([(-.55, -1.35), (.55, -1.35), (.36, -2.5), (-.36, -2.5)], .30, glass, .7, 2.42, .03); box(0, -.2, 1.42, 2.78, 4.4, .10, trim, .03)
        for s in (-1, 1):
            cyl(s * 1.75, 1.35, .75, .46, 3.0, dark, .05, (math.pi / 2, 0, 0)).location = (s * 1.75, .9, 1.55); cyl(s * 1.75, 2.5, 1.2, .36, .06, glow, .01, (math.pi / 2, 0, 0)).location = (s * 1.75, 2.42, 1.55); box(s * 1.40, .9, 1.42, .6, 1.4, .26, skin, .05)
            hull([(s * 1.9, 1.9), (s * 3.3, 2.5), (s * 3.3, 1.5), (s * 1.9, -.2)], .10, skin, .9, 1.55, .02)
            for y in (1.4, -1.6): cyl(s * .85, y, .1, .07, .95, dark, .01); cyl(s * .85, y, 0, .22, .10, dark, .02)
        box(0, 3.15, .42, 1.3, 1.5, .09, dark, .02, (.52, 0, 0))
    return make

def crate(x, y, z, m, dark, s=.8, turn=0.):
    box(x, y, z, s * 1.3, s * .8, s * .7, m, .03, (0, 0, turn)); box(x, y, z + s * .28, s * 1.33, s * .83, s * .05, dark, .008, (0, 0, turn)); box(x, y, z + s * .5, s * 1.33, s * .83, s * .03, dark, .008, (0, 0, turn))

def deck():
    return dict(steel=material('steel', (.12, .135, .16), .45, .7, .07, 22, .22), dark=material('dark', (.028, .032, .042), .42, .6, .05, 30, .2), floor=material('floor', (.050, .055, .066), .17, .35, .05, 3, .35, coat=.35), light=material('lt', (.9, .95, 1), emit=(.80, .90, 1), power=7),
        warm=material('wm', (1, .8, .55), emit=(1, .66, .34), power=6), blue=material('bl', (.4, .7, 1), emit=(.20, .50, 1), power=5), red=material('red', (.24, .025, .018), .45, .2, .01, 30, .1), skin=plated((.34, .36, .39)), glass=material('glass', (.02, .035, .05), .08, .2, coat=1),
        yellow=material('ye', (.42, .25, .035), .5, .1, .01, 20, .1), crate=plated((.15, .16, .13), .6, .55, .3))

def hall(m, w=16, d=30, h=8.5, gate=11., ribs=6, high=6.4):
    """A flight deck with ribs, light strips and an open gate at the end."""
    box(0, d / 2 - 4, -.2, w, d + 8, .2, m['floor'], 0); box(0, d / 2 - 4, h, w, d + 8, .3, m['dark'], 0)
    for s in (-1, 1):
        box(s * (w / 2 + .1), d / 2 - 4, 0, .2, d + 8, h, m['steel'], 0); box(s * (w / 2 - .25), d / 2 - 4, 0, .5, d + 8, .5, m['dark'], .05)
        for k in range(ribs): y = 1 + k * d / ribs; hull([(s * w / 2, y - .5), (s * (w / 2 - 1.1), y - .35), (s * (w / 2 - 1.1), y + .35), (s * w / 2, y + .5)], h, m['dark'], 1, 0, .06); box(s * (w / 2 - 1.13), y, 1.2, .04, .16, 3.2, m['light'], .01); box(s * (w / 2 - 2.2), y, h - 1.2, 2.6, .5, 1.2, m['dark'], .06, (0, s * -.55, 0))
        box(s * (w / 2 - .12), d / 2 - 4, 4.6, .12, d + 8, .10, m['blue'], 0); box(s * (gate / 2 + (w - gate) / 4), d, 0, (w - gate) / 2, .6, h, m['steel'], .05)
        box(s * (gate / 2 + .1), d - .35, 0, .25, .25, high, m['light'], .02)
    box(0, d, high, w, .6, h - high, m['steel'], .05); box(0, d - .35, high, gate + .4, .25, .2, m['light'], .02)
    for k in range(ribs): box(0, 1 + (k + .5) * d / ribs, h - .12, 5.5, .35, .08, m['light'], .02)
    for x in (-gate / 2 + .6, gate / 2 - .6): box(x, d / 2 - 2, .002, .16, d + 2, .006, m['yellow'], 0)

# ---- the scenes ------------------------------------------------------------------------------------------------------

def arrival():
    s = reset(); m = deck(); hall(m); stars(3); planet(16, 110, -14, 34, (.16, .20, .09), (.02, .07, .16), sun=(-.75, -.45, .45)); sunlight((-.75, .25, .45), 3.2)
    for k in range(5):
        for side in (-1, 1): person(side * 3.4, 6.4 + k * 1.9, 0, side * -math.pi / 2 * .98 + math.pi / 2 * 0, NAVY if k % 2 else GREY, 'female' if (k + side) % 3 == 0 else 'male', 1)
    person(-.75, 3.5, 0, math.pi * .94, NAVY, 'male', 1); person(.62, 6.1, 0, -.12, ARMY, 'female', 0, hair=(.05, .025, .012)); person(1.5, 6.9, 0, -.25, NAVY, 'male', 0)
    group(shuttle(m['skin'], m['dark'], m['glass'], m['blue'], m['red']), .4, 13.6, 0, math.pi)
    for x in (-3, 3): lamp('AREA', x, 8, 8.1, 420, (.84, .92, 1), 3, (0, 0, 0), 9)
    lamp('AREA', 0, 26, 4.5, 700, (1, .80, .58), 9, (math.pi / 2, 0, math.pi), 5); lamp('AREA', -5, -1, 4, 150, WARM, 2, (1.0, 0, -.5)); camera(s, -1.5, -1.6, 1.75, .55, 9, 1.75, 30); return s, .35

def council():
    s = reset(); q.H = 6.0
    stone = material('stone', (.30, .235, .175), .62, grain=.25, scale=7, variation=.16); floor = material('floor', (.13, .085, .06), .14, grain=.03, scale=2, variation=.3, coat=.5); bronze = material('bronze', (.42, .25, .11), .32, 1, .06, 30, .2); cloth = material('cloth', (.24, .10, .06), .92, grain=.4, scale=90, variation=.1); glow = material('g', (1, .8, .55), emit=WARM, power=8)
    cyl(0, 6, -.2, 9, .2, floor, 0, sides=96); n = 12
    q.city(13.5, [(0, (.62, .24, .08)), (.32, (.36, .16, .13)), (.55, (.10, .07, .13)), (1, (.016, .02, .05))], 9, x0=-16, x1=16, towers=130, low=-9)
    for k in range(n):
        a = math.pi * 2 * k / n + math.pi / n; x, y = 7.2 * math.sin(a), 6 + 7.2 * math.cos(a)
        if y < 2: continue
        cyl(x, y, 0, .42, 6.2, stone, .03, sides=32); cyl(x, y, 0, .56, .3, bronze, .03, sides=32); cyl(x, y, 5.5, .56, .25, bronze, .03, sides=32); cyl(x, y, 1.9, .435, .07, bronze, .005, sides=32); box(x * .93, 6 + (y - 6) * .93, 2.2, .10, .10, .8, glow, .02); lamp('POINT', x * .88, 6 + (y - 6) * .88, 2.6, 26, WARM, .2)
        b = a + math.pi / n; bx, by = 7.2 * math.sin(b), 6 + 7.2 * math.cos(b)
        if by > 2: box(bx, by, 0, 3.4, .35, .55, stone, .03, (0, 0, -b)); box(bx, by, 5.35, 3.8, .5, .8, stone, .03, (0, 0, -b))
    cyl(0, 6, 6.2, 9, .3, stone, 0, sides=96)
    # A shallow basin with light in the middle, low round seats around it.
    cyl(0, 6.2, 0, 1.7, .22, stone, .05, sides=64); cyl(0, 6.2, .2, 1.5, .03, material('water', (.02, .05, .07), .03, .1, coat=1), .0, sides=64); ball(0, 6.2, .32, .12, .12, .12, material('spark', (1, .8, .5), emit=(1, .72, .36), power=30)); lamp('POINT', 0, 6.2, .8, 60, WARM, .25)
    for k in range(7): a = -1.75 + k * 3.5 / 6; cyl(4.1 * math.sin(a), 6.2 + 4.1 * math.cos(a), 0, .55, .42, stone, .04, sides=40); cyl(4.1 * math.sin(a), 6.2 + 4.1 * math.cos(a), .42, .52, .10, cloth, .04, sides=40)
    person(-1.35, 3.7, 0, math.pi * .80, BROWN, 'male', 2, True); person(.95, 4.3, 0, -.75, SAND, 'female', 0, True, hair=(.10, .045, .02)); person(2.6, 8.6, 0, .5, BROWN, 'female', 2, True, skin=(.22, .11, .07)); person(-2.9, 8.9, 0, -.4, SAND, 'male', 2, True, hair=(.45, .44, .42))
    lamp('AREA', 0, 13, 3, 420, (1, .56, .30), 9, (math.pi / 2, 0, math.pi), 5); lamp('AREA', 0, 3, 5.9, 120, SOFT, 4); camera(s, .35, -2.2, 1.7, 0, 8, 1.75, 27); return s, .30

def briefing():
    s = reset(); m = deck(); W, D = 11, 12
    box(0, D / 2 - 2, -.2, W, D + 6, .2, m['floor'], 0); box(0, D / 2 - 2, 4, W, D + 6, .2, m['dark'], 0); box(0, D, 0, W, .3, 4, m['steel'], 0)
    holo = material('holo', (.3, .6, 1), emit=(.20, .52, 1), power=3.4); amber = material('amber', (1, .6, .2), emit=(1, .50, .12), power=4.5); screen = material('sc', (.05, .1, .16), emit=(.06, .22, .55), power=.7)
    for s_ in (-1, 1):
        box(s_ * W / 2, D / 2 - 2, 0, .3, D + 6, 4, m['steel'], 0)
        for k in range(5): y = .4 + k * 2.6; box(s_ * (W / 2 - .22), y, .3, .12, 2.3, 1.1, m['dark'], .04); display(s_ * (W / 2 - .22), y, 2.15, 2.0, 1.1, -s_ * math.pi / 2, k * 3 + s_, k % 3 == 1); box(s_ * (W / 2 - .3), y + 1.3, 0, .5, .22, 4, m['dark'], .04); box(s_ * (W / 2 - .57), y + 1.3, .8, .03, .06, 2.2, m['light'], .005)
    display(-1.9, D - .2, 2.1, 2.2, 1.8, 0, 5); display(1.9, D - .2, 2.1, 2.2, 1.8, 0, 8, True); box(0, D - .2, 1.05, 6.6, .16, .12, m['dark'], .03); box(0, D - .2, 3.12, 6.6, .16, .12, m['dark'], .03)
    for k in range(4): box(0, 1 + k * 3, 3.9, 6, .3, .07, m['light'], .02); box(0, 2.4 + k * 3, 3.75, W, .4, .3, m['dark'], .05)
    cyl(0, 5.2, 0, 1.2, .7, m['dark'], .05, top=1.0, sides=10); cyl(0, 5.2, .7, 1.95, .16, m['steel'], .04, sides=10); cyl(0, 5.2, .86, 1.62, .02, m['blue'], .002, sides=60); cyl(0, 5.2, .868, 1.54, .02, m['dark'], .002, sides=60)
    # The picture above the table: a world, two groups of ships and the way between them.
    c = (0, 5.2, 1.75)
    for t in range(6): bpy.ops.mesh.primitive_torus_add(major_radius=.46, minor_radius=.0028, major_segments=120, minor_segments=6, location=c, rotation=(math.pi / 2, t * math.pi / 6, 0)); q.finish(bpy.context.object, holo, 0, True)
    for z in (-.32, -.16, 0, .16, .32): bpy.ops.mesh.primitive_torus_add(major_radius=math.sqrt(.2116 - z * z), minor_radius=.0028, major_segments=120, minor_segments=6, location=(0, 5.2, 1.75 + z)); q.finish(bpy.context.object, holo, 0, True)
    for side, mm in ((-1, holo), (1, amber)):
        for k in range(6): group(lambda mm=mm: hull([(0, -.13), (.05, .08), (-.05, .08)], .022, mm, .6, 0, 0), side * (1.05 + .13 * (k % 3)), 5.0 + .16 * (k // 3) + .05 * (k % 3), 1.62 + .1 * (k % 2), side * -1.2)
    for k in range(14): a = k / 13 * math.pi; ball(-1.0 * math.cos(a), 5.2 - .1 * math.sin(a), 1.7 + .55 * math.sin(a), .010, .010, .010, amber)
    person(-2.55, 4.7, 0, 1.75, NAVY, 'male', 1); person(-1.7, 7.3, 0, .55, ARMY, 'female', 2, hair=(.08, .03, .015)); person(.9, 7.9, 0, -.35, NAVY, 'male', 1, hair=(.40, .39, .38)); person(2.5, 5.6, 0, -1.6, GREY, 'male', 0, skin=(.16, .085, .055), point=False); person(1.55, 2.9, 0, math.pi * 1.22, NAVY, 'female', 2, hair=(.02, .015, .012))
    lamp('POINT', 0, 5.2, 1.7, 90, (.32, .60, 1), .4); lamp('AREA', 0, 5, 3.7, 90, SOFT, 4); lamp('AREA', -3, -1, 3.2, 60, WARM, 1.6, (.9, 0, -.5)); camera(s, -.8, -2.0, 1.72, .1, 6, 1.45, 28); return s, .35

def bridge():
    s = reset(); m = deck(); stars(8); planet(-24, 75, -30, 37, (.20, .14, .08), (.05, .10, .16), glow=(.35, .6, 1), sun=(.6, -.5, .45)); sunlight((.6, .5, .45), 2.6); screen = material('sc', (.05, .1, .16), emit=(.08, .30, .70), power=1.2); amber = material('am', (1, .6, .2), emit=(1, .48, .12), power=2.2)
    W, D = 12, 13; box(0, D / 2 - 3, -.2, 3.4, D + 6, .2, m['floor'], .03)
    for side in (-1, 1):
        box(side * 4, D / 2 - 3, -1.3, 4.6, D + 6, .2, m['dark'], 0); box(side * 1.76, D / 2 - 3, -.2, .10, D + 6, .06, m['blue'], .01); box(side * 1.72, D / 2 - 3, -1.2, .12, D + 6, 1.0, m['steel'], .02); box(side * (W / 2 + .1), D / 2 - 3, -1.3, .3, D + 6, 5.2, m['steel'], 0)
        for k in range(4):
            y = 1.8 + k * 2.6; box(side * 4.4, y, -1.1, 1.9, .9, .95, m['steel'], .06); display(side * 4.4, y + .12, .16, 1.8, .60, 0, k * 5 + side, (k + side) % 3 == 0, -.3); box(side * 4.4, y - .30, -.16, 1.7, .34, .03, m['dark'], .01); person(side * 4.4 + .2 * side, y - 1.05, -1.1, math.pi, NAVY if k % 2 else GREY, 'female' if k % 2 else 'male', 2, hair=(.03 + .05 * (k % 2), .02 + .02 * (k % 2), .015))
            display(side * (W / 2 - .1), y, 1.3, 1.7, .9, -side * math.pi / 2, k * 7 + side); box(side * (W / 2 - .2), y + 1.3, -1.1, .4, .3, 5, m['dark'], .05)
    # The window: slanted struts between two strong beams.
    for k in range(7): x = -6 + k * 2; box(x, D, -.4, .20, .30, 4.3, m['dark'], .05, (.10, 0, (x) * -.02))
    box(0, D, -.6, W + 1, .8, .7, m['dark'], .08); box(0, D + .1, 3.4, W + 1, .9, .9, m['dark'], .08); box(0, D - .42, .02, W, .05, .05, m['light'], 0); box(0, D / 2 - 3, 4.0, W, D + 6, .2, m['dark'], 0)
    for k in range(4): box(0, 1.5 + k * 3.2, 3.8, W, .5, .3, m['steel'], .06); box(0, 3 + k * 3.2, 3.95, 1.6, .16, .05, m['light'], .01)
    eng = material('eng', (.5, .8, 1), emit=(.30, .62, 1), power=9); group(vessel(m, eng), 13, 46, 2.6, 2.55, 1.35); group(vessel(m, eng, 4), 27, 78, 9.5, 2.6, 1.3); group(vessel(m, eng, 6), -3, 95, 11, 2.7, 1.2)
    person(.15, 8.6, 0, math.pi * 1.02, NAVY, 'male', 1); person(1.05, 5.4, 0, math.pi * .86, ARMY, 'female', 0, hair=(.09, .035, .015))
    lamp('AREA', 0, 5, 3.7, 80, (.80, .90, 1), 3, (0, 0, 0), 10)
    for side in (-1, 1): lamp('AREA', side * 4.4, 6, 3.4, 90, (.55, .75, 1), 2, (0, 0, 0), 9)
    lamp('AREA', -1.6, -1.5, 3, 45, WARM, 1.6, (.9, 0, -.3)); camera(s, -.35, -1.3, 1.85, .2, 9, 1.35, 25); return s, .45

def hangar():
    s = reset(); m = deck(); hall(m, 20, 38, 10, 15, 7, 7.6); stars(12); planet(-16, 120, -22, 46, (.32, .20, .10), (.10, .09, .10), glow=(1, .65, .4), sun=(.7, -.5, .4)); sunlight((.7, .3, .4), 3)
    for x, y, t in ((-5.6, 10, .25), (-5.8, 19.5, .2), (5.7, 14.5, -.25), (5.9, 25, -.2)): group(shuttle(m['skin'], m['dark'], m['glass'], m['blue'], m['red'] if x < 0 else m['yellow']), x, y, 0, t)
    rnd = random.Random(4)
    for k in range(13): x = rnd.choice((-8.2, -7.4, 7.6, 8.4)); y = 3 + rnd.random() * 24; crate(x, y, 0, m['crate'], m['dark'], .9, rnd.uniform(-.2, .2)); (crate(x, y, .64, m['crate'], m['dark'], .8, rnd.uniform(-.3, .3)) if k % 2 else None)
    for x, y, t, c, a in ((-2.2, 7.6, 1.2, WORK, 2), (-1.5, 8.2, -1.9, GREY, 0), (3.1, 10.4, .4, WORK, 0), (1.2, 16, math.pi, NAVY, 1), (1.9, 16.2, math.pi, NAVY, 1), (-3.0, 15.4, .9, WORK, 2), (2.6, 21, 2.2, GREY, 0), (-.6, 27, 0, WORK, 0)): person(x, y, 0, t, c, 'female' if int(y) % 2 else 'male', a)
    box(2.3, 5.4, .35, 1.5, 2.6, .18, m['yellow'], .05); box(2.3, 6.5, .5, 1.3, .35, .9, m['dark'], .05); crate(2.3, 5.0, .53, m['crate'], m['dark'], 1.0)
    for a, b in ((-.6, .9), (.6, .9), (-.6, -.9), (.6, -.9)): ball(2.3 + a, 5.4 + b, .22, .16, .22, .22, m['dark'])
    for y in (6, 16, 27): lamp('AREA', 0, y, 9.4, 700, (.86, .93, 1), 7, (0, 0, 0), 5)
    lamp('AREA', 0, 35, 4, 900, (1, .72, .5), 13, (math.pi / 2, 0, math.pi), 6); camera(s, .4, -3.2, 2.3, 0, 14, 2.2, 25); return s, .30

def dockyard():
    s = reset(); m = deck(); stars(21); sunlight((-.6, -.55, .55), 2.3, (1, .92, .82)); planet(-55, 190, -62, 95, (.13, .17, .10), (.02, .06, .13), sun=(-.6, -.55, .55)); spark = material('spark', (1, .8, .5), emit=(1, .62, .24), power=60); bare = material('bare', (.26, .15, .09), .6, .5, .15, 9, .3)
    dark_eng = material('off', (.03, .04, .05), .5)
    def ship():
        group(vessel(m, dark_eng), 0, 0, 0, 0, 3.4)
        for x, y, w, d in ((6.3, -4, 2.2, 5.0), (6.3, 6.5, 2.2, 4.0), (-6.3, -11, 1.8, 3.4)):   # open plating
            box(x, y, 2.35, w, d, .30, bare, .02)
            for k in range(int(d / .7)): box(x, y - d / 2 + .35 + k * .7, 2.6, w, .10, .18, m['dark'], .01)
    group(ship, 3, 37, -.5, .95, 1.0)
    # Gantries around the hull with lamps, arms and a platform in front.
    for k in range(4):
        x = -17 + k * 12.5; y = 24 + k * 9
        for dx in (-.9, .9): box(x + dx, y, -14, .35, .35, 31, m['dark'], .03)
        for z in range(-12, 17, 3): box(x, y, z, 2.1, .25, .25, m['dark'], .02); box(x, y, z + 1.4, 2.5, .12, .12, m['steel'], .01, (0, .9 if z % 2 else -.9, 0))
        box(x + 4.5, y + 3.5, 9.5, 10.5, .7, .8, m['yellow'], .06, (0, 0, .65)); box(x + 8.4, y + 6.4, 7.6, .4, .4, 2.2, m['dark'], .04); box(x, y - .4, 9.0, .5, .1, .9, m['light'], .02); lamp('POINT', x + 5, y - 2, 11, 2600, (1, .86, .66), .6)
    box(0, 2.5, -.3, 24, 7.5, .3, m['floor'], .04); box(0, 6.1, 0, 24, .12, 1.05, m['dark'], .02); box(0, 6.1, 1.0, 24, .16, .08, m['yellow'], .02)
    for k in range(12): box(-11 + k * 2, 6.1, 0, .10, .2, 1.05, m['dark'], .02)
    crate(-4.4, 4.2, 0, m['crate'], m['dark'], 1.1, .2); crate(-4.5, 4.2, .77, m['crate'], m['dark'], .9, -.1); crate(4.9, 3.6, 0, m['crate'], m['dark'], 1.0, .5); person(-1.7, 4.6, 0, math.pi * 1.05, WORK, 'male', 0, point=True); person(-.85, 4.4, 0, math.pi * .9, NAVY, 'female', 1, hair=(.09, .04, .02)); person(3.1, 5.1, 0, math.pi * 1.1, WORK, 'female', 2)
    rnd = random.Random(8)
    for cx, cy, cz in ((2.6, 30, 2.9), (10.5, 38.5, 2.9), (-4.5, 35, 2.9)):
        ball(cx, cy, cz, .16, .16, .16, spark); lamp('POINT', cx, cy - .4, cz + .5, 1500, (1, .62, .28), .2)
        for _ in range(26): ball(cx + rnd.gauss(0, .8), cy + rnd.gauss(0, .5), cz - abs(rnd.gauss(0, .9)) + .4, .022, .022, .022, spark)
    lamp('AREA', -3, -1, 4.5, 160, (1, .84, .62), 3, (.9, 0, -.2)); camera(s, -1.2, -3.0, 2.3, 2.2, 22, 2.4, 27); return s, .35

def ground():
    s = reset(); m = deck(); rnd = random.Random(11); w = s.world.node_tree; b = w.nodes['Background']; c = w.nodes.new('ShaderNodeTexCoord'); sep = w.nodes.new('ShaderNodeSeparateXYZ'); r = w.nodes.new('ShaderNodeValToRGB')
    for i, (p, col) in enumerate(((.48, (.55, .24, .09)), (.53, (.42, .22, .14)), (.62, (.13, .13, .19)), (1, (.02, .03, .07)))): e = r.color_ramp.elements[i] if i < 2 else r.color_ramp.elements.new(p); e.position = p; e.color = (*col, 1)
    ad = w.nodes.new('ShaderNodeMapRange'); ad.inputs[1].default_value = -1; ad.inputs[2].default_value = 1; w.links.new(c.outputs['Generated'], sep.inputs[0]); w.links.new(sep.outputs[2], ad.inputs[0]); w.links.new(ad.outputs[0], r.inputs[0]); w.links.new(r.outputs[0], b.inputs[0]); b.inputs[1].default_value = 1.0
    earth = material('earth', (.13, .085, .055), .92, grain=.7, scale=1.6, variation=.4); rock = material('rock', (.16, .115, .085), .85, grain=.6, scale=2.5, variation=.35); from mathutils import noise
    def h(x, y): d = max(0, abs(x) - 5); return .10 * noise.noise((x * .35, y * .35, 0)) + min(9, d * .16 + d * d * .010) * (.55 + .7 * noise.noise((x * .07, y * .06, 3))) + (max(0, y - 55) * .11) * (.6 + noise.noise((x * .04, y * .04, 8)))
    nx, ny = 180, 200; v = [((i / nx - .5) * 130, j / ny * 130 - 6, h((i / nx - .5) * 130, j / ny * 130 - 6)) for j in range(ny + 1) for i in range(nx + 1)]; f = [(j * (nx + 1) + i, j * (nx + 1) + i + 1, (j + 1) * (nx + 1) + i + 1, (j + 1) * (nx + 1) + i) for j in range(ny) for i in range(nx)]
    me = bpy.data.meshes.new('land'); me.from_pydata(v, [], f); me.update(); o = bpy.data.objects.new('land', me); bpy.context.collection.objects.link(o); q.finish(o, earth, 0, True)
    for _ in range(70):
        x = rnd.uniform(-34, 34); y = rnd.uniform(3, 70)
        if abs(x) < 6: continue
        k = rnd.uniform(.3, 1.9); bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=3, radius=k, location=(x, y, h(x, y) + k * .1)); o = bpy.context.object; o.scale = (1, rnd.uniform(.7, 1.3), rnd.uniform(.5, .9)); t = bpy.data.textures.new('r', 'VORONOI'); t.noise_scale = .9; d = o.modifiers.new('d', 'DISPLACE'); d.texture = t; d.strength = k * .5; q.finish(o, rock, 0)
    def carrier():   # an own tracked transport
        hull([(-1.25, -2.6), (1.25, -2.6), (1.45, -1.6), (1.45, 2.5), (-1.45, 2.5), (-1.45, -1.6)], 1.1, m['skin'], .86, .75, .08); hull([(-.9, -1.2), (.9, -1.2), (.95, 1.5), (-.95, 1.5)], .6, m['skin'], .8, 1.8, .06); cyl(0, .1, 2.35, .5, .35, m['dark'], .05); cyl(0, -1.2, 2.5, .07, 2.4, m['dark'], .0, (math.pi / 2, 0, 0)).location = (0, -1.3, 2.52)
        for side in (-1, 1):
            box(side * 1.42, 0, .22, .55, 5.2, .75, m['dark'], .22); box(side * .85, -2.62, 1.15, .35, .06, .14, m['warm'], .02); box(side * 1.46, .4, 1.1, .06, 2.6, .22, m['red'], .02)
            for k in range(6): cyl(side * 1.72, -2.1 + k * .84, .2, .27, .06, m['steel'], .01, (0, math.pi / 2, 0)).location = (side * 1.72, -2.1 + k * .84, .5)
    group(carrier, 1.9, 11.5, 0, .12); group(carrier, 2.6, 21, .05, .05); group(carrier, 1.6, 32, .05, .1)
    for x, y, t, a in ((-1.5, 6.6, .10, 2), (-2.8, 8.4, -.05, 2), (-1.1, 10.2, .2, 2), (-3.4, 12.0, 0, 2), (-1.9, 14.4, .1, 2), (-3.0, 17.5, .1, 2), (4.4, 15.5, -.1, 2), (-1.6, 21, .1, 2), (-2.8, 25, 0, 2)): person(x, y, h(x, y), t, PLATE if int(y * 3) % 2 else GREY, 'male', a, hair=PLATE, skin=(.04, .045, .055)); 
    person(-.35, 4.2, h(-.35, 4.2), math.pi * .93, ARMY, 'female', 1, hair=(.05, .025, .012))
    # A relay station on the hill, the goal of the day.
    gx, gy = 13, 62; gz = h(gx, gy); cyl(gx, gy, gz - 1, 3.6, 4.5, m['steel'], .1, top=2.9, sides=12); cyl(gx, gy, gz + 3, .55, 15, m['dark'], .05, top=.2, sides=12); q.lathe(gx, gy, gz + 12, [(0.1, 0), (1.6, .35), (2.8, 1.1), (3.5, 2.2)], m['skin']); ball(gx, gy, gz + 18.2, .22, .22, .22, material('beacon', (1, .2, .1), emit=(1, .12, .06), power=40)); box(gx, gy - 3.4, gz + 1.0, 1.4, .3, .5, m['warm'], .04)
    for x, y in ((-20, 66), (24, 78), (-32, 84)):   # smoke far away
        sm = bpy.data.materials.new('smoke'); sm.use_nodes = True; bs = sm.node_tree.nodes['Principled BSDF']; bs.inputs['Base Color'].default_value = (.05, .045, .05, 1); bs.inputs['Roughness'].default_value = 1; bs.inputs['Alpha'].default_value = .10
        for k in range(16): ball(x + k * .55 + rnd.gauss(0, .5), y, h(x, y) + 1 + k * 1.15, 1.0 + k * .20, 1.0, 1.0 + k * .15, sm)
    haze = bpy.data.materials.new('haze'); haze.use_nodes = True; n = haze.node_tree.nodes; n.clear(); out = n.new('ShaderNodeOutputMaterial'); vol = n.new('ShaderNodeVolumeScatter'); vol.inputs['Density'].default_value = .0065; vol.inputs['Color'].default_value = (1, .80, .62, 1); vol.inputs['Anisotropy'].default_value = .5; haze.node_tree.links.new(vol.outputs[0], out.inputs['Volume']); box(0, 58, -5, 140, 130, 22, haze, 0)
    sunlight((-.55, .72, .16), 5.2, (1, .60, .32), .03); lamp('AREA', -3, -2, 5, 260, (.62, .74, 1), 6, (.9, 0, -.3)); camera(s, -.9, -1.4, 1.75, 1.6, 20, 2.3, 27); s.cycles.volume_bounces = 1; return s, .35

def orbit():
    s = reset(); m = deck(); stars(33, 1.1); planet(26, 150, -78, 92, (.12, .17, .07), (.015, .055, .13), .6, (-.7, -.35, .5)); sunlight((-.7, -.35, .5), 4.2); eng = material('eng', (.5, .8, 1), emit=(.30, .62, 1), power=9); rnd = random.Random(9)
    def freighter(k):
        def make():
            hull([(-.8, -5), (.8, -5), (1.1, -3.6), (1.1, 4.6), (-1.1, 4.6), (-1.1, -3.6)], .9, m['skin'], .85, 0, .06); box(0, -4.2, .85, 1.1, 1.0, .6, m['skin'], .06); box(0, -4.72, 1.08, .9, .06, .18, m['light'], .01)
            for i in range(4):
                for side in (-1, 1): box(side * 1.55, -2.6 + i * 1.9, -.05, .85, 1.7, 1.0, m['crate'] if (i + k) % 3 else m['red'], .05)
            for side in (-1, 1): cyl(side * .62, 4.8, 0, .42, .8, m['dark'], .04, (math.pi / 2, 0, 0)).location = (side * .62, 5.0, .45); cyl(side * .62, 5.4, 0, .33, .08, eng, 0, (math.pi / 2, 0, 0)).location = (side * .62, 5.42, .45)
        return make
    group(vessel(m, eng), -3.6, 21, -.9, 2.2, 1.0, .16); group(vessel(m, eng, 3), 11.5, 40, 4.6, 2.25, 1.05, .10)
    for k, (x, y, z) in enumerate(((3.6, 30, -1.4), (-1.6, 44, 2.2), (15.5, 57, .4), (6.0, 66, 4.4), (-9.5, 62, 6.2))): group(freighter(k), x, y, z, 2.25 + rnd.uniform(-.05, .05), .95)
    def station():
        bpy.ops.mesh.primitive_torus_add(major_radius=9, minor_radius=.75, major_segments=96, minor_segments=10); q.finish(bpy.context.object, m['skin'], 0, True); cyl(0, 0, -3.4, 1.5, 7, m['skin'], .15, sides=16); cyl(0, 0, 3.6, .5, 5, m['dark'], .05, top=.12, sides=12)
        for k in range(6): a = k * math.pi / 3; box(4.6 * math.cos(a), 4.6 * math.sin(a), -.25, 7.4, .5, .5, m['dark'], .05, (0, 0, a))
        for k in range(48): a = k * math.pi / 24; box(9.72 * math.cos(a), 9.72 * math.sin(a), -.1, .10, .45, .22, m['light'] if k % 3 else m['warm'], .01, (0, 0, a))
    group(station, -23, 92, 12, .3, 1.15, .35); lamp('AREA', -12, 4, 6, 900, (.6, .78, 1), 8, (1.1, 0, -.9)); camera(s, 0, -4, 3.2, 1.0, 40, .6, 34); return s, .35

if __name__ == '__main__':
    kind, out = sys.argv[2:4]; draft = '--draft' in sys.argv; made = globals()[kind](); s, exposure = made
    s.render.resolution_x, s.render.resolution_y = 1600, 900; s.render.resolution_percentage = 40 if draft else 100
    s.cycles.samples = 32 if draft else 140; s.cycles.use_adaptive_sampling = True; s.cycles.adaptive_threshold = .04 if draft else .015
    s.cycles.use_denoising = True; s.cycles.denoiser = 'OPENIMAGEDENOISE'; s.cycles.max_bounces = 7; s.cycles.sample_clamp_indirect = 6; s.cycles.transparent_max_bounces = 16
    s.view_settings.view_transform = 'AgX'; s.view_settings.look = 'AgX - Medium High Contrast'; s.view_settings.exposure = exposure
    s.render.image_settings.file_format = 'PNG'; s.render.filepath = out; bpy.ops.render.render(write_still=True)

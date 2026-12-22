#!/usr/bin/env python3
"""Models and renders the interiors of the personal quarters. Everything in them is built from basic solids in this file: no model, texture or picture from elsewhere.

Usage: python3 tools/art/render_quarters.py <jedi|command|barracks|civil> out.png [--draft]     (needs the Python module bpy, tested with 5.3.1)
The runtime files are WebP copies of these pictures, see manifest.json.
"""
import math, random, sys
import bpy

W, D, H = 7.0, 7.5, 3.4   # width x, depth y (the camera looks along +y), height z

def reset():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    s = bpy.context.scene
    s.render.engine = 'CYCLES'; s.cycles.device = 'CPU'
    s.world = bpy.data.worlds.new('w'); s.world.use_nodes = True
    s.world.node_tree.nodes['Background'].inputs[0].default_value = (.012, .018, .03, 1)
    s.world.node_tree.nodes['Background'].inputs[1].default_value = .35
    return s

def material(name, color, rough=.5, metal=0.0, grain=0.0, scale=18, variation=0.0, emit=None, power=0.0, stretch=(1, 1, 1), coat=0.0, glass=False):
    m = bpy.data.materials.new(name); m.use_nodes = True
    n, l = m.node_tree.nodes, m.node_tree.links
    b = n['Principled BSDF']
    b.inputs['Base Color'].default_value = (*color, 1); b.inputs['Roughness'].default_value = rough; b.inputs['Metallic'].default_value = metal
    b.inputs['Coat Weight'].default_value = coat
    if glass: b.inputs['Transmission Weight'].default_value = 1; b.inputs['IOR'].default_value = 1.1
    if emit: b.inputs['Emission Color'].default_value = (*emit, 1); b.inputs['Emission Strength'].default_value = power
    if grain or variation:
        c = n.new('ShaderNodeTexCoord'); mp = n.new('ShaderNodeMapping'); mp.inputs['Scale'].default_value = stretch
        t = n.new('ShaderNodeTexNoise'); t.inputs['Scale'].default_value = scale; t.inputs['Detail'].default_value = 8; t.inputs['Roughness'].default_value = .62
        l.new(c.outputs['Object'], mp.inputs[0]); l.new(mp.outputs[0], t.inputs['Vector'])
        if grain:
            bump = n.new('ShaderNodeBump'); bump.inputs['Strength'].default_value = grain; bump.inputs['Distance'].default_value = .02
            l.new(t.outputs[0], bump.inputs['Height']); l.new(bump.outputs[0], b.inputs['Normal'])
        if variation:
            r = n.new('ShaderNodeValToRGB'); r.color_ramp.elements[0].position = .3; r.color_ramp.elements[1].position = .72
            r.color_ramp.elements[0].color = (*[v * (1 - variation) for v in color], 1); r.color_ramp.elements[1].color = (*[min(1, v * (1 + variation)) for v in color], 1)
            l.new(t.outputs[0], r.inputs[0]); l.new(r.outputs[0], b.inputs['Base Color'])
            rr = n.new('ShaderNodeMapRange'); rr.inputs['To Min'].default_value = max(.05, rough - .14); rr.inputs['To Max'].default_value = min(1, rough + .14)
            l.new(t.outputs[0], rr.inputs[0]); l.new(rr.outputs[0], b.inputs['Roughness'])
    return m

def finish(o, m, bevel=.012, smooth=False):
    o.data.materials.append(m)
    if bevel:
        b = o.modifiers.new('b', 'BEVEL'); b.width = bevel; b.segments = 3; b.limit_method = 'ANGLE'
        for p in o.data.polygons: p.use_smooth = True
        w = o.modifiers.new('n', 'WEIGHTED_NORMAL'); w.keep_sharp = True
    if smooth:
        for p in o.data.polygons: p.use_smooth = True
    return o

def box(x, y, z, sx, sy, sz, m, bevel=.012, rot=(0, 0, 0)):
    """Centre in x and y, z is the lower edge."""
    bpy.ops.mesh.primitive_cube_add(size=1, location=(x, y, z + sz / 2), rotation=rot); o = bpy.context.object
    o.scale = (sx, sy, sz); bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    return finish(o, m, min(bevel, min(sx, sy, sz) * .45))

def cyl(x, y, z, r, h, m, bevel=.01, rot=(0, 0, 0), top=None, sides=64):
    bpy.ops.mesh.primitive_cone_add(vertices=sides, radius1=r, radius2=r if top is None else top, depth=h, location=(x, y, z + h / 2), rotation=rot)
    return finish(bpy.context.object, m, bevel)

def ball(x, y, z, sx, sy, sz, m):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=64, ring_count=32, radius=1, location=(x, y, z)); o = bpy.context.object; o.scale = (sx, sy, sz)
    return finish(o, m, 0, True)

FINE = 4   # subdivision of cloth. A room with many beds needs less, or the memory runs out.

def soft(x, y, z, sx, sy, sz, m, puff=.35, wrinkle=.03, rot=(0, 0, 0)):
    """Cloth and cushions: a rounded, slightly crumpled block."""
    bpy.ops.mesh.primitive_cube_add(size=1, location=(x, y, z + sz / 2), rotation=rot); o = bpy.context.object
    o.scale = (sx, sy, sz); bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    b = o.modifiers.new('b', 'BEVEL'); b.width = min(sx, sy, sz) * puff; b.segments = 4
    s = o.modifiers.new('s', 'SUBSURF'); s.subdivision_type = 'SIMPLE'; s.levels = s.render_levels = FINE
    t = bpy.data.textures.new('c', 'CLOUDS'); t.noise_scale = .22; t.noise_depth = 3
    d = o.modifiers.new('d', 'DISPLACE'); d.texture = t; d.strength = wrinkle; d.mid_level = .5; d.texture_coords = 'GLOBAL'
    sm = o.modifiers.new('m', 'SMOOTH'); sm.iterations = 3
    return finish(o, m, 0, True)

def lathe(x, y, z, profile, m, steps=72):
    """Turned things: bowls, vases, lamp shades. profile: (radius, height) from below."""
    v = []; f = []
    for i in range(steps):
        a = 2 * math.pi * i / steps
        v += [(r * math.cos(a), r * math.sin(a), h) for r, h in profile]
    k = len(profile)
    for i in range(steps):
        for j in range(k - 1): f.append((i * k + j, ((i + 1) % steps) * k + j, ((i + 1) % steps) * k + j + 1, i * k + j + 1))
    me = bpy.data.meshes.new('l'); me.from_pydata(v, [], f); me.update(); o = bpy.data.objects.new('l', me); bpy.context.collection.objects.link(o); o.location = (x, y, z)
    s = o.modifiers.new('s', 'SOLIDIFY'); s.thickness = .008
    return finish(o, m, 0, True)

def lamp(kind, x, y, z, power, color, size=.3, rot=(0, 0, 0), size_y=None):
    d = bpy.data.lights.new('l', kind); d.energy = power; d.color = color
    if kind == 'AREA':
        d.size = size
        if size_y: d.shape = 'RECTANGLE'; d.size_y = size_y
    else: d.shadow_soft_size = size
    o = bpy.data.objects.new('l', d); o.location = (x, y, z); o.rotation_euler = rot; bpy.context.collection.objects.link(o)

def plant(x, y, z, m, count=26, reach=.42, seed=1):
    rnd = random.Random(seed)
    for i in range(count):
        a = rnd.uniform(0, 2 * math.pi); r = reach * rnd.uniform(.35, 1); up = rnd.uniform(.12, .75) * reach * 1.7
        pts = [(0, 0, 0), (r * .35 * math.cos(a), r * .35 * math.sin(a), up * .8), (r * math.cos(a), r * math.sin(a), up * rnd.uniform(.55, 1.0))]
        v = []; w = .028 + .03 * rnd.random(); n = 14
        for k in range(n + 1):
            t = k / n; p = [(1 - t) ** 2 * pts[0][q] + 2 * t * (1 - t) * pts[1][q] + t * t * pts[2][q] for q in range(3)]
            half = w * math.sin(math.pi * min(1, .08 + t * .92)) ** .7; side = (-math.sin(a) * half, math.cos(a) * half)
            v += [(p[0] + side[0], p[1] + side[1], p[2]), (p[0], p[1], p[2] - half * .35), (p[0] - side[0], p[1] - side[1], p[2])]
        f = [(3 * k + j, 3 * k + j + 1, 3 * k + j + 4, 3 * k + j + 3) for k in range(n) for j in range(2)]
        me = bpy.data.meshes.new('p'); me.from_pydata(v, [], f); me.update(); o = bpy.data.objects.new('p', me); o.location = (x, y, z); bpy.context.collection.objects.link(o); finish(o, m, 0, True)

def city(y, dusk, seed, x0=-9, x1=9, towers=90, low=-6):
    """Towers with lit windows outside. Dark blocks with a window grid from a brick texture."""
    rnd = random.Random(seed); mats = []
    for tone in ((1, .72, .38), (.75, .86, 1), (1, .55, .28)):
        m = bpy.data.materials.new('t'); m.use_nodes = True; n, l = m.node_tree.nodes, m.node_tree.links; b = n['Principled BSDF']
        b.inputs['Base Color'].default_value = (.02, .024, .034, 1); b.inputs['Roughness'].default_value = .5
        c = n.new('ShaderNodeTexCoord'); mp = n.new('ShaderNodeMapping'); mp.inputs['Rotation'].default_value = (math.pi / 2, 0, 0)
        g = n.new('ShaderNodeTexBrick'); g.inputs['Scale'].default_value = 6; g.inputs['Mortar Size'].default_value = .035; g.offset = 0
        g.inputs['Color1'].default_value = (0, 0, 0, 1); g.inputs['Color2'].default_value = (1, 1, 1, 1); g.inputs['Mortar'].default_value = (0, 0, 0, 1); g.inputs['Bias'].default_value = -.35
        g.inputs['Brick Width'].default_value = .22; g.inputs['Row Height'].default_value = .3
        l.new(c.outputs['Object'], mp.inputs[0]); l.new(mp.outputs[0], g.inputs['Vector'])
        mx = n.new('ShaderNodeMath'); mx.operation = 'POWER'; mx.inputs[1].default_value = 7
        sep = n.new('ShaderNodeRGBToBW'); l.new(g.outputs[0], sep.inputs[0]); l.new(sep.outputs[0], mx.inputs[0])
        mu = n.new('ShaderNodeMath'); mu.operation = 'MULTIPLY'; mu.inputs[1].default_value = 2.6; l.new(mx.outputs[0], mu.inputs[0]); l.new(mu.outputs[0], b.inputs['Emission Strength'])
        b.inputs['Emission Color'].default_value = (*tone, 1); mats.append(m)
    for i in range(towers):
        far = rnd.uniform(0, 26); s = rnd.uniform(.5, 1.5); h = rnd.uniform(2.5, 7.5) + far * .16
        x = rnd.uniform(x0, x1) * (1 + far * .07)
        skin = rnd.choice(mats); box(x, y + 5 + far, low, s, s, h, skin, 0)
        # Stepped crowns and needles, so that the skyline belongs to no city on Earth.
        if rnd.random() < .6: cyl(x, y + 5 + far, low + h, s * .42, h * .16, skin, 0, top=s * .18, sides=12); cyl(x, y + 5 + far, low + h * 1.16, s * .05, h * .22, skin, 0, top=.004, sides=8)
        elif rnd.random() < .5: cyl(x + s * .1, y + 5 + far, low + h, s * .62, h * .035, skin, 0, sides=24); cyl(x + s * .1, y + 5 + far, low + h * 1.035, s * .30, h * .10, skin, 0, sides=24)
    sky = bpy.data.materials.new('sky'); sky.use_nodes = True; n, l = sky.node_tree.nodes, sky.node_tree.links; n.clear()
    e = n.new('ShaderNodeEmission'); out = n.new('ShaderNodeOutputMaterial'); r = n.new('ShaderNodeValToRGB'); g = n.new('ShaderNodeTexCoord'); s = n.new('ShaderNodeSeparateXYZ')
    for i, (p, c) in enumerate(dusk):
        el = r.color_ramp.elements[i] if i < 2 else r.color_ramp.elements.new(p); el.position = p; el.color = (*c, 1)
    l.new(g.outputs['Generated'], s.inputs[0]); l.new(s.outputs[1], r.inputs[0]); l.new(r.outputs[0], e.inputs[0]); l.new(e.outputs[0], out.inputs[0]); e.inputs[1].default_value = 1.0
    bpy.ops.mesh.primitive_plane_add(size=1, location=(0, y + 40, 6), rotation=(math.pi / 2, 0, 0)); o = bpy.context.object; o.scale = (110, 34, 1); o.data.materials.append(sky)

def shell(wall, floor, ceiling, window=None, wall_back=None):
    """Floor, ceiling and three walls. window: (x, z, width, height) opening in the back wall."""
    box(0, D / 2 - 1.5, -.1, W, D + 3, .1, floor, 0); box(0, D / 2 - 1.5, H, W, D + 3, .1, ceiling, 0)
    for s in (-1, 1): box(s * (W / 2 + .05), D / 2 - 1.5, 0, .1, D + 3, H, wall, 0)
    back = wall_back or wall
    if not window: box(0, D + .05, 0, W, .1, H, back, 0); return
    x, z, w, h = window
    left, right = -W / 2, W / 2
    box((left + x - w / 2) / 2, D + .1, 0, x - w / 2 - left, .2, H, back, 0); box((right + x + w / 2) / 2, D + .1, 0, right - x - w / 2, .2, H, back, 0)
    box(x, D + .1, 0, w, .2, z, back, 0); box(x, D + .1, z + h, w, .2, H - z - h, back, 0)

def panels(m, dark, side, y0, y1, count, z0=.25, z1=3.0):
    step = (y1 - y0) / count
    for i in range(count):
        box(side * (W / 2 - .03), y0 + step * (i + .5), z0, .07, step - .06, (z1 - z0) * .62, m, .02)
        box(side * (W / 2 - .03), y0 + step * (i + .5), z0 + (z1 - z0) * .62 + .05, .07, step - .06, (z1 - z0) * .38 - .05, m, .02)
        box(side * (W / 2 - .005), y0 + step * (i + .5), 0, .08, .03, H, dark, 0)

def camera(scene, x, y, z, tx, ty, tz, lens=22):
    c = bpy.data.cameras.new('c'); c.lens = lens; o = bpy.data.objects.new('c', c); o.location = (x, y, z); bpy.context.collection.objects.link(o); scene.camera = o
    from mathutils import Vector
    o.rotation_euler = (Vector((tx, ty, tz)) - o.location).to_track_quat('-Z', 'Y').to_euler()

WARM = (1.0, .62, .30); SOFT = (1.0, .78, .55); COOL = (.45, .66, 1.0)

def book_row(x, y, z, count, seed, along='x', deep=.16):
    rnd = random.Random(seed); at = 0
    for i in range(count):
        t = rnd.uniform(.025, .05); h = rnd.uniform(.19, .28)
        m = material('b', rnd.choice(((.22, .07, .04), (.05, .09, .16), (.20, .13, .06), (.08, .12, .09), (.25, .20, .14))), .6, grain=.1, scale=60)
        if along == 'x': box(x + at + t / 2, y, z, t, deep, h, m, .004)
        else: box(x, y + at + t / 2, z, deep, t, h, m, .004)
        at += t + .003

def jedi():
    s = reset()
    stone = material('stone', (.34, .26, .19), .7, grain=.35, scale=9, variation=.18); floor = material('floor', (.20, .13, .085), .28, grain=.05, scale=3, variation=.3, coat=.25)
    bronze = material('bronze', (.42, .25, .11), .32, 1, .06, 30, .2); wood = material('wood', (.17, .085, .04), .42, grain=.12, scale=5, variation=.35, stretch=(1, 9, 1))
    cloth = material('cloth', (.42, .33, .23), .92, grain=.4, scale=130, variation=.1); brown = material('brown', (.13, .07, .04), .95, grain=.4, scale=130, variation=.15); cream = material('cream', (.62, .55, .44), .9, grain=.25, scale=120)
    leaf = material('leaf', (.05, .13, .04), .5, variation=.4, scale=6); clay = material('clay', (.30, .16, .09), .6, grain=.2, scale=20, variation=.2)
    window = (0, .55, 2.9, 2.45); shell(stone, floor, stone, window)
    city(D, [(0, (.55, .20, .07)), (.32, (.34, .15, .13)), (.55, (.09, .07, .14)), (1, (.015, .02, .05))], 4)
    # A rounded arch in front of the square opening, built from wedge stones.
    for i in range(17):
        a = math.pi * (i + .5) / 17
        box(1.52 * math.cos(a), D - .02, 1.62 + 1.42 * math.sin(a) - .14, .30, .34, .28, bronze if i in (0, 8, 16) else stone, .02, (0, -a + math.pi / 2, 0))
    # The wall between the arch and the corners of the opening.
    n = 24; v = []; f = []
    for sx in (-1, 1):
        k = len(v)
        for i in range(n + 1):
            a = math.pi / 2 * i / n
            v += [(sx * 1.46 * math.cos(a), D + .04, 1.60 + 1.40 * math.sin(a)), (sx * 1.62, D + .04, 1.60 + 1.40 * math.sin(a)) if a < .8 else (sx * 1.62 * (1 - (a - .8) / (math.pi / 2 - .8)), D + .04, 3.12)]
        f += [(k + 2 * i, k + 2 * i + 1, k + 2 * i + 3, k + 2 * i + 2) for i in range(n)]
    me = bpy.data.meshes.new('spandrel'); me.from_pydata(v, [], f); me.update(); o = bpy.data.objects.new('spandrel', me); bpy.context.collection.objects.link(o); finish(o, stone, 0)
    for sx in (-1, 1):
        box(sx * 1.52, D - .02, 0, .30, .34, 1.66, stone, .03)
        for y in (1.6, 3.6, 5.6):
            cyl(sx * (W / 2 - .30), y, .22, .20, H - .52, stone, .02); box(sx * (W / 2 - .30), y, 0, .58, .58, .22, stone, .03); box(sx * (W / 2 - .30), y, H - .30, .58, .58, .30, stone, .03)
            cyl(sx * (W / 2 - .30), y, .22, .225, .05, bronze, .01); cyl(sx * (W / 2 - .30), y, H - .36, .225, .05, bronze, .01)
            glow = material('g', (1, .8, .55), emit=WARM, power=9)
            box(sx * (W / 2 - .02), y + 1.0, 1.75, .05, .10, .62, glow, .02); lamp('POINT', sx * (W / 2 - .25), y + 1.0, 2.05, 13, WARM, .16)
    for x in (-.72, 0, .72): box(x, D + .02, .55, .045, .05, 2.45, bronze, .008)
    box(0, D + .02, 1.75, 2.9, .05, .045, bronze, .008); box(0, D - .22, .44, 3.3, .56, .11, stone, .03)
    # low bed on the right
    box(2.0, 4.35, 0, 1.5, 2.5, .24, wood, .025); soft(2.0, 4.35, .23, 1.40, 2.4, .24, cream, .4, .02); soft(2.0, 4.0, .33, 1.50, 1.7, .20, brown, .4, .06); soft(2.0, 5.25, .44, .8, .45, .17, cream, .48, .03, (0.12, 0, .05))
    # round mat, two cushions and a turned bowl in the middle
    cyl(-.35, 4.2, 0, 1.45, .02, material('mat', (.24, .13, .07), .95, grain=.5, scale=70, variation=.2), .008); cyl(-.35, 4.2, .02, 1.12, .006, material('mat2', (.36, .25, .15), .95, grain=.5, scale=70), .002)
    for x, y, r in ((-.95, 4.15, .1), (.30, 4.5, -.3)): ball(x, y, .14, .34, .34, .135, cloth); ball(x, y, .245, .06, .06, .02, brown)
    lathe(-.32, 3.55, .026, [(.0, .012), (.10, .0), (.16, .03), (.21, .09), (.225, .13)], bronze); ball(-.32, 3.55, .09, .13, .13, .02, material('coal', (1, .5, .2), emit=(1, .42, .12), power=14)); lamp('POINT', -.32, 3.55, .34, 9, (1, .5, .2), .1)
    # shelf and desk on the left
    box(-2.75, 5.0, .62, .62, 1.7, .06, wood, .015); box(-2.75, 4.25, 0, .5, .08, .62, wood); box(-2.75, 5.75, 0, .5, .08, .62, wood)
    book_row(-2.82, 4.45, .68, 9, 3, 'y'); lathe(-2.72, 5.5, .68, [(.07, 0), (.11, .06), (.12, .14), (.07, .24), (.045, .30), (.055, .33)], clay)
    box(-2.62, 5.05, .68, .24, .17, .035, brown, .006, (0, 0, .3))
    cyl(-2.35, 6.7, 0, .24, .42, clay, .03, top=.30); plant(-2.35, 6.7, .40, leaf, 34, .62, 5); cyl(2.55, 6.75, 0, .22, .38, clay, .03, top=.28); plant(2.55, 6.75, .36, leaf, 30, .5, 9)
    lamp('AREA', 0, D - .1, 2.0, 95, (1, .55, .30), 2.6, (math.pi / 2, 0, math.pi), 2.2); lamp('AREA', 0, 1.0, H - .1, 22, SOFT, 3)
    camera(s, .15, -1.05, 1.42, -.05, 6, 1.22, 23); return s

def command():
    s = reset()
    steel = material('steel', (.10, .115, .14), .42, .75, .06, 40, .2); dark = material('dark', (.028, .032, .042), .4, .6, .05, 40, .2); floor = material('floor', (.035, .04, .052), .2, .3, .04, 6, .3, coat=.3)
    red = material('red', (.24, .022, .018), .42, .2, .04, 40, .15); leather = material('leather', (.055, .045, .04), .5, grain=.3, scale=90, variation=.2); brass = material('brass', (.45, .33, .17), .3, 1, .04, 40)
    glow = material('w', (1, .9, .75), emit=(1, .80, .56), power=7); blue = material('bl', (.4, .7, 1), emit=(.22, .52, 1), power=5); screen = material('sc', (.05, .1, .16), emit=(.07, .24, .58), power=.42)
    window = (0, .95, 5.2, 1.65); shell(steel, floor, dark, window)
    city(D, [(0, (.05, .09, .18)), (.32, (.03, .055, .12)), (.55, (.012, .02, .05)), (1, (.004, .007, .02))], 11, towers=120)
    for x in (-2.6, -1.3, 0, 1.3, 2.6): box(x, D - .02, .95, .10, .20, 1.65, dark, .02)
    box(0, D - .05, 2.60, 5.7, .36, .13, dark, .03); box(0, D - .1, .82, 5.7, .46, .13, dark, .03); box(0, D - .29, .80, 5.4, .02, .025, glow, 0)
    for sx in (-1, 1):
        panels(steel, dark, sx, .2, 7.2, 5); box(sx * (W / 2 - .10), 3.7, 2.92, .10, 7, .05, glow, 0); box(sx * (W / 2 - .07), 3.7, .14, .05, 7, .07, red, .01)
    for y in (1.0, 2.7, 4.4, 6.1): box(0, y, H - .16, W, .30, .17, dark, .03); box(0, y + .85, H - .035, 2.6, .10, .03, glow, 0)
    # briefing table
    cyl(0, 4.15, 0, .55, .12, dark, .03, sides=8); cyl(0, 4.15, .10, .34, .62, steel, .03, top=.44, sides=8); cyl(0, 4.15, .70, 1.38, .12, dark, .035, sides=8); cyl(0, 4.15, .815, 1.22, .015, steel, .004, sides=8)
    cyl(0, 4.15, .828, .62, .012, blue, .002); cyl(0, 4.15, .832, .54, .014, dark, .002); cyl(0, 4.15, .84, .20, .015, blue, .002)
    # projected world: thin glowing rings and points, drawn as solids
    holo = material('holo', (.3, .6, 1), emit=(.20, .52, 1), power=3.0)
    for tilt in (0, .5, 1.0, 1.5, 2.1, 2.6): bpy.ops.mesh.primitive_torus_add(major_radius=.40, minor_radius=.0022, major_segments=120, minor_segments=6, location=(0, 4.15, 1.42), rotation=(math.pi / 2, tilt, 0)); finish(bpy.context.object, holo, 0, True)
    for z in (-.28, -.14, 0, .14, .28): bpy.ops.mesh.primitive_torus_add(major_radius=math.sqrt(.16 - z * z), minor_radius=.0022, major_segments=120, minor_segments=6, location=(0, 4.15, 1.42 + z)); finish(bpy.context.object, holo, 0, True)
    bpy.ops.mesh.primitive_torus_add(major_radius=.60, minor_radius=.0035, major_segments=160, minor_segments=6, location=(0, 4.15, 1.42), rotation=(.35, .2, 0)); finish(bpy.context.object, holo, 0, True)
    rnd = random.Random(2)
    for i in range(16): a = rnd.uniform(0, 6.28); r = rnd.uniform(.46, .68); ball(r * math.cos(a), 4.15 + r * math.sin(a), 1.42 + .2 * math.cos(a), .009, .009, .009, holo)
    lamp('POINT', 0, 4.15, 1.4, 16, (.35, .62, 1), .3)
    def chair(x, y, turn):
        from mathutils import Matrix
        before = set(bpy.data.objects)
        cyl(0, 0, 0, .25, .035, dark, .01); cyl(0, 0, .03, .035, .38, steel, .005); soft(0, 0, .40, .54, .52, .13, leather, .42, .008); soft(0, .27, .52, .52, .12, .62, leather, .45, .008, (-.14, 0, 0))
        for sx in (-1, 1): box(sx * .30, .04, .62, .05, .36, .04, steel, .012); box(sx * .30, .12, .44, .04, .05, .2, steel, .01)
        for o in set(bpy.data.objects) - before: o.matrix_world = Matrix.Translation((x, y, 0)) @ Matrix.Rotation(turn, 4, 'Z') @ o.matrix_basis
    chair(-1.75, 3.7, 1.9); chair(1.78, 3.75, -1.9); chair(-1.15, 5.65, .55); chair(1.2, 5.6, -.6)
    # desk with screens on the right, sideboard with a model stand on the left
    box(2.85, 5.9, .70, .95, 1.9, .06, dark, .02); box(2.95, 5.2, 0, .6, .4, .70, steel, .02); box(3.1, 6.2, 1.08, .04, .8, .46, screen, .01, (0, -.1, 0)); box(3.12, 6.2, .76, .06, .1, .36, dark)
    box(-2.95, 2.2, 0, .7, 1.9, .82, steel, .02); box(-2.95, 2.2, .82, .74, 1.94, .035, dark, .01); cyl(-2.95, 1.75, .855, .11, .02, brass, .004); cyl(-2.95, 1.75, .87, .012, .22, brass, .002); ball(-2.95, 1.75, 1.18, .12, .12, .12, brass); book_row(-3.0, 2.35, .855, 8, 8, 'y')
    for y, a in ((3.3, .5), (4.7, .3)): box(-W / 2 + .11, y, 1.35, .03, 1.15, .72, screen, .01)
    for sx, y in ((-1, 5.6), (1, 1.6)): lamp('AREA', sx * 3.1, y, 2.7, 26, SOFT, .5, (0, sx * .7, 0))
    lamp('AREA', 0, 3.6, H - .25, 60, SOFT, 2.6, (0, 0, 0), .5); lamp('AREA', 0, D - .15, 1.8, 26, COOL, 5, (math.pi / 2, 0, math.pi), 1.5)
    camera(s, .55, -1.15, 1.58, -.05, 6, 1.12, 22); return s

def barracks():
    global FINE; FINE = 2
    s = reset()
    steel = material('steel', (.23, .25, .27), .5, .6, .08, 30, .2); dark = material('dark', (.05, .055, .06), .5, .6, .06, 30, .2); floor = material('floor', (.10, .105, .11), .33, .2, .07, 5, .35, coat=.15)
    frame = material('frame', (.13, .14, .155), .4, .85, .05, 40, .2); blanket = material('bl', (.085, .115, .15), .95, grain=.4, scale=130, variation=.15); sheet = material('sh', (.55, .55, .52), .92, grain=.25, scale=130); stripe = material('st', (.27, .035, .025), .5, .1, .05, 40)
    glow = material('w', (1, .95, .88), emit=(1, .88, .70), power=8); wood = material('table', (.25, .26, .27), .4, .7, .05, 30, .2); bag = material('bag', (.12, .11, .08), .95, grain=.5, scale=90, variation=.2)
    shell(steel, floor, dark)
    for sx in (-1, 1):
        panels(steel, dark, sx, -.6, 7.4, 6); box(sx * (W / 2 - .05), 3.6, 1.62, .05, 8, .09, stripe, .01)
        for y in (1.55, 3.95, 6.35):
            x = sx * (W / 2 - .62)
            for z in (.42, 1.72):
                box(x, y, z, 1.02, 2.06, .09, frame, .02); soft(x, y, z + .08, .94, 1.96, .15, sheet, .35, .012); soft(x, y - .25, z + .13, .98, 1.42, .13, blanket, .35, .02); soft(x, y + .74, z + .20, .62, .36, .12, sheet, .48, .02)
            for dy in (-1.02, 1.02):
                for dx in (-.49, .49): box(x + dx, y + dy, 0, .06, .06, 2.05, frame, .012)
            box(x - sx * .52, y + .3, 1.98, .025, 1.1, .03, frame, .006); box(x - sx * .52, y + .84, 1.80, .025, .025, .2, frame, .004); box(x - sx * .52, y - .24, 1.80, .025, .025, .2, frame, .004)
            for k in range(5): box(x - sx * .53, y - .78, .55 + k * .28, .03, .36, .03, frame, .008)
            for dy in (-.18, .18): box(x - sx * .53, y - .78 + dy, .10, .03, .03, 1.75, frame, .006)
            box(x - sx * .02, y - .3, .02, .62, .5, .30, bag if (y > 3 and sx > 0) else dark, .03)
            lg = material('lg', (1, .85, .6), emit=(1, .70, .38), power=6); box(sx * (W / 2 - .09), y + .75, 1.36, .03, .24, .05, lg, .01); lamp('POINT', sx * (W / 2 - .28), y + .7, 1.30, 6.5, WARM, .08)
    # lockers at the end, a hatch between them
    for i, x in enumerate((-2.05, -1.42, 1.42, 2.05)):
        box(x, D - .24, 0, .58, .46, 2.35, steel, .02); box(x, D - .485, .08, .50, .02, 2.18, frame, .01); box(x + .17, D - .51, 1.12, .03, .03, .22, dark, .008)
        for k in range(4): box(x, D - .497, 1.86 + k * .06, .28, .01, .02, dark, 0)
        box(x, D - .497, 1.62, .16, .012, .07, stripe, .002)
    box(0, D - .05, 0, 1.75, .22, 2.62, dark, .06); box(-.40, D - .15, .06, .76, .10, 2.4, steel, .03); box(.40, D - .15, .06, .76, .10, 2.4, steel, .03); box(0, D - .19, 2.68, 1.0, .06, .07, glow, .01); box(.72, D - .19, 1.2, .08, .04, .16, material('ok', (.3, 1, .6), emit=(.2, .9, .5), power=3), .01)
    # table with benches, mugs and a data slate
    box(0, 4.0, .70, .84, 2.3, .06, wood, .02); 
    for y in (3.1, 4.9): box(0, y, 0, .5, .08, .70, frame, .015)
    for sx in (-1, 1): box(sx * .78, 4.0, .42, .30, 2.1, .05, wood, .015); box(sx * .78, 3.2, 0, .22, .06, .42, frame); box(sx * .78, 4.8, 0, .22, .06, .42, frame)
    for x, y in ((-.22, 3.35), (.18, 4.4), (-.1, 4.75)): lathe(x, y, .76, [(.0, .004), (.036, .0), (.038, .09)], frame)
    box(.15, 3.5, .76, .20, .28, .014, dark, .004, (0, 0, .4)); box(.15, 3.5, .772, .17, .24, .004, material('sl', (.1, .2, .3), emit=(.18, .42, .8), power=1.2), 0, (0, 0, .4)); box(-.2, 4.05, .76, .26, .19, .03, sheet, .004, (0, 0, -.2))
    for y in (.6, 2.6, 4.6, 6.6): box(0, y, H - .07, 1.5, .14, .05, glow, .01); box(0, y, H - .10, 1.7, .30, .05, dark, .02); lamp('AREA', 0, y, H - .16, 46, (1, .86, .68), 1.5, (0, 0, 0), .3)
    for x in (-1.5, 1.5): cyl(x, 3.6, H - .22, .06, 9, frame, .0, (math.pi / 2, 0, 0)).location = (x, 3.6, H - .20)
    camera(s, .10, -1.10, 1.52, 0, 6, 1.18, 21); return s

def civil():
    s = reset()
    wall = material('wall', (.30, .25, .20), .8, grain=.12, scale=60, variation=.1); floor = material('floor', (.20, .105, .05), .32, grain=.08, scale=4, variation=.35, stretch=(7, .6, 1), coat=.2); ceil = material('ceil', (.20, .18, .16), .85)
    dark = material('dark', (.05, .048, .05), .45, .6, .05, 40); wood = material('wood', (.23, .12, .055), .42, grain=.1, scale=5, variation=.35, stretch=(1, 8, 1)); brass = material('brass', (.5, .34, .16), .28, 1, .04, 40)
    sofa = material('sofa', (.10, .17, .17), .93, grain=.4, scale=120, variation=.12); rust = material('rust', (.40, .15, .06), .93, grain=.4, scale=120, variation=.1); cream = material('cream', (.55, .48, .38), .93, grain=.3, scale=120, variation=.08); leaf = material('leaf', (.045, .13, .04), .5, variation=.4, scale=6); clay = material('clay', (.45, .40, .34), .55, grain=.15, scale=20, variation=.1)
    window = (-.5, .5, 4.3, 2.35); shell(wall, floor, ceil, window)
    city(D, [(0, (.30, .13, .07)), (.32, (.16, .10, .13)), (.55, (.045, .05, .11)), (1, (.01, .015, .04))], 23, towers=70, low=-7)
    for x in (-2.65, -1.22, .22, 1.65): box(x, D, .5, .07, .14, 2.35, dark, .015)
    box(-.5, D, 2.83, 4.4, .16, .07, dark, .015); box(-.5, D - .10, .43, 4.6, .42, .07, wood, .02)
    # curtains
    for x0, n in ((-3.05, 9), (2.0, 8)):
        for i in range(n): cyl(x0 + i * .085, D - .18 + .03 * math.sin(i * 2.1), .06, .05, 3.0, cream, 0)
    cyl(-.4, D - .18, 3.10, .018, 6.4, brass, 0, (0, math.pi / 2, 0)).location = (-.4, D - .18, 3.10)
    # rug, sofa, table
    soft(-.45, 4.15, .0, 3.0, 2.3, .03, material('rug', (.33, .20, .13), .97, grain=.6, scale=60, variation=.25), .3, .006); soft(-.45, 4.15, .008, 2.5, 1.85, .03, material('rug2', (.47, .37, .27), .97, grain=.6, scale=60, variation=.15), .3, .006)
    box(-2.45, 4.3, .08, .95, 2.5, .22, dark, .03); 
    for y in (3.55, 5.02): soft(-2.38, y, .28, .92, 1.36, .24, sofa, .35, .012)
    soft(-2.92, 4.3, .28, .26, 2.75, .68, sofa, .45, .015); 
    for y in (2.88, 5.72): soft(-2.42, y, .16, 1.0, .24, .50, sofa, .45, .012)
    soft(-2.62, 3.3, .52, .16, .48, .44, rust, .5, .02, (0, .35, .1)); soft(-2.62, 5.2, .52, .16, .46, .42, cream, .5, .02, (0, .35, -.15)); soft(-2.15, 5.1, .47, .75, .62, .05, rust, .4, .035)
    cyl(-.45, 4.15, .36, .58, .045, wood, .012); 
    for a in (0.4, 2.5, 4.6): cyl(-.45 + .34 * math.cos(a), 4.15 + .34 * math.sin(a), .02, .02, .35, brass, .003)
    lathe(-.55, 4.35, .405, [(.0, .004), (.09, .0), (.14, .035), (.16, .07)], clay); box(-.25, 4.0, .405, .28, .20, .03, rust, .005, (0, 0, .35)); lathe(-.72, 3.95, .405, [(.0, .004), (.034, 0), (.038, .08)], cream)
    # sideboard with shelf on the right, bed niche behind it
    box(3.05, 3.4, .12, .62, 2.6, .62, wood, .015); box(3.05, 3.4, .74, .66, 2.66, .035, dark, .008); 
    for y in (2.6, 3.4, 4.2): box(2.735, y, .18, .012, .76, .5, wood, .008); box(2.72, y, .58, .02, .16, .015, brass, .003)
    for z in (1.42, 1.95): box(3.24, 3.4, z, .34, 2.3, .035, wood, .008)
    book_row(3.24, 2.4, 1.455, 14, 12, 'y'); book_row(3.24, 3.6, 1.985, 11, 17, 'y'); lathe(3.22, 4.2, 1.455, [(.05, 0), (.09, .06), (.085, .14), (.035, .22), (.045, .25)], clay); lathe(3.2, 2.65, 1.985, [(.06, 0), (.08, .05), (.075, .13), (.05, .15)], rust); plant(3.18, 2.65, 2.12, leaf, 16, .26, 3)
    lathe(3.0, 4.35, .775, [(.07, 0), (.075, .02), (.02, .04), (.018, .26)], brass); shade = material('shade', (.9, .75, .55), .9, emit=(1, .66, .34), power=2.6); lathe(3.0, 4.35, 1.0, [(.17, 0), (.12, .20)], shade); lamp('POINT', 3.0, 4.35, 1.10, 20, WARM, .08)
    ball(2.98, 2.55, .87, .09, .09, .09, brass); box(3.02, 3.1, .775, .22, .30, .02, dark, .004, (0, 0, .2))
    cyl(1.95, 6.6, 0, .25, .46, clay, .03, top=.31); plant(1.95, 6.6, .44, leaf, 40, .75, 21)
    # standing lamp behind the sofa
    cyl(-2.95, 6.35, 0, .17, .03, brass, .008); cyl(-2.95, 6.35, .03, .014, 1.55, brass, .002); lathe(-2.95, 6.35, 1.5, [(.23, 0), (.16, .28)], shade); lamp('POINT', -2.95, 6.35, 1.62, 30, WARM, .1)
    # soft chair in front on the right
    soft(1.35, 2.75, .18, .85, .85, .26, rust, .42, .015, (0, 0, .5)); soft(1.62, 2.98, .36, .28, .9, .55, rust, .48, .02, (0, .12, .75)); 
    for dx, dy in ((-.3, -.1), (.1, -.35), (.35, .12), (0, .36)): cyl(1.35 + dx, 2.75 + dy, 0, .018, .2, dark, .003)
    lamp('AREA', -.5, D - .15, 1.7, 42, (1, .55, .34), 4, (math.pi / 2, 0, math.pi), 2.1); lamp('AREA', .3, 2.4, H - .1, 30, SOFT, 2.6)
    camera(s, .35, -1.10, 1.45, -.15, 6, 1.12, 22); return s

if __name__ == '__main__':
    kind, out = sys.argv[1:3]; draft = '--draft' in sys.argv
    s = {'jedi': jedi, 'command': command, 'barracks': barracks, 'civil': civil}[kind]()
    s.render.resolution_x, s.render.resolution_y = 1600, 900; s.render.resolution_percentage = 40 if draft else 100
    s.cycles.samples = 40 if draft else 110; s.cycles.use_adaptive_sampling = True; s.cycles.adaptive_threshold = .03 if draft else .015
    s.cycles.use_denoising = True; s.cycles.denoiser = 'OPENIMAGEDENOISE'; s.cycles.max_bounces = 8; s.cycles.sample_clamp_indirect = 6
    s.view_settings.view_transform = 'AgX'; s.view_settings.look = 'AgX - Medium High Contrast'; s.view_settings.exposure = {'jedi': .15, 'command': .25, 'barracks': .55, 'civil': .1}[kind]
    s.render.image_settings.file_format = 'PNG'; s.render.filepath = out; bpy.ops.render.render(write_still=True)

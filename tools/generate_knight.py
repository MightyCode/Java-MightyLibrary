# Writes resources/textures/world/knight.png and resources/animations/knight.aseprite.json (zone aseprite of the
# demo Sprites2D, copied in manual/examples/.../assets/knight with the image path ../textures/knight.png): a knight
# of 10 frames of 16 x 16 pixels in the JSON export format of Aseprite (tags, slices, layer of events), written for
# the project
import json, struct, zlib
W, H, N = 16, 16, 10
px = [[(0, 0, 0, 0)] * (W * N) for _ in range(H)]
GREY, DARK, BLUE, BROWN, SKIN, STEEL = (170,170,185,255), (40,40,50,255), (60,90,200,255), (90,60,40,255), (240,200,160,255), (220,225,235,255)
def put(f, x, y, c):
    if 0 <= x < W and 0 <= y < H: px[y][f * W + x] = c
def rect(f, x, y, w, h, c):
    for j in range(h):
        for i in range(w): put(f, x + i, y + j, c)
def line(f, x0, y0, x1, y1, c):
    n = max(abs(x1 - x0), abs(y1 - y0), 1)
    for k in range(n + 1): put(f, round(x0 + (x1 - x0) * k / n), round(y0 + (y1 - y0) * k / n), c)
# frame: bob, legs (left x, right x), hand, sword end
frames = [(0, (6, 9), (11, 9), (11, 13)), (1, (6, 9), (11, 10), (11, 14)),
          (0, (5, 10), (11, 9), (11, 13)), (1, (6, 9), (11, 10), (11, 14)),
          (0, (7, 8), (11, 9), (11, 13)), (1, (6, 9), (11, 10), (11, 14)),
          (0, (6, 9), (4, 6), (3, 1)), (0, (5, 10), (12, 5), (15, 2)),
          (0, (5, 10), (12, 9), (15, 9)), (0, (6, 9), (11, 10), (13, 13))]
for f, (bob, legs, hand, end) in enumerate(frames):
    rect(f, 5, 1 + bob, 6, 5, GREY); rect(f, 8, 3 + bob, 3, 1, DARK)
    rect(f, 5, 6 + bob, 6, 6 - bob, BLUE)
    rect(f, legs[0], 12, 2, 4, BROWN); rect(f, legs[1], 12, 2, 4, BROWN)
    line(f, hand[0], hand[1], end[0], end[1], STEEL); put(f, hand[0], hand[1], SKIN)
raw = b''.join(b'\0' + b''.join(bytes(c) for c in row) for row in px)
def chunk(t, d): return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
png = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', W * N, H, 8, 6, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b'')
open('resources/textures/world/knight.png', 'wb').write(png)
durations = [400, 400, 120, 120, 120, 120, 120, 60, 140, 160]
data = {"frames": [{"filename": "knight %d.aseprite" % i, "frame": {"x": i * W, "y": 0, "w": W, "h": H}, "rotated": False,
                    "trimmed": False, "spriteSourceSize": {"x": 0, "y": 0, "w": W, "h": H}, "sourceSize": {"w": W, "h": H},
                    "duration": d} for i, d in enumerate(durations)],
        "meta": {"app": "https://www.aseprite.org/", "version": "1.3.7-x64", "image": "../textures/world/knight.png",
                 "format": "RGBA8888", "size": {"w": W * N, "h": H}, "scale": "1",
                 "frameTags": [{"name": "idle", "from": 0, "to": 1, "direction": "forward", "color": "#000000ff"},
                               {"name": "walk", "from": 2, "to": 5, "direction": "forward", "color": "#000000ff"},
                               {"name": "attack", "from": 6, "to": 9, "direction": "forward", "repeat": "1", "color": "#000000ff"}],
                 "layers": [{"name": "knight", "opacity": 255, "blendMode": "normal"},
                            {"name": "events", "opacity": 255, "blendMode": "normal",
                             "cels": [{"frame": 3, "data": "step"}, {"frame": 5, "data": "step"}, {"frame": 7, "data": "swing"},
                                      {"frame": 8, "data": "hit"}]}],
                 "slices": [{"name": "origin", "color": "#0000ffff", "keys": [{"frame": 0, "bounds": {"x": 7, "y": 15, "w": 2, "h": 1}, "pivot": {"x": 1, "y": 1}}]},
                            {"name": "hand", "color": "#ff0000ff", "keys": [{"frame": i, "bounds": {"x": h[0], "y": h[1], "w": 1, "h": 1}, "pivot": {"x": 0, "y": 0}} for i, (_, _, h, _) in enumerate(frames)]},
                            {"name": "hurt", "color": "#00ff00ff", "keys": [{"frame": 0, "bounds": {"x": 5, "y": 1, "w": 6, "h": 15}}]},
                            {"name": "hit", "color": "#ffff00ff", "keys": [{"frame": 8, "bounds": {"x": 11, "y": 6, "w": 5, "h": 6}}]}]}}
open('resources/animations/knight.aseprite.json', 'w', newline='\n').write(json.dumps(data, indent=1) + '\n')

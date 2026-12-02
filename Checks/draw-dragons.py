from pathlib import Path
from PIL import Image, ImageDraw, ImageColor

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "Assets" / "Resources" / "Dragons"
S = 2
SIZE = 280


def color(value):
    return ImageColor.getrgb(value)


def box(coords):
    return tuple(round(n * S) for n in coords)


def draw_dragon(kind):
    picture = Image.new("RGBA", (SIZE * S, SIZE * S))
    ink = "#4d2e27"

    def oval(coords, top, bottom=None, border=ink, thickness=4):
        mask = Image.new("L", picture.size)
        ImageDraw.Draw(mask).ellipse(box(coords), fill=255)
        if bottom is None:
            picture.paste(color(top), (0, 0, SIZE * S, SIZE * S), mask)
        else:
            gradient = Image.new("RGB", picture.size)
            lines = ImageDraw.Draw(gradient)
            upper, lower = color(top), color(bottom)
            left, start, right, end = box(coords)
            for row in range(start, end + 1):
                t = (row - start) / max(1, end - start)
                tint = tuple(round(a + (b - a) * t) for a, b in zip(upper, lower))
                lines.line((left, row, right, row), fill=tint)
            picture.paste(gradient, (0, 0), mask)
        if border:
            ImageDraw.Draw(picture).ellipse(box(coords), outline=border, width=thickness * S)

    def poly(points, face, border=ink, thickness=4):
        points = [(round(x * S), round(y * S)) for x, y in points]
        brush = ImageDraw.Draw(picture)
        brush.polygon(points, fill=face)
        if border:
            brush.line(points + [points[0]], fill=border, width=thickness * S, joint="curve")

    def line(points, face, thickness=3):
        ImageDraw.Draw(picture).line([(x*S, y*S) for x, y in points], fill=face,
                                     width=thickness*S, joint="curve")

    def pill(coords, radius, face, border=ink, thickness=4):
        ImageDraw.Draw(picture).rounded_rectangle(box(coords), radius * S, fill=face,
                                                  outline=border, width=thickness * S)

    yellow = "#ffdb52" if kind != "core" else "#ffc54b"
    golden = "#f29127" if kind != "core" else "#ee652a"

    # Tail, dorsal plates and feet are drawn before the round belly and large head.
    oval((37, 233, 243, 258), "#100f2560", border=None)
    poly([(157, 212), (211, 202), (231, 182), (251, 184), (247, 206),
          (225, 227), (183, 236)], golden)
    poly([(199, 193), (214, 175), (224, 191)], "#ed8745")
    poly([(221, 186), (232, 164), (244, 183)], "#ffaf45")
    oval((53, 203, 118, 250), yellow, golden, thickness=5)
    oval((153, 202, 221, 251), yellow, golden, thickness=5)
    line([(79, 238), (81, 246)], "#b96a3f", 2)
    line([(193, 239), (195, 246)], "#b96a3f", 2)
    oval((67, 111, 217, 243), yellow, golden, thickness=5)
    oval((91, 148, 191, 236), "#fff9d6", "#ffe4a4", "#bc7635", 3)
    line([(108, 196), (124, 199), (161, 199), (177, 195)], "#e8b86c", 2)
    line([(112, 216), (131, 220), (158, 219), (172, 215)], "#e8b86c", 2)
    oval((45, 153, 100, 201), yellow, golden, thickness=5)
    oval((186, 150, 234, 195), yellow, golden, thickness=5)

    poly([(74, 75), (70, 52), (87, 32), (101, 57)], "#f39935")
    poly([(103, 60), (111, 26), (129, 21), (139, 55)], "#ffb33c")
    poly([(165, 56), (182, 29), (200, 47), (201, 75)], "#f5a13c")
    oval((40, 45, 222, 173), "#ffec71", golden, thickness=6)
    oval((67, 53, 132, 69), "#fff794", border=None)
    oval((61, 103, 200, 170), "#fff0a1", yellow, "#df922e", 2)
    oval((69, 125, 88, 138), "#fa9e74", border=None)
    oval((175, 125, 192, 138), "#fa9e74", border=None)
    for x in (101, 154):
        if kind == "armor":
            poly([(x-13, 83), (x+12, 86), (x+11, 106), (x-10, 106)], "#fffef2", thickness=3)
        else:
            oval((x-13, 78, x+13, 109), "#fffef2", border=ink, thickness=3)
        oval((x-4, 87, x+9, 105), "#3e271e", border=None)
        oval((x-1, 88, x+4, 94), "#ffffff", border=None)
    oval((115, 112, 121, 117), "#a65828", border=None)
    oval((139, 112, 145, 117), "#a65828", border=None)
    if kind == "armor":
        line([(116, 141), (128, 138), (148, 140)], ink, 4)
    else:
        oval((103, 128, 153, 156), "#5b2d29", border=ink, thickness=3)
        oval((119, 144, 143, 153), "#fc867b", border=None)
        pill((118, 130, 139, 137), 2, "#fffce9", border=None)

    if kind == "armor":
        navy = "#26354e"
        poly([(49, 85), (55, 52), (78, 33), (159, 27), (200, 43),
              (221, 76), (190, 86), (161, 69), (114, 75), (82, 91)], "#8facdd", navy, 6)
        poly([(65, 59), (94, 39), (161, 34), (192, 48), (183, 59),
              (141, 51), (91, 69)], "#c5d8fb", None)
        for x in (67, 183):
            pill((x - 21, 145, x + 27, 193), 12, "#758fc0", navy, 5)
            line([(x-12, 156), (x+15, 155)], "#dcecff", 4)
        poly([(100, 171), (163, 171), (151, 212), (126, 229), (104, 210)],
             "#647eaf", navy, 5)
        poly([(115, 180), (151, 180), (144, 198), (126, 205), (117, 196)], "#bce7ff", navy, 3)
    elif kind == "core":
        cream = "#ffdb78"
        poly([(142, 72), (160, 38), (178, 72), (160, 88)], "#ff892a", ink, 4)
        poly([(152, 70), (160, 49), (168, 70), (160, 78)], "#fff6b8", None)
        for x in (61, 199):
            pill((x-16, 151, x+16, 183), 10, "#f58242", "#692c34", 4)
        poly([(132, 163), (163, 189), (132, 222), (102, 189)], "#f07e36", "#7b2939", 5)
        poly([(132, 174), (151, 189), (132, 210), (113, 189)], cream, "#fff3b3", 3)
        poly([(136, 177), (125, 191), (132, 191), (127, 204), (142, 188), (135, 188)], "#ff713d", None)
    return picture.resize((SIZE, SIZE), Image.Resampling.LANCZOS)


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name in ("scout", "armor", "core"):
        draw_dragon(name).save(OUT / f"{name}.png", optimize=True)

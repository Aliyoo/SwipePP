#!/usr/bin/env python3
"""
SwipePP — 1080x1920 @ 60fps Editorial Code-Animation Promo Generator (Vertical 9:16, Bilingual).
Uses the app's authentic Deco Editorial palette, bundled TrueType fonts (ZCOOL XiaoWei,
Playfair Display, JetBrains Mono, Outfit), bundled high-res photography, and app icon.
"""
import argparse
import math
import os
import subprocess
import sys

ROOT = os.path.abspath(".")
WORK = os.path.join(ROOT, "promo_video", "work")
ASSETS = os.path.join(WORK, "assets")
SCENES = os.path.join(WORK, "scenes")
OUTPUT_MP4 = os.path.join(ROOT, "promo_video", "SwipePP_Promo_9x16.mp4")

FONT_CN = os.path.join(ROOT, "app/src/main/res/font/zcool_xiaowei.ttf")
FONT_SERIF = os.path.join(ROOT, "app/src/main/res/font/playfair_display.ttf")
FONT_MONO = os.path.join(ROOT, "app/src/main/res/font/jetbrains_mono.ttf")
FONT_SANS = os.path.join(ROOT, "app/src/main/res/font/outfit.ttf")

PHOTO_KYOTO = os.path.join(ROOT, "app/src/main/res/drawable/img_photo_kyoto.jpg")
PHOTO_ALPS = os.path.join(ROOT, "app/src/main/res/drawable/img_photo_alps.jpg")
PHOTO_AMALFI = os.path.join(ROOT, "app/src/main/res/drawable/img_photo_amalfi.jpg")
PHOTO_CAFE = os.path.join(ROOT, "app/src/main/res/drawable/img_photo_cafe.jpg")
APP_ICON = os.path.join(ROOT, "app/src/main/res/drawable-xxxhdpi/ic_launcher_foreground.png")

W, H = 1080, 1920
FPS = 60

# Deco Editorial Palette
BG_CENTER = "#153028"
BG_EDGE = "#071310"
MAT_DARK = "#122620"
GOLD = "#D7B46A"
GOLD_BRIGHT = "#ECD293"
GOLD_DIM = "#8E7442"
CREAM = "#F5EEDB"
INK_MUTED = "#B7C2BA"
VERM = "#C84331"
VERM_DARK = "#992B1D"


def run(cmd):
    res = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
    if res.returncode != 0:
        print("COMMAND FAILED:", " ".join(cmd[:12]), "...")
        print(res.stderr[-2500:])
        sys.exit(1)


def ensure_dirs():
    for d in (WORK, ASSETS, SCENES):
        os.makedirs(d, exist_ok=True)


def build_background():
    """Deep forest-emerald paper ground with radial glow, subtle grain, and hairline double gold frame."""
    bg = os.path.join(ASSETS, "bg_paper.png")
    run([
        "convert", "-size", f"{W}x{H}",
        f"radial-gradient:{BG_CENTER}-{BG_EDGE}",
        # Subtle organic film paper grain
        "(", "+clone", "+noise", "Gaussian", "-colorspace", "Gray",
        "-evaluate", "Multiply", "0.055", ")",
        "-compose", "Screen", "-composite",
        # Outer & inner champagne-gold hairline editorial frame
        "-fill", "none",
        "-stroke", "rgba(215,180,106,0.34)", "-strokewidth", "2",
        "-draw", f"rectangle 34,42 {W-34},{H-42}",
        "-stroke", "rgba(215,180,106,0.16)", "-strokewidth", "1",
        "-draw", f"rectangle 44,52 {W-44},{H-52}",
        # Corner deco ticks
        "-stroke", "rgba(215,180,106,0.65)", "-strokewidth", "2",
        "-draw", "line 26,42 54,42 line 34,34 34,62",
        "-draw", f"line {W-54},42 {W-26},42 line {W-34},34 {W-34},62",
        "-draw", f"line 26,{H-42} 54,{H-42} line 34,{H-62} 34,{H-34}",
        "-draw", f"line {W-54},{H-42} {W-26},{H-42} line {W-34},{H-62} {W-34},{H-34}",
        bg
    ])
    return bg


def build_sunburst():
    """24-wedge subtle champagne-gold Art Deco sunburst with radial fade (1400x1400 RGBA)."""
    out = os.path.join(ASSETS, "sunburst.png")
    sz = 1400
    cx = cy = sz // 2
    r = sz // 2 - 10
    draw_cmds = []
    for i in range(24):
        a0 = math.radians(i * 15.0)
        a1 = math.radians(i * 15.0 + 4.2)
        x1 = cx + r * math.cos(a0)
        y1 = cy + r * math.sin(a0)
        x2 = cx + r * math.cos(a1)
        y2 = cy + r * math.sin(a1)
        draw_cmds.append(f"polygon {cx},{cy} {x1:.1f},{y1:.1f} {x2:.1f},{y2:.1f}")
    # Radial soft alpha mask so rays vanish gracefully toward edges
    mask = os.path.join(ASSETS, "sunburst_mask.png")
    run([
        "convert", "-size", f"{sz}x{sz}", "radial-gradient:white-black",
        "-evaluate", "Pow", "1.6", mask
    ])
    raw = os.path.join(ASSETS, "sunburst_raw.png")
    run([
        "convert", "-size", f"{sz}x{sz}", "xc:none",
        "-fill", "rgba(236,210,147,0.16)",
        "-draw", " ".join(draw_cmds),
        raw
    ])
    run([
        "convert", raw, mask, "-alpha", "Off", "-compose", "CopyOpacity", "-composite",
        "-channel", "A", "-evaluate", "Multiply", "0.14", "+channel",
        out
    ])
    return out


def build_gold_rule(width=520, name="gold_rule.png"):
    out = os.path.join(ASSETS, name)
    run([
        "convert", "-size", f"{width}x12", "xc:none",
        "-fill", GOLD, "-draw", f"rectangle 0,1 {width},3",
        "-fill", "rgba(215,180,106,0.52)", "-draw", f"rectangle {int(width*0.08)},8 {int(width*0.92)},9",
        out
    ])
    return out


def build_app_medallion():
    """App icon framed inside an emerald darkroom disc with double concentric champagne-gold rings."""
    out = os.path.join(ASSETS, "app_medallion.png")
    sz = 340
    cx = cy = sz // 2
    run([
        "convert", "-size", f"{sz}x{sz}", "xc:none",
        # Ambient soft golden halo
        "-fill", "rgba(215,180,106,0.12)", "-draw", f"circle {cx},{cy} {cx},10",
        # Dark emerald inner disc
        "-fill", "#0E221C", "-stroke", GOLD, "-strokewidth", "3",
        "-draw", f"circle {cx},{cy} {cx},26",
        # Inner hairline gold ring
        "-fill", "none", "-stroke", "rgba(215,180,106,0.48)", "-strokewidth", "1.5",
        "-draw", f"circle {cx},{cy} {cx},38",
        # Trim adaptive-icon outer safe-zone margin so the emblem fills the medallion heroically
        "(", APP_ICON, "-trim", "+repage", "-resize", "196x196", ")",
        "-gravity", "center", "-compose", "Over", "-composite",
        out
    ])
    return out


def build_vermilion_seal(char="拾", name="seal_shi.png"):
    """Authentic editorial square vermilion stamp with cream serif glyph."""
    out = os.path.join(ASSETS, name)
    run([
        "convert", "-size", "88x88", "xc:none",
        "-fill", VERM, "-stroke", "rgba(245,238,219,0.55)", "-strokewidth", "2",
        "-draw", "roundrectangle 4,4 83,83 8,8",
        "-fill", "none", "-stroke", "rgba(245,238,219,0.28)", "-strokewidth", "1",
        "-draw", "roundrectangle 10,10 77,77 4,4",
        "-gravity", "center", "-font", FONT_CN, "-pointsize", "46",
        "-fill", CREAM, "-stroke", "none", "-annotate", "+0+2", char,
        out
    ])
    return out


def build_text_plate(name, w, h, commands):
    out = os.path.join(ASSETS, name)
    run(["convert", "-size", f"{w}x{h}", "xc:none"] + commands + [out])
    return out


def gold_diamond(cx, cy, r=6, color=GOLD_BRIGHT):
    return ["-gravity", "northwest", "-fill", color, "-stroke", "none", "-draw",
            f"polygon {cx},{cy-r} {cx+r},{cy} {cx},{cy+r} {cx-r},{cy}"]


def gold_star4(cx, cy, r_out=11, r_in=3.8, color=GOLD_BRIGHT):
    pts = [
        f"{cx},{cy-r_out}", f"{cx+r_in},{cy-r_in}",
        f"{cx+r_out},{cy}", f"{cx+r_in},{cy+r_in}",
        f"{cx},{cy+r_out}", f"{cx-r_in},{cy+r_in}",
        f"{cx-r_out},{cy}", f"{cx-r_in},{cy-r_in}",
    ]
    return ["-gravity", "northwest", "-fill", color, "-stroke", "none", "-draw", "polygon " + " ".join(pts)]


def build_act1_assets():
    kicker = build_text_plate("act1_kicker.png", 920, 64, [
        "-gravity", "center", "-font", FONT_MONO, "-pointsize", "22",
        "-kerning", "5", "-fill", GOLD, "-annotate", "+0+0",
        "NO. 2026  ·  EDITORIAL PHOTO ATELIER"
    ])
    title_block = build_text_plate("act1_title.png", 960, 320, [
        "-gravity", "north",
        "-font", FONT_SERIF, "-pointsize", "108", "-kerning", "4",
        "-fill", CREAM, "-annotate", "+0+14", "SwipePP",
        "-font", FONT_CN, "-pointsize", "56", "-kerning", "6",
        "-fill", GOLD_BRIGHT, "-annotate", "-156+164", "删繁就简",
        "-annotate", "+156+164", "珍藏所爱",
        *gold_diamond(480, 198, r=7, color=GOLD_BRIGHT),
        "-gravity", "north",
        "-font", FONT_MONO, "-pointsize", "22", "-kerning", "3.5",
        "-fill", INK_MUTED, "-annotate", "+0+254", "CURATE LESS  ·  TREASURE FOREVER"
    ])
    bottom_note = build_text_plate("act1_bottom.png", 860, 60, [
        "-gravity", "center", "-font", FONT_CN, "-pointsize", "28", "-kerning", "4",
        "-fill", "rgba(245,238,219,0.78)", "-annotate", "+0+0",
        "让相册像一本珍藏画报"
    ])
    return kicker, title_block, bottom_note


def build_cleaner_card(photo_path, date_str, place_str, size_str, badge_text, stamp_kind, out_name):
    """
    Renders a realistic editorial photo mount card (720x960 RGBA) with:
    - Outer dark mat + fine gold hairline border
    - Inner cropped photograph
    - Optional top badge (e.g. 'BURST · 3 张')
    - Bottom integrated caption plate with date, location & file size
    - Optional stamp overlay version (separate PNG for dynamic fade-in during swipe!)
    """
    card_w, card_h = 720, 960
    img_w, img_h = 676, 824
    out = os.path.join(ASSETS, out_name)

    cmd = [
        "convert", "-size", f"{card_w}x{card_h}", "xc:none",
        # Outer dark paper mat + crisp gold hairline
        "-fill", MAT_DARK, "-stroke", GOLD, "-strokewidth", "2.5",
        "-draw", f"roundrectangle 4,4 {card_w-5},{card_h-5} 12,12",
        # Inner photograph resized & center-cropped
        "(", photo_path, "-resize", f"{img_w}x{img_h}^",
        "-gravity", "center", "-extent", f"{img_w}x{img_h}",
        # Subtle bottom photo vignette for luxury contrast
        "(", "-size", f"{img_w}x160", "gradient:none-rgba(7,19,16,0.55)", ")",
        "-gravity", "south", "-compose", "Over", "-composite",
        ")",
        "-gravity", "north", "-geometry", "+0+22", "-compose", "Over", "-composite",
        # Inner hairline border around photo well
        "-fill", "none", "-stroke", "rgba(215,180,106,0.42)", "-strokewidth", "1.2",
        "-draw", f"rectangle 22,22 {22+img_w},{22+img_h}",
        # Bottom editorial plate caption
        "-gravity", "southwest", "-stroke", "none",
        "-font", FONT_MONO, "-pointsize", "22", "-fill", GOLD,
        "-annotate", "+28+58", date_str,
        "-font", FONT_CN, "-pointsize", "30", "-fill", CREAM,
        "-annotate", "+28+20", place_str,
        # Right file size chip
        "-gravity", "southeast",
        "-font", FONT_MONO, "-pointsize", "23", "-fill", GOLD_BRIGHT,
        "-annotate", "+28+34", size_str,
    ]
    if badge_text:
        is_star = (stamp_kind == "treasure")
        bw_box = 236 if is_star else 292
        cmd += [
            "-gravity", "northwest",
            "-fill", "rgba(11,27,23,0.88)", "-stroke", "rgba(215,180,106,0.80)", "-strokewidth", "1.6",
            "-draw", f"roundrectangle 40,40 {40+bw_box},86 6,6",
        ]
        if is_star:
            cmd += gold_star4(64, 63, r_out=10, r_in=3.4, color=GOLD_BRIGHT)
            cmd += [
                "-stroke", "none", "-font", FONT_CN, "-pointsize", "22", "-fill", GOLD_BRIGHT,
                "-annotate", "+84+51", badge_text,
            ]
        else:
            cmd += [
                "-stroke", "none", "-font", FONT_CN, "-pointsize", "22", "-fill", GOLD_BRIGHT,
                "-annotate", "+58+51", badge_text,
            ]
    cmd.append(out)
    run(cmd)
    return out


def build_stamp_overlay(text_cn, text_en, color_bg, color_border, color_text, name, with_star=False):
    out = os.path.join(ASSETS, name)
    star_cmds = []
    text_dx = "+0+18"
    if with_star:
        star_cmds = gold_star4(122, 46, r_out=14, r_in=4.6, color=color_text)
        text_dx = "+18+18"
    run([
        "convert", "-size", "420x132", "xc:none",
        "-fill", color_bg, "-stroke", color_border, "-strokewidth", "3",
        "-draw", "roundrectangle 6,6 413,125 10,10",
        "-fill", "none", "-stroke", "rgba(245,238,219,0.35)", "-strokewidth", "1",
        "-draw", "roundrectangle 14,14 405,117 6,6",
        *star_cmds,
        "-stroke", "none", "-gravity", "north",
        "-font", FONT_CN, "-pointsize", "46", "-kerning", "4", "-fill", color_text,
        "-annotate", text_dx, text_cn,
        "-font", FONT_MONO, "-pointsize", "18", "-kerning", "4", "-fill", color_text,
        "-annotate", "+0+84", text_en,
        out
    ])
    return out


def build_act2_assets():
    header = build_text_plate("act2_header.png", 980, 210, [
        "-gravity", "north",
        "-font", FONT_MONO, "-pointsize", "21", "-kerning", "5", "-fill", GOLD,
        "-annotate", "+0+4", "ACT 01  ·  REVIEW DESK",
        "-font", FONT_CN, "-pointsize", "60", "-kerning", "4", "-fill", CREAM,
        "-annotate", "+0+46", "一滑整理，轻装上阵",
        "-font", FONT_SANS, "-pointsize", "24", "-kerning", "1.5", "-fill", INK_MUTED,
        "-annotate", "+0+130", "Swipe Up to Release Clutter  ·  Swipe Down to Treasure",
    ])

    # 3 states of the Desk Status Bar (48-tick gold ruler + live MB reclaimed badge)
    bars = []
    states = [
        ("act2_bar_0.png", "01 / 24", "0.0 MB", 6, False),
        ("act2_bar_1.png", "02 / 24", "+18.4 MB", 18, True),
        ("act2_bar_2.png", "03 / 24", "+42.7 MB", 32, True),
        ("act2_bar_3.png", "04 / 24", "+42.7 MB", 44, True),
    ]
    for fname, count_txt, mb_txt, filled_ticks, hot in states:
        bw, bh = 860, 118
        ticks = []
        x0, x1 = 16, bw - 16
        step = (x1 - x0) / 47.0
        for idx in range(48):
            x = x0 + idx * step
            h_tick = 22 if idx % 6 == 0 else 12
            col = GOLD_BRIGHT if idx < filled_ticks else "rgba(215,180,106,0.25)"
            ticks.append(f"stroke {col} stroke-width 2 line {x:.1f},106 {x:.1f},{106-h_tick}")
        cx = x0 + min(47, filled_ticks) * step
        ticks.append(f"stroke {VERM} stroke-width 4 line {cx:.1f},110 {cx:.1f},76")
        badge_border = VERM if hot else "rgba(215,180,106,0.55)"
        dot_col = VERM if hot else GOLD_DIM
        mb_col = "#F39A8A" if hot else INK_MUTED
        out = os.path.join(ASSETS, fname)
        run([
            "convert", "-size", f"{bw}x{bh}", "xc:none",
            "-gravity", "northwest",
            "-font", FONT_MONO, "-pointsize", "23", "-fill", GOLD,
            "-annotate", "+18+22", f"REVIEWING  {count_txt}",
            # Reclaimed storage badge on top-right
            "-fill", MAT_DARK, "-stroke", badge_border, "-strokewidth", "2",
            "-draw", f"roundrectangle {bw-236},10 {bw-16},60 6,6",
            "-fill", dot_col, "-stroke", "none",
            "-draw", f"circle {bw-210},35 {bw-202},35",
            "-gravity", "northeast",
            "-font", FONT_MONO, "-pointsize", "24", "-fill", mb_col,
            "-annotate", "+34+22", mb_txt,
            "-gravity", "northwest", "-fill", "none",
            "-draw", " ".join(ticks),
            out
        ])
        bars.append(out)

    # Bottom 3 decision seals (default, trash-lit, treasure-lit)
    def make_orbs(fname, lit):
        ow, oh = 780, 210
        out = os.path.join(ASSETS, fname)
        trash_r = 66 if lit == "trash" else 56
        keep_r = 72
        treas_r = 66 if lit == "treasure" else 56
        trash_bg = VERM if lit == "trash" else "rgba(200,67,49,0.22)"
        treas_bg = GOLD if lit == "treasure" else "rgba(215,180,106,0.16)"
        treas_fg = "#0B1B17" if lit == "treasure" else GOLD_BRIGHT
        extra_glow = []
        if lit == "trash":
            extra_glow = ["-fill", "rgba(200,67,49,0.22)", "-stroke", "none", "-draw", f"circle 170,86 170,{86-trash_r-18}"]
        elif lit == "treasure":
            extra_glow = ["-fill", "rgba(236,210,147,0.24)", "-stroke", "none", "-draw", f"circle 610,86 610,{86-treas_r-18}"]
        run([
            "convert", "-size", f"{ow}x{oh}", "xc:none",
            *extra_glow,
            # Left: Trash seal
            "-fill", trash_bg, "-stroke", VERM, "-strokewidth", "2.5",
            "-draw", f"circle 170,86 170,{86-trash_r}",
            # Center: Keep ring seal
            "-fill", "rgba(18,38,32,0.92)", "-stroke", GOLD, "-strokewidth", "3",
            "-draw", f"circle 390,86 390,{86-keep_r}",
            "-fill", "none", "-stroke", "rgba(215,180,106,0.35)", "-strokewidth", "1.2",
            "-draw", f"circle 390,86 390,{86-keep_r+10}",
            # Right: Treasure seal
            "-fill", treas_bg, "-stroke", GOLD_BRIGHT, "-strokewidth", "2.5",
            "-draw", f"circle 610,86 610,{86-treas_r}",
            # Labels inside circles
            "-stroke", "none", "-gravity", "northwest",
            "-font", FONT_CN, "-pointsize", "34", "-fill", CREAM,
            "-annotate", "+136+66", "撤稿",
            "-font", FONT_CN, "-pointsize", "40", "-fill", GOLD_BRIGHT,
            "-annotate", "+350+64", "留下",
            "-font", FONT_CN, "-pointsize", "34", "-fill", treas_fg,
            "-annotate", "+576+66", "珍藏",
            # English sub-captions
            "-font", FONT_MONO, "-pointsize", "17", "-fill", "rgba(243,154,138,0.85)",
            "-annotate", "+126+170", "RELEASE",
            "-font", FONT_MONO, "-pointsize", "17", "-fill", "rgba(215,180,106,0.80)",
            "-annotate", "+364+170", "KEEP",
            "-font", FONT_MONO, "-pointsize", "17", "-fill", GOLD_BRIGHT,
            "-annotate", "+562+170", "TREASURE",
            out
        ])
        return out

    orbs_idle = make_orbs("act2_orbs_idle.png", "none")
    orbs_trash = make_orbs("act2_orbs_trash.png", "trash")
    orbs_treas = make_orbs("act2_orbs_treas.png", "treasure")

    card1 = build_cleaner_card(PHOTO_CAFE, "2026.08.14", "午后咖啡馆  随手连拍", "18.4 MB", "连拍 3 张  建议清理", "trash", "act2_card1.png")
    card2 = build_cleaner_card(PHOTO_AMALFI, "2026.07.03", "海岸阳光  重复视角", "24.3 MB", "相似 4 张  可释放空间", "trash", "act2_card2.png")
    card3 = build_cleaner_card(PHOTO_KYOTO, "2026.10.22", "京都  红叶庭院", "12.6 MB", "最佳光影帧", "treasure", "act2_card3.png")

    stamp_trash = build_stamp_overlay("撤 稿", "RELEASED TO VAULT", "rgba(200,67,49,0.94)", "#F5EEDB", "#F5EEDB", "stamp_trash.png", with_star=False)
    stamp_treasure = build_stamp_overlay("珍 藏", "ADDED TO TREASURE", "rgba(215,180,106,0.96)", "#0B1B17", "#0B1B17", "stamp_treasure.png", with_star=True)

    return header, bars, (orbs_idle, orbs_trash, orbs_treas), (card1, card2, card3), (stamp_trash, stamp_treasure)


def build_framed_print(photo_path, w, h, border_px, out_name):
    """Cream museum paper mat + champagne-gold inner hairline around a cropped photo."""
    out = os.path.join(ASSETS, out_name)
    iw = w - border_px * 2
    ih = h - border_px * 2
    run([
        "convert", "-size", f"{w}x{h}", f"xc:{CREAM}",
        "(", photo_path, "-resize", f"{iw}x{ih}^", "-gravity", "center", "-extent", f"{iw}x{ih}", ")",
        "-gravity", "center", "-compose", "Over", "-composite",
        "-fill", "none", "-stroke", GOLD, "-strokewidth", "2.5",
        "-draw", f"rectangle 2,2 {w-3},{h-3}",
        "-stroke", "rgba(11,27,23,0.45)", "-strokewidth", "1.5",
        "-draw", f"rectangle {border_px},{border_px} {w-border_px},{h-border_px}",
        out
    ])
    return out


def build_act3_assets():
    header = build_text_plate("act3_header.png", 980, 210, [
        "-gravity", "north",
        "-font", FONT_MONO, "-pointsize", "21", "-kerning", "5", "-fill", GOLD,
        "-annotate", "+0+4", "ACT 02  ·  CURATED TREASURE",
        "-font", FONT_CN, "-pointsize", "60", "-kerning", "4", "-fill", CREAM,
        "-annotate", "+0+46", "把心动，装裱成展",
        "-font", FONT_SANS, "-pointsize", "24", "-kerning", "1.5", "-fill", INK_MUTED,
        "-annotate", "+0+130", "Frame Every Moment Worth Keeping Forever",
    ])

    # Side parallax gallery prints (muted slightly so hero exhibition shines)
    p_left1 = build_framed_print(PHOTO_KYOTO, 320, 420, 14, "act3_l1.png")
    p_left2 = build_framed_print(PHOTO_CAFE, 320, 420, 14, "act3_l2.png")
    p_right1 = build_framed_print(PHOTO_AMALFI, 320, 420, 14, "act3_r1.png")
    p_right2 = build_framed_print(PHOTO_KYOTO, 320, 420, 14, "act3_r2.png")

    # Centerpiece Hero Exhibition Plate (680x960) with museum plaque below photo
    hero = os.path.join(ASSETS, "act3_hero_exhibit.png")
    hw, hh = 680, 960
    pw, ph = 612, 740
    run([
        "convert", "-size", f"{hw}x{hh}", "xc:none",
        # Outer dark velvet gallery frame + double gold rim
        "-fill", "#10241E", "-stroke", GOLD_BRIGHT, "-strokewidth", "3.5",
        "-draw", f"roundrectangle 4,4 {hw-5},{hh-5} 8,8",
        "-fill", "none", "-stroke", "rgba(215,180,106,0.45)", "-strokewidth", "1.2",
        "-draw", f"rectangle 14,14 {hw-15},{hh-15}",
        # Cream inner mat around photo
        "-fill", CREAM, "-stroke", "none",
        "-draw", f"rectangle 26,26 {hw-26},{26+ph+16}",
        # Hero photo (Alps morning light)
        "(", PHOTO_ALPS, "-resize", f"{pw}x{ph}^", "-gravity", "center", "-extent", f"{pw}x{ph}", ")",
        "-gravity", "north", "-geometry", "+0+34", "-compose", "Over", "-composite",
        # Gold badge properly anchored on top-right of photo (explicit canvas coords)
        "-gravity", "northwest",
        "-fill", "rgba(11,27,23,0.90)", "-stroke", GOLD_BRIGHT, "-strokewidth", "2",
        "-draw", f"roundrectangle {hw-232},48 {hw-48},94 6,6",
        *gold_star4(hw - 208, 71, r_out=10, r_in=3.4, color=GOLD_BRIGHT),
        "-stroke", "none", "-font", FONT_CN, "-pointsize", "24", "-fill", GOLD_BRIGHT,
        "-annotate", f"+{hw-188}+58", "馆藏珍品",
        # Museum plaque at bottom (vector diamond between 阿尔卑斯 and 晨光初照)
        "-gravity", "south",
        "-font", FONT_MONO, "-pointsize", "19", "-kerning", "3", "-fill", GOLD,
        "-annotate", "+0+114", "PLATE NO. 01  ·  2026.05.18",
        "-font", FONT_CN, "-pointsize", "40", "-kerning", "4", "-fill", CREAM,
        "-annotate", "-116+58", "阿尔卑斯",
        "-annotate", "+116+58", "晨光初照",
        *gold_diamond(hw // 2, hh - 80, r=5, color=GOLD),
        "-gravity", "south",
        "-font", FONT_SERIF, "-pointsize", "22", "-fill", INK_MUTED,
        "-annotate", "+0+24", "Swiss Alps  ·  Morning Light",
        hero
    ])

    footer = build_text_plate("act3_footer.png", 920, 96, [
        "-fill", "rgba(18,38,32,0.88)", "-stroke", "rgba(215,180,106,0.55)", "-strokewidth", "1.5",
        "-draw", "roundrectangle 10,8 910,88 8,8",
        "-stroke", "none", "-gravity", "center",
        "-font", FONT_CN, "-pointsize", "28", "-kerning", "2", "-fill", CREAM,
        "-annotate", "-175-12", "珍藏特展",
        "-annotate", "+112-12", "独立馆藏陈列与快速重温",
        *gold_diamond(375, 36, r=4.5, color=GOLD),
        "-gravity", "center",
        "-font", FONT_MONO, "-pointsize", "17", "-kerning", "2.5", "-fill", GOLD,
        "-annotate", "+0+22", "DEDICATED TREASURE SHOWCASE  ·  INSTANT REVISIT",
    ])
    return header, (p_left1, p_left2, p_right1, p_right2), hero, footer


def build_yearbook_volume(year_str, title_cn, subtitle_en, photos, out_name, is_hero=False):
    """Creates a hardbound editorial yearbook volume cover with spine lighting & gold foil typography."""
    bw, bh = (610, 840) if is_hero else (430, 600)
    out = os.path.join(ASSETS, out_name)
    if is_hero and len(photos) == 4:
        # 4-photo editorial collage cover (matches SwipePP's signature YearbookCollageCanvas!)
        p1, p2, p3, p4 = photos
        run([
            "convert", "-size", f"{bw}x{bh}", f"xc:{MAT_DARK}",
            # Top-left tall hero photo
            "(", p1, "-resize", "362x500^", "-gravity", "center", "-extent", "362x500", ")",
            "-gravity", "northwest", "-geometry", "+28+28", "-compose", "Over", "-composite",
            # Top-right stacked two photos
            "(", p2, "-resize", "184x244^", "-gravity", "center", "-extent", "184x244", ")",
            "-gravity", "northwest", "-geometry", "+398+28", "-compose", "Over", "-composite",
            "(", p3, "-resize", "184x248^", "-gravity", "center", "-extent", "184x248", ")",
            "-gravity", "northwest", "-geometry", "+398+280", "-compose", "Over", "-composite",
            # Bottom-left wide strip
            "(", p4, "-resize", "554x146^", "-gravity", "center", "-extent", "554x146", ")",
            "-gravity", "northwest", "-geometry", "+28+536", "-compose", "Over", "-composite",
            # Bottom protective gradient scrim for editorial typography
            "(", "-size", f"{bw}x340", "gradient:none-rgba(9,22,18,0.98)", ")",
            "-gravity", "south", "-compose", "Over", "-composite",
            # Book spine groove highlight on left
            "-fill", "rgba(255,255,255,0.12)", "-draw", f"rectangle 0,0 14,{bh}",
            "-fill", "rgba(0,0,0,0.40)", "-draw", f"rectangle 14,0 20,{bh}",
            # Outer gold foil border
            "-fill", "none", "-stroke", GOLD_BRIGHT, "-strokewidth", "3.5",
            "-draw", f"rectangle 2,2 {bw-3},{bh-3}",
            "-stroke", "rgba(215,180,106,0.45)", "-strokewidth", "1.2",
            "-draw", f"rectangle 16,16 {bw-17},{bh-17}",
            # Editorial gold-foil cover masthead
            "-stroke", "none", "-gravity", "southwest",
            "-font", FONT_MONO, "-pointsize", "20", "-kerning", "4", "-fill", GOLD,
            "-annotate", "+36+156", f"ANNUAL EDITION  ·  NO.{year_str}",
            "-font", FONT_SERIF, "-pointsize", "94", "-fill", CREAM,
            "-annotate", "+34+54", year_str,
            "-font", FONT_CN, "-pointsize", "30", "-kerning", "3", "-fill", GOLD_BRIGHT,
            "-annotate", "+36+22", f"{title_cn}   {subtitle_en}",
            out
        ])
    else:
        p0 = photos[0]
        run([
            "convert", "-size", f"{bw}x{bh}", f"xc:{MAT_DARK}",
            "(", p0, "-resize", f"{bw-36}x{bh-36}^", "-gravity", "center", "-extent", f"{bw-36}x{bh-36}", ")",
            "-gravity", "center", "-compose", "Over", "-composite",
            "(", "-size", f"{bw}x240", "gradient:none-rgba(9,22,18,0.94)", ")",
            "-gravity", "south", "-compose", "Over", "-composite",
            "-fill", "rgba(255,255,255,0.10)", "-draw", f"rectangle 0,0 12,{bh}",
            "-fill", "none", "-stroke", GOLD, "-strokewidth", "2.5",
            "-draw", f"rectangle 2,2 {bw-3},{bh-3}",
            "-stroke", "none", "-gravity", "southwest",
            "-font", FONT_MONO, "-pointsize", "16", "-kerning", "3", "-fill", GOLD,
            "-annotate", "+26+104", f"VOLUME · {year_str}",
            "-font", FONT_SERIF, "-pointsize", "66", "-fill", CREAM,
            "-annotate", "+24+34", year_str,
            "-font", FONT_CN, "-pointsize", "22", "-fill", GOLD_BRIGHT,
            "-annotate", "+26+14", title_cn,
            out
        ])
    return out


def build_act4_assets():
    header = build_text_plate("act4_header.png", 980, 210, [
        "-gravity", "north",
        "-font", FONT_MONO, "-pointsize", "21", "-kerning", "5", "-fill", GOLD,
        "-annotate", "+0+4", "ACT 03  ·  YEARBOOK & ATLAS",
        "-font", FONT_CN, "-pointsize", "60", "-kerning", "4", "-fill", CREAM,
        "-annotate", "+0+46", "每一帧，皆成画报",
        "-font", FONT_SANS, "-pointsize", "24", "-kerning", "1.5", "-fill", INK_MUTED,
        "-annotate", "+0+130", "3D Annual Volumes  ·  Monthly Features  ·  Memory Atlas",
    ])
    book_left = build_yearbook_volume("2024", "山海远行", "ALPS", [PHOTO_ALPS], "act4_book_2024.png", is_hero=False)
    book_right = build_yearbook_volume("2025", "夏日蔚蓝", "AMALFI", [PHOTO_AMALFI], "act4_book_2025.png", is_hero=False)
    book_hero = build_yearbook_volume("2026", "流年画报", "12 MONTHS", [PHOTO_KYOTO, PHOTO_ALPS, PHOTO_AMALFI, PHOTO_CAFE], "act4_book_2026.png", is_hero=True)

    atlas_ribbon = build_text_plate("act4_atlas.png", 940, 128, [
        "-fill", "rgba(18,38,32,0.92)", "-stroke", GOLD, "-strokewidth", "2",
        "-draw", "roundrectangle 8,8 932,120 8,8",
        "-stroke", "none", "-gravity", "north",
        "-font", FONT_MONO, "-pointsize", "18", "-kerning", "4", "-fill", GOLD,
        "-annotate", "+0+24", "FOOTPRINT ATLAS  ·  MEMORY GEOGRAPHY",
        "-font", FONT_CN, "-pointsize", "30", "-kerning", "2", "-fill", CREAM,
        "-annotate", "-268+64", "京都 Kyoto",
        "-annotate", "+0+64", "阿尔卑斯 Alps",
        "-annotate", "+272+64", "阿马尔菲 Amalfi",
        *gold_diamond(334, 80, r=5, color=GOLD_BRIGHT),
        *gold_diamond(606, 80, r=5, color=GOLD_BRIGHT),
    ])
    return header, (book_left, book_right, book_hero), atlas_ribbon


def build_act5_assets():
    lockup = build_text_plate("act5_lockup.png", 980, 410, [
        "-gravity", "north",
        "-font", FONT_SERIF, "-pointsize", "118", "-kerning", "4", "-fill", CREAM,
        "-annotate", "+0+10", "SwipePP",
        "-font", FONT_CN, "-pointsize", "54", "-kerning", "6", "-fill", GOLD_BRIGHT,
        "-annotate", "-152+168", "删繁就简",
        "-annotate", "+152+168", "珍藏所爱",
        *gold_diamond(490, 200, r=7, color=GOLD_BRIGHT),
        "-gravity", "north",
        "-font", FONT_SERIF, "-pointsize", "30", "-kerning", "1", "-fill", CREAM,
        "-annotate", "+0+256", "Clean Effortlessly.  Treasure Beautifully.",
        "-font", FONT_MONO, "-pointsize", "20", "-kerning", "4", "-fill", GOLD,
        "-annotate", "+0+336", "CLEAN  ·  CURATE  ·  YEARBOOK  ·  PRIVATE VAULT",
    ])
    colophon = build_text_plate("act5_colophon.png", 860, 64, [
        "-gravity", "center", "-font", FONT_MONO, "-pointsize", "19", "-kerning", "5",
        "-fill", "rgba(215,180,106,0.72)", "-annotate", "+0+0",
        "EDITION 2026  ·  DESIGNED FOR PHOTO LOVERS"
    ])
    return lockup, colophon


def render_act1(bg, sunburst, medallion, rule, kicker, title_block, bottom_note, seal):
    """Act 1: Editorial Opening (5.4s, includes 0.4s overlap tail for xfade)."""
    dur = 5.4
    out = os.path.join(SCENES, "act1.mp4")
    # Smooth cubic ease-out helper in ffmpeg expr: 1-pow(1-clip((t-a)/d,0,1),3)
    fc = (
        f"[0:v]scale={W}:{H},format=rgba[bg];"
        # Slowly rotating golden sunburst behind center
        f"[1:v]format=rgba,rotate=t*0.10:c=none:ow=1400:oh=1400,"
        f"fade=t=in:st=0.0:d=1.2:alpha=1[sun];"
        f"[bg][sun]overlay=(W-w)/2:(H-h)/2-120:format=auto[s0];"
        # Top masthead kicker fades & glides down softly
        f"[2:v]format=rgba,fade=t=in:st=0.25:d=0.8:alpha=1[kick];"
        f"[s0][kick]overlay=(W-w)/2:'128 + 26*pow(1-clip((t-0.25)/0.9,0,1),3)':format=auto[s1];"
        # App Medallion rises gently into center-upper stage
        f"[3:v]format=rgba,fade=t=in:st=0.45:d=0.9:alpha=1[med];"
        f"[s1][med]overlay=(W-w)/2:'470 + 60*pow(1-clip((t-0.45)/1.0,0,1),3) - 6*sin(t*1.6)':format=auto[s2];"
        # Gold double rule wipes in smoothly
        f"[4:v]format=rgba,fade=t=in:st=0.95:d=0.6:alpha=1[rl];"
        f"[s2][rl]overlay=(W-w)/2:880:format=auto[s3];"
        # Main Title Block glides up
        f"[5:v]format=rgba,fade=t=in:st=1.05:d=0.95:alpha=1[ttl];"
        f"[s3][ttl]overlay=(W-w)/2:'926 + 52*pow(1-clip((t-1.05)/1.0,0,1),3)':format=auto[s4];"
        # Vermilion Seal stamps at t=2.15s with crisp settle
        f"[6:v]format=rgba,fade=t=in:st=2.12:d=0.14:alpha=1[sl];"
        f"[s4][sl]overlay=820:'948 - 28*pow(1-clip((t-2.12)/0.22,0,1),3)':enable='gte(t,2.10)':format=auto[s5];"
        # Bottom poetic subtitle enters gracefully right after seal stamp
        f"[7:v]format=rgba,fade=t=in:st=1.80:d=0.80:alpha=1[bot];"
        f"[s5][bot]overlay=(W-w)/2:'1640 + 24*pow(1-clip((t-1.80)/0.85,0,1),3)':format=auto,"
        f"format=yuv420p[vout]"
    )
    run([
        "ffmpeg", "-y",
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", bg,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", sunburst,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", kicker,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", medallion,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", rule,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", title_block,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", seal,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", bottom_note,
        "-filter_complex", fc,
        "-map", "[vout]", "-c:v", "libx264", "-preset", "veryfast", "-crf", "14",
        "-pix_fmt", "yuv420p", "-r", str(FPS), out
    ])
    print("Rendered Act 1:", out)
    return out


def render_act2(bg, header, bars, orbs, cards, stamps):
    """Act 2: Review Desk — Swipe Cleanup & Treasure (8.4s, local t=0 corresponds to global 5.0s)."""
    dur = 8.4
    out = os.path.join(SCENES, "act2.mp4")
    bar0, bar1, bar2, bar3 = bars
    orbs_idle, orbs_trash, orbs_treas = orbs
    card1, card2, card3 = cards
    st_trash, st_treas = stamps

    # Local timeline (global - 5.0s):
    # t=0.0..1.4: Card 1 enters & settles
    # t=1.4..2.35: Card 1 swipes UP with TRASH stamp (-7 deg), bar jumps to +18.4 MB
    # t=2.2..3.6: Card 2 rises to front & settles
    # t=3.6..4.55: Card 2 swipes UP with TRASH stamp (+6 deg), bar jumps to +42.7 MB
    # t=4.4..5.6: Card 3 (Kyoto) rises to front
    # t=5.6..7.1: Card 3 glides DOWN slightly into warm golden TREASURE stamp & glows!
    fc = (
        f"[0:v]scale={W}:{H},format=rgba[bg];"
        # Header glides in smoothly
        f"[1:v]format=rgba,fade=t=in:st=0.05:d=0.6:alpha=1[hdr];"
        f"[bg][hdr]overlay=(W-w)/2:'118 + 30*pow(1-clip(t/0.65,0,1),3)':format=auto[s0];"
        # Progress ruler + dynamic storage counter switching cleanly on each swipe
        f"[2:v]format=rgba,fade=t=in:st=0.15:d=0.45:alpha=1[b0];"
        f"[3:v]format=rgba[b1];"
        f"[4:v]format=rgba[b2];"
        f"[5:v]format=rgba[b3];"
        f"[s0][b0]overlay=(W-w)/2:334:enable='lt(t,1.90)':format=auto[s1a];"
        f"[s1a][b1]overlay=(W-w)/2:334:enable='between(t,1.90,4.10)':format=auto[s1b];"
        f"[s1b][b2]overlay=(W-w)/2:334:enable='between(t,4.10,6.10)':format=auto[s1c];"
        f"[s1c][b3]overlay=(W-w)/2:334:enable='gte(t,6.10)':format=auto[s1];"

        # CARD 3 (Kyoto — bottom of stack, rises cleanly to y=476, then glides down slightly at t=5.65 for TREASURE!)
        f"[8:v]format=rgba,fade=t=in:st=3.6:d=0.5:alpha=1[c3];"
        f"[s1][c3]overlay=(W-w)/2:"
        f"'506 - 30*clip((t-4.1)/0.65,0,1) + 46*(1-pow(1-clip((t-5.65)/0.65,0,1),3))':"
        f"enable='gte(t,3.6)':format=auto[s2];"

        # CARD 2 (Amalfi — rotate adds 60px top/bottom pad so y=416 aligns card top to 476; sits slightly tucked at 434 behind card 1)
        f"[7:v]format=rgba,"
        f"rotate='0.11*pow(clip((t-3.55)/0.80,0,1),2)':c=none:ow=860:oh=1080,"
        f"fade=t=in:st=1.4:d=0.45:alpha=1,"
        f"fade=t=out:st=4.05:d=0.40:alpha=1[c2];"
        f"[s2][c2]overlay=(W-w)/2:"
        f"'434 - 18*clip((t-1.95)/0.55,0,1) - 1080*pow(clip((t-3.55)/0.85,0,1),2.3)':"
        f"enable='between(t,1.4,4.50)':format=auto[s3];"

        # CARD 1 (Cafe — resting card top at 476 => overlay y=416; sweeps UP & fades out t=1.35..2.25)
        f"[6:v]format=rgba,"
        f"rotate='-0.12*pow(clip((t-1.35)/0.80,0,1),2)':c=none:ow=860:oh=1080,"
        f"fade=t=in:st=0.10:d=0.45:alpha=1,"
        f"fade=t=out:st=1.85:d=0.40:alpha=1[c1];"
        f"[s3][c1]overlay=(W-w)/2:"
        f"'416 + 32*pow(1-clip(t/0.55,0,1),3) - 1080*pow(clip((t-1.35)/0.85,0,1),2.3)':"
        f"enable='lt(t,2.30)':format=auto[s4];"

        # TRASH STAMP on Card 1 (t=1.35..2.10) & Card 2 (t=3.55..4.30)
        f"[9:v]format=rgba,split=2[st1a][st1b];"
        f"[st1a]fade=t=in:st=1.35:d=0.14:alpha=1,fade=t=out:st=1.85:d=0.25:alpha=1[st1];"
        f"[st1b]fade=t=in:st=3.55:d=0.14:alpha=1,fade=t=out:st=4.05:d=0.25:alpha=1[st2];"
        f"[s4][st1]overlay=(W-w)/2:'790 - 520*pow(clip((t-1.35)/0.85,0,1),2.2)':enable='between(t,1.35,2.15)':format=auto[s5a];"
        f"[s5a][st2]overlay=(W-w)/2:'790 - 520*pow(clip((t-3.55)/0.85,0,1),2.2)':enable='between(t,3.55,4.35)':format=auto[s5];"

        # TREASURE STAMP on Card 3 (t=5.70..8.40)
        f"[10:v]format=rgba,fade=t=in:st=5.70:d=0.22:alpha=1[str];"
        f"[s5][str]overlay=(W-w)/2:'860 + 24*pow(1-clip((t-5.70)/0.35,0,1),3)':enable='gte(t,5.68)':format=auto[s6];"

        # Bottom 3 Decision Seals lighting up cleanly in sync!
        f"[11:v]format=rgba,fade=t=in:st=0.2:d=0.5:alpha=1[oi];"
        f"[12:v]format=rgba[ot];"
        f"[13:v]format=rgba[of];"
        f"[s6][oi]overlay=(W-w)/2:1565:enable='lt(t,1.32)+between(t,2.25,3.52)+between(t,4.45,5.62)':format=auto[s7a];"
        f"[s7a][ot]overlay=(W-w)/2:1565:enable='between(t,1.32,2.25)+between(t,3.52,4.45)':format=auto[s7b];"
        f"[s7b][of]overlay=(W-w)/2:1565:enable='gte(t,5.62)':format=auto,"
        f"format=yuv420p[vout]"
    )
    run([
        "ffmpeg", "-y",
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", bg,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", header,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", bar0,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", bar1,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", bar2,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", bar3,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", card1,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", card2,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", card3,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", st_trash,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", st_treas,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", orbs_idle,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", orbs_trash,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", orbs_treas,
        "-filter_complex", fc,
        "-map", "[vout]", "-c:v", "libx264", "-preset", "veryfast", "-crf", "14",
        "-pix_fmt", "yuv420p", "-r", str(FPS), out
    ])
    print("Rendered Act 2:", out)
    return out


def render_act3(bg, sunburst, header, side_prints, hero_exhibit, footer):
    """Act 3: Curated Treasure Gallery with opposing parallax print columns & hero exhibition plate (6.4s)."""
    dur = 6.4
    out = os.path.join(SCENES, "act3.mp4")
    pl1, pl2, pr1, pr2 = side_prints
    fc = (
        f"[0:v]scale={W}:{H},format=rgba[bg];"
        f"[1:v]format=rgba,rotate=-t*0.07:c=none:ow=1400:oh=1400[sun];"
        f"[bg][sun]overlay=(W-w)/2:(H-h)/2:format=auto[s0];"
        # Left column drifts gently UP (dimmed 52% for gallery depth)
        f"[3:v]format=rgba,colorchannelmixer=aa=0.52[l1];"
        f"[4:v]format=rgba,colorchannelmixer=aa=0.52[l2];"
        f"[s0][l1]overlay=-120:'430 - 24*t':format=auto[s1a];"
        f"[s1a][l2]overlay=-120:'900 - 24*t':format=auto[s1b];"
        # Right column drifts gently DOWN
        f"[5:v]format=rgba,colorchannelmixer=aa=0.52[r1];"
        f"[6:v]format=rgba,colorchannelmixer=aa=0.52[r2];"
        f"[s1b][r1]overlay=880:'360 + 24*t':format=auto[s2a];"
        f"[s2a][r2]overlay=880:'830 + 24*t':format=auto[s2];"
        # Top header
        f"[2:v]format=rgba,fade=t=in:st=0.08:d=0.6:alpha=1[hdr];"
        f"[s2][hdr]overlay=(W-w)/2:'122 + 30*pow(1-clip(t/0.7,0,1),3)':format=auto[s3];"
        # Centerpiece Hero Exhibition Plate glides in cleanly + gentle floating breathing
        f"[7:v]format=rgba,fade=t=in:st=0.22:d=0.7:alpha=1[hero];"
        f"[s3][hero]overlay=(W-w)/2:'430 + 65*pow(1-clip((t-0.18)/0.85,0,1),3) - 10*sin(t*1.1)':format=auto[s4];"
        # Bottom exhibition plaque
        f"[8:v]format=rgba,fade=t=in:st=0.65:d=0.65:alpha=1[ftr];"
        f"[s4][ftr]overlay=(W-w)/2:'1560 + 34*pow(1-clip((t-0.65)/0.75,0,1),3)':format=auto,"
        f"format=yuv420p[vout]"
    )
    run([
        "ffmpeg", "-y",
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", bg,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", sunburst,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", header,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", pl1,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", pl2,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", pr1,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", pr2,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", hero_exhibit,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", footer,
        "-filter_complex", fc,
        "-map", "[vout]", "-c:v", "libx264", "-preset", "veryfast", "-crf", "14",
        "-pix_fmt", "yuv420p", "-r", str(FPS), out
    ])
    print("Rendered Act 3:", out)
    return out


def render_act4(bg, sunburst, header, books, atlas_ribbon):
    """Act 4: 3D Editorial Yearbook Volumes fanning open + Footprint Atlas ribbon (5.4s)."""
    dur = 5.4
    out = os.path.join(SCENES, "act4.mp4")
    b_left, b_right, b_hero = books
    fc = (
        f"[0:v]scale={W}:{H},format=rgba[bg];"
        f"[1:v]format=rgba,rotate=t*0.08:c=none:ow=1400:oh=1400[sun];"
        f"[bg][sun]overlay=(W-w)/2:(H-h)/2-40:format=auto[s0];"
        # Header
        f"[2:v]format=rgba,fade=t=in:st=0.05:d=0.6:alpha=1[hdr];"
        f"[s0][hdr]overlay=(W-w)/2:'122 + 28*pow(1-clip(t/0.65,0,1),3)':format=auto[s1];"
        # Left volume fans out smoothly to left with -9 deg editorial tilt
        f"[3:v]format=rgba,"
        f"rotate='-0.155*(1-pow(1-clip((t-0.25)/0.95,0,1),3))':c=none:ow=580:oh=720,"
        f"colorchannelmixer=aa=0.82,"
        f"fade=t=in:st=0.22:d=0.55:alpha=1[bl];"
        f"[s1][bl]overlay='250 - 250*(1-pow(1-clip((t-0.25)/0.95,0,1),3))':548:format=auto[s2];"
        # Right volume fans out smoothly to right with +9 deg tilt
        f"[4:v]format=rgba,"
        f"rotate='0.155*(1-pow(1-clip((t-0.30)/0.95,0,1),3))':c=none:ow=580:oh=720,"
        f"colorchannelmixer=aa=0.82,"
        f"fade=t=in:st=0.28:d=0.55:alpha=1[br];"
        f"[s2][br]overlay='250 + 250*(1-pow(1-clip((t-0.30)/0.95,0,1),3))':548:format=auto[s3];"
        # Centerpiece 2026 Collage Yearbook rises gracefully into hero focus
        f"[5:v]format=rgba,fade=t=in:st=0.12:d=0.65:alpha=1[bh];"
        f"[s3][bh]overlay=(W-w)/2:'472 + 56*pow(1-clip((t-0.12)/0.85,0,1),3) - 8*sin(t*1.3)':format=auto[s4];"
        # Footprint Atlas Ribbon slides up cleanly underneath
        f"[6:v]format=rgba,fade=t=in:st=0.95:d=0.65:alpha=1[atl];"
        f"[s4][atl]overlay=(W-w)/2:'1520 + 42*pow(1-clip((t-0.95)/0.75,0,1),3)':format=auto,"
        f"format=yuv420p[vout]"
    )
    run([
        "ffmpeg", "-y",
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", bg,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", sunburst,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", header,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", b_left,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", b_right,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", b_hero,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", atlas_ribbon,
        "-filter_complex", fc,
        "-map", "[vout]", "-c:v", "libx264", "-preset", "veryfast", "-crf", "14",
        "-pix_fmt", "yuv420p", "-r", str(FPS), out
    ])
    print("Rendered Act 4:", out)
    return out


def render_act5(bg, sunburst, medallion, rule, lockup, colophon):
    """Act 5: Grand Finale Brand Lockup + elegant fade-out (4.4s)."""
    dur = 4.4
    out = os.path.join(SCENES, "act5.mp4")
    fc = (
        f"[0:v]scale={W}:{H},format=rgba[bg];"
        f"[1:v]format=rgba,rotate=t*0.09:c=none:ow=1400:oh=1400[sun];"
        f"[bg][sun]overlay=(W-w)/2:(H-h)/2-140:format=auto[s0];"
        f"[2:v]format=rgba,fade=t=in:st=0.12:d=0.75:alpha=1[med];"
        f"[s0][med]overlay=(W-w)/2:'430 + 46*pow(1-clip((t-0.12)/0.85,0,1),3)':format=auto[s1];"
        f"[3:v]format=rgba,fade=t=in:st=0.45:d=0.6:alpha=1[rl];"
        f"[s1][rl]overlay=(W-w)/2:838:format=auto[s2];"
        f"[4:v]format=rgba,fade=t=in:st=0.52:d=0.8:alpha=1[lk];"
        f"[s2][lk]overlay=(W-w)/2:'888 + 44*pow(1-clip((t-0.52)/0.85,0,1),3)':format=auto[s3];"
        f"[5:v]format=rgba,fade=t=in:st=1.05:d=0.7:alpha=1[col];"
        f"[s3][col]overlay=(W-w)/2:1680:format=auto,"
        f"fade=t=out:st=3.65:d=0.75:color=#071310,"
        f"format=yuv420p[vout]"
    )
    run([
        "ffmpeg", "-y",
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", bg,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", sunburst,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", medallion,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", rule,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", lockup,
        "-loop", "1", "-t", str(dur), "-r", str(FPS), "-i", colophon,
        "-filter_complex", fc,
        "-map", "[vout]", "-c:v", "libx264", "-preset", "veryfast", "-crf", "14",
        "-pix_fmt", "yuv420p", "-r", str(FPS), out
    ])
    print("Rendered Act 5:", out)
    return out


def stitch_master(acts, wav_path):
    """Cross-dissolves all 5 acts seamlessly with xfade and muxes with 48kHz stereo AAC audio."""
    a1, a2, a3, a4, a5 = acts
    # Scene durations: 5.4, 8.4, 6.4, 5.4, 4.4 with 0.4s xfade overlaps => 5.0 + 8.0 + 6.0 + 5.0 + 4.4 = 28.4s -> trim to 28.0s
    fc = (
        "[0:v][1:v]xfade=transition=fade:duration=0.40:offset=5.00[v01];"
        "[v01][2:v]xfade=transition=smoothup:duration=0.40:offset=13.00[v02];"
        "[v02][3:v]xfade=transition=fade:duration=0.40:offset=19.00[v03];"
        "[v03][4:v]xfade=transition=fade:duration=0.40:offset=24.00,trim=duration=28.0,setpts=PTS-STARTPTS,format=yuv420p[vout]"
    )
    run([
        "ffmpeg", "-y",
        "-i", a1, "-i", a2, "-i", a3, "-i", a4, "-i", a5,
        "-i", wav_path,
        "-filter_complex", fc,
        "-map", "[vout]", "-map", "5:a",
        "-c:v", "libx264", "-profile:v", "high", "-level", "4.2",
        "-preset", "fast", "-crf", "16", "-pix_fmt", "yuv420p", "-r", str(FPS),
        "-c:a", "aac", "-b:a", "192k", "-ar", "48000",
        "-movflags", "+faststart", "-shortest",
        OUTPUT_MP4
    ])
    print("Final promo video ready:", OUTPUT_MP4)


def extract_preview_sheet():
    """Extracts 6 keyframes across all 5 acts into a 3x2 contact sheet for visual QA."""
    stamps = [2.6, 6.55, 11.4, 15.8, 21.6, 26.2]
    frames = []
    for idx, ts in enumerate(stamps):
        fp = os.path.join(WORK, f"qa_frame_{idx}.png")
        run([
            "ffmpeg", "-y", "-ss", str(ts), "-i", OUTPUT_MP4,
            "-frames:v", "1", "-vf", "scale=360:640", fp
        ])
        frames.append(fp)
    sheet = os.path.join(WORK, "qa_contact_sheet.png")
    cmd = ["ffmpeg", "-y"]
    for fp in frames:
        cmd += ["-i", fp]
    cmd += [
        "-filter_complex",
        "[0:v][1:v][2:v][3:v][4:v][5:v]concat=n=6:v=1:a=0,tile=3x2:margin=10:padding=10:color=#060D0B[out]",
        "-map", "[out]", "-frames:v", "1", sheet
    ]
    run(cmd)
    print("Generated QA contact sheet:", sheet)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--skip-assets", action="store_true")
    parser.add_argument("--skip-audio", action="store_true")
    parser.add_argument("--acts", default="1,2,3,4,5", help="Comma-separated act numbers to render")
    args = parser.parse_args()
    acts_to_render = {int(x.strip()) for x in args.acts.split(",") if x.strip()}

    ensure_dirs()
    bg = os.path.join(ASSETS, "bg_paper.png")
    sunburst = os.path.join(ASSETS, "sunburst.png")
    rule = os.path.join(ASSETS, "gold_rule.png")
    medallion = os.path.join(ASSETS, "app_medallion.png")
    seal_shi = os.path.join(ASSETS, "seal_shi.png")

    if not args.skip_assets:
        print("[1/4] Generating high-DPI editorial visual assets...")
        bg = build_background()
        sunburst = build_sunburst()
        rule = build_gold_rule()
        medallion = build_app_medallion()
        seal_shi = build_vermilion_seal("拾", "seal_shi.png")
        a1_assets = build_act1_assets()
        a2_assets = build_act2_assets()
        a3_assets = build_act3_assets()
        a4_assets = build_act4_assets()
        a5_assets = build_act5_assets()
    else:
        print("[1/4] Reusing existing visual assets...")
        a1_assets = (
            os.path.join(ASSETS, "act1_kicker.png"),
            os.path.join(ASSETS, "act1_title.png"),
            os.path.join(ASSETS, "act1_bottom.png"),
        )
        a2_assets = (
            os.path.join(ASSETS, "act2_header.png"),
            [os.path.join(ASSETS, f"act2_bar_{i}.png") for i in range(4)],
            (
                os.path.join(ASSETS, "act2_orbs_idle.png"),
                os.path.join(ASSETS, "act2_orbs_trash.png"),
                os.path.join(ASSETS, "act2_orbs_treas.png"),
            ),
            (
                os.path.join(ASSETS, "act2_card1.png"),
                os.path.join(ASSETS, "act2_card2.png"),
                os.path.join(ASSETS, "act2_card3.png"),
            ),
            (
                os.path.join(ASSETS, "stamp_trash.png"),
                os.path.join(ASSETS, "stamp_treasure.png"),
            ),
        )
        a3_assets = (
            os.path.join(ASSETS, "act3_header.png"),
            (
                os.path.join(ASSETS, "act3_l1.png"),
                os.path.join(ASSETS, "act3_l2.png"),
                os.path.join(ASSETS, "act3_r1.png"),
                os.path.join(ASSETS, "act3_r2.png"),
            ),
            os.path.join(ASSETS, "act3_hero_exhibit.png"),
            os.path.join(ASSETS, "act3_footer.png"),
        )
        a4_assets = (
            os.path.join(ASSETS, "act4_header.png"),
            (
                os.path.join(ASSETS, "act4_book_2024.png"),
                os.path.join(ASSETS, "act4_book_2025.png"),
                os.path.join(ASSETS, "act4_book_2026.png"),
            ),
            os.path.join(ASSETS, "act4_atlas.png"),
        )
        a5_assets = (
            os.path.join(ASSETS, "act5_lockup.png"),
            os.path.join(ASSETS, "act5_colophon.png"),
        )

    wav_path = os.path.join(WORK, "soundtrack.wav")
    if not args.skip_audio or not os.path.exists(wav_path):
        print("[2/4] Synthesizing 48kHz stereo ambient soundtrack & tactile SFX...")
        import build_audio
        build_audio.generate_audio(wav_path)
    else:
        print("[2/4] Reusing existing soundtrack.wav...")

    print("[3/4] Rendering requested 1080x1920 @ 60fps acts:", sorted(acts_to_render))
    act1 = render_act1(bg, sunburst, medallion, rule, a1_assets[0], a1_assets[1], a1_assets[2], seal_shi) if 1 in acts_to_render else os.path.join(SCENES, "act1.mp4")
    act2 = render_act2(bg, a2_assets[0], a2_assets[1], a2_assets[2], a2_assets[3], a2_assets[4]) if 2 in acts_to_render else os.path.join(SCENES, "act2.mp4")
    act3 = render_act3(bg, sunburst, a3_assets[0], a3_assets[1], a3_assets[2], a3_assets[3]) if 3 in acts_to_render else os.path.join(SCENES, "act3.mp4")
    act4 = render_act4(bg, sunburst, a4_assets[0], a4_assets[1], a4_assets[2]) if 4 in acts_to_render else os.path.join(SCENES, "act4.mp4")
    act5 = render_act5(bg, sunburst, medallion, rule, a5_assets[0], a5_assets[1]) if 5 in acts_to_render else os.path.join(SCENES, "act5.mp4")

    print("[4/4] Stitching master H.264 MP4 & extracting QA contact sheet...")
    stitch_master([act1, act2, act3, act4, act5], wav_path)
    extract_preview_sheet()


if __name__ == "__main__":
    main()

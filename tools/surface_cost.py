#!/usr/bin/env python3
"""Measure what the surface as fine as the window costs the graphics card, on a whole game: Submarine2D.

Usage:
    python tools/surface_cost.py                 # every case, about 1 minute
    python tools/surface_cost.py --no-compile    # skip the compilation of scenario.py
    python tools/surface_cost.py --json          # one JSON line per case instead of the table

The dive is stopped in the open water, in the cave and in front of the large enemy, the vsync off, in a window of 2, 4
and 5 times its 480 x 270 pixels, its surface virtual, then as fine as the window. After a warm-up, the median of 3
`stats` is kept: the time of the card for the whole frame (frameGpuMs), for the light image (lights2D.imageGpuMs) and
for the screen effects (screenEffects2D.gpuMs), in milliseconds. A case whose window the screen has no place for, or
that was hidden, has no row.
A card with little to do lowers its frequency, and the same work then takes more milliseconds: the game draws as many
frames as it can, close the other games. Compare the two surfaces of the same run, not two runs to the percent.
The card that draws is the one the screen is plugged in (Windows): its name is above the table, check it. To measure
the one of the processor, plug the screen in the motherboard. One window of the game opens; don't cover it.
"""
import argparse
import json
import os
import re
import statistics
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import scenario  # noqa: E402

PLACES = [("open water", 32), ("cave", 96), ("large enemy", 158)]
FACTORS = [2, 4, 5]
SURFACES = ["virtual", "window"]
SAMPLES = 3
STATS = "?stats fps frameGpuMs lights2D screenEffects2D"
# Asked to the game, never reached; below the second one, the window is hidden
FPS, HIDDEN_FPS = 3000, 30
FACTOR_TWEAK = "demo:submarine.window_factor"


def cases():
    return [(place, factor, surface) for place, _ in PLACES for factor in FACTORS for surface in SURFACES]


def steps():
    found = ["log GL.RENDERER 1"]
    for _, distance in PLACES:
        found += [f"scene Submarine2D {distance}", "wait-loaded", "time pause", "window vsync false"]
        for factor in FACTORS:
            found.append(f"tweak set {FACTOR_TWEAK} {factor}")
            for surface in SURFACES:
                # The statistics are those of the last second: nothing of the case before is left in them
                found += [f"window surface {surface}", "sleep:1.3", "?window"]
                for _ in range(SAMPLES):
                    found += [STATS, "sleep:0.35"]
        found += [f"tweak set {FACTOR_TWEAK} 0", "time resume"]
    return found


def answers(output, key):
    """The JSON answers of the steps that hold this key."""
    found = []
    for line in output.splitlines():
        start = line.find('{"')
        if start >= 0 and f'"{key}"' in line:
            found.append(json.loads(line[start:line.rfind("}") + 1]))
    return found


def card(output):
    match = re.search(r"GL RENDERER\s*:\s*(.+)", output)
    return match.group(1).strip() if match else "unknown card"


def rows(output):
    """One row by case, none for a window the screen has no place for or that is hidden."""
    windows = answers(output, "surfaceScale")
    samples = answers(output, "frameGpuMs")
    wanted = cases()
    if len(windows) != len(wanted) or len(samples) != SAMPLES * len(wanted):
        raise ValueError(f"expected {len(wanted)} windows and {SAMPLES * len(wanted)} samples, got {len(windows)} and "
                         f"{len(samples)}")
    found = []
    for index, (place, factor, surface) in enumerate(wanted):
        window = windows[index]
        if window["scaleFactor"] != factor or window["surfaceScale"] != (factor if surface == "window" else 1):
            continue
        part = samples[index * SAMPLES:(index + 1) * SAMPLES]
        if min(sample["fps"] for sample in part) < HIDDEN_FPS:
            continue
        found.append({"place": place, "factor": factor, "surface": surface,
                      "frameGpuMs": statistics.median(sample["frameGpuMs"] for sample in part),
                      "lightGpuMs": statistics.median(sample["lights2D"]["imageGpuMs"] for sample in part),
                      "effectsGpuMs": statistics.median(sample["screenEffects2D"]["gpuMs"] for sample in part)})
    return found


def table(found):
    lines = [f"{'place':12} {'window':>11} {'surface':>8} {'frame ms':>9} {'light ms':>9} {'effects ms':>10}"]
    for row in found:
        size = f"{480 * row['factor']}x{270 * row['factor']}"
        lines.append(f"{row['place']:12} {size:>11} {row['surface']:>8} {row['frameGpuMs']:9.3f} "
                     f"{row['lightGpuMs']:9.3f} {row['effectsGpuMs']:10.3f}")
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--no-compile", action="store_true", help="skip the compilation")
    parser.add_argument("--json", action="store_true", help="one JSON line per case")
    args = parser.parse_args()

    command = [sys.executable, os.path.join(scenario.ROOT, "tools", "scenario.py"), "--max-duration", "180",
               "-D", f"demo.fps={FPS}"]
    if args.no_compile:
        command.append("--no-compile")
    result = subprocess.run(command + steps(), cwd=scenario.ROOT, capture_output=True, text=True, encoding="utf-8",
                            errors="replace", timeout=400)
    try:
        found = rows(result.stdout)
    except ValueError as error:
        print(result.stdout[-3000:] + result.stderr[-1000:])
        raise SystemExit(str(error))
    if args.json:
        for row in found:
            print(json.dumps(dict(row, card=card(result.stdout))))
    else:
        print("Card: " + card(result.stdout))
        print(table(found))
        if len(found) < len(cases()):
            print(f"{len(cases()) - len(found)} case(s) left out: no place on the screen, or a hidden window")
    return result.returncode


if __name__ == "__main__":
    sys.exit(main())

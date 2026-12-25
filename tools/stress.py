#!/usr/bin/env python3
"""Measure the CPU time of Stress2D (the acceptance scene of the 2D batch) against fixed thresholds.

Usage:
    python tools/stress.py                     # every case, about 1 minute per game launch
    python tools/stress.py --case rect-16k     # only the cases whose name contains one of these words
    python tools/stress.py --json              # one JSON line per case instead of the table
    python tools/stress.py --list              # the cases and their thresholds, without launching the game
    python tools/stress.py --no-compile        # skip the compilation of scenario.py
    python tools/stress.py --repeat 5          # 5 game launches per case: median of the medians, spread reported

Each case is a mode of the scene (F cycles rectangles -> shapes -> mix -> svg -> culling -> svg-buttons -> particles, T draws the
SVG files in texture, culling not measured here), a number of objects N (K doubles the 1 000
of the start), a view (everything visible, or ~10 % visible with the main 2D camera zoomed x3.2) and a sort (O:
by state). The game runs with the vsync off and the batch in mode `orphan`; after a warm-up, 3 samples of `stats`
are taken 1.2 s apart and the median is compared with the thresholds of the case: renderCpuMs (CPU time of the
rendering per frame) and, when known, drawCallsPerFrame. The cases of one game launch share the mode, N and view
(sorted after unsorted). The thresholds are those of the user's machine: on another machine, only the draw calls
mean something. With --repeat N, each launch runs N times and the case is judged on the median of the N medians
(the lowest and highest medians are reported as the spread): a single launch can land on a slow plateau (JIT, GC).
Exit code: 0 if every case passes, 1 otherwise. A window of the game opens for each launch.
"""
import argparse
import json
import os
import statistics
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import scenario  # noqa: E402

KEYS = ["frameMs", "renderCpuMs", "drawCallsPerFrame", "batchFlushesPerFrame"]
STATS = "?stats " + " ".join(KEYS)
SAMPLES = 3
START_COUNT = 1000
ZOOM_10_PERCENT = 3.2
# Presses of F from the start of the scene for each mode, then the keys pressed in it (svg-trim: R trims and turns the
# ring of one coin in ten, built again at each frame; svg-texture: T draws the SVG files through their images in
# textures; svg-smil: N draws the animated files of the demo; svg-smil-geometry: N again, those that animate their
# geometry)
MODES = {"rectangles": (0, []), "shapes": (1, []), "mix": (2, []), "svg": (3, []), "svg-trim": (3, ["R"]),
         "svg-texture": (3, ["T"]), "svg-smil": (3, ["N"]), "svg-smil-geometry": (3, ["N", "N"]),
         "svg-buttons": (5, []), "particles": (6, [])}

# name, mode, doublings of N, ~10 % visible, sorted by state, max renderCpuMs, max drawCallsPerFrame (None: measured,
# not checked). Thresholds: measures of 2026-11-26 (median of 3 runs) + ~15 %; the 10 % cases have no bound of draw
# calls (they vary with the view: ~781 and ~6 350 calls)
CASES = [
    ("rect-16k", "rectangles", 4, False, False, 2.5, 8002),
    ("rect-16k-sorted", "rectangles", 4, False, True, 2.2, 4),
    ("rect-16k-10%", "rectangles", 4, True, False, 1.3, None),
    # 2026-12-25: 38.0 ms with the flash of the sprites (4 bytes more by vertex), 36.1 before: + ~10 %
    ("rect-128k", "rectangles", 7, False, False, 42.0, 64002),
    # Varies a lot between runs (21.6 to 28.0 ms, JIT and memory): the highest + ~15 %
    ("rect-128k-10%", "rectangles", 7, True, False, 32.0, None),
    ("shapes-16k", "shapes", 4, False, False, 5.7, 3),
    ("shapes-16k-10%", "shapes", 4, True, False, 2.6, 3),
    ("shapes-16k-sorted", "shapes", 4, False, True, 6.2, 3),
    ("mix-16k", "mix", 4, False, False, 3.6, 3005),
    ("mix-16k-sorted", "mix", 4, False, True, 3.4, 5),
    ("mix-16k-10%", "mix", 4, True, False, 2.2, None),
    ("mix-16k-10%-sorted", "mix", 4, True, True, 1.9, 5),
    # The static vertices of each SVG file on the GPU, each draw writes its table and one instance: one call per run of
    # draws of one file at one level, so unsorted (5 files in turn) one call per file drawn, sorted by state one per
    # file and level (19 calls measured: the levels follow the sizes on screen). Measures of 2026-12-17 (medians of
    # 5 runs: 1.19 ms, runs from 1.01 to 2.75; sorted 0.87 ms, up to 1.0; 10 %: 0.65 ms, up to 0.70): the highest + ~15 %
    # (a first run can land on a slower plateau). Sorted: at most 25 calls, a run of draws per file and level
    ("svg-1k", "svg", 0, False, False, 3.2, 1002),
    ("svg-1k-sorted", "svg", 0, False, True, 1.2, 25),
    ("svg-1k-10%", "svg", 0, True, False, 0.8, None),
    # The same with 100 coins whose dashed ring is trimmed and turns: 100 geometries built again at each frame (about
    # 0.13 ms each, the stroke outline through the tessellator) and rewritten in their ranges, each coin drawn in 3
    # pieces (200 calls more). Measures of 2026-12-17 (median of 5 runs: 13.1 ms, runs from 6.5 to 14.6): the
    # highest + ~15 %
    ("svg-1k-trim", "svg-trim", 0, False, False, 16.8, 1202),
    # The same files drawn through their images in textures: one call for the page of the atlas (76 shared images),
    # 2 for the counters of the scene. Measure of 2026-12-18 (median of 3 runs: 0.31 ms, runs from 0.31 to 0.31; the
    # vector case 0.33 ms the same day): the highest + ~15 %, rounded up
    ("svg-1k-texture", "svg-texture", 0, False, False, 0.4, 3),
    # The animated files of the demo (N: spinner, pulse, dots, orbit), each renderer playing its animations: the
    # timeline advanced and evaluated, the handles composed again, at each frame; one call per file drawn, as svg-1k.
    # Measure of 2026-12-18 (medians of 3 runs: 0.9 and 1.0 ms, runs of 0.9 to 1.3, the pose of a node holding its
    # stroke width and the lengths of its shape too): the median + ~20 %
    ("svg-1k-smil", "svg-smil", 0, False, False, 1.2, 1002),
    # The files that animate their geometry (N twice: dots that bounce, rings that grow, a ring whose dash grows:
    # cy, r, stroke-width, stroke-dasharray), the geometry of each renderer built again and its range rewritten at
    # each frame (about 45 microseconds per file; the draw calls vary with the time of the animations: about 1 335).
    # Measure of 2026-12-18 (median of 3 runs: 45.3 ms, runs of 45.1 to 48.1): the highest + ~10 %, rounded up
    ("svg-1k-smil-geometry", "svg-smil-geometry", 0, False, False, 53.0, None),
    # 1 000 buttons of one SVG style (gui-button in texture, nine-slice), their states mixed, the hover moving: one
    # renderer by look and width shared by the buttons, one image by look, the nine parts of every button in one call
    # (2 for the counters). Measure of 2026-12-19 (median of 3 runs: 0.95 ms, runs of 0.9 to 1.0): the highest + ~15 %
    ("svg-1k-buttons", "svg-buttons", 0, False, False, 1.2, 3),
    # About 32 000 particles alive, ten emitters in one call (2 for the counters): what the rendering costs, the
    # simulation is in the tick. Measure of 2026-12-25 (median of 3 runs: 0.17 ms, runs of 0.16 to 0.18): + a margin
    ("particles-32k", "particles", 5, False, False, 0.3, 3),
]


def case_dict(case):
    name, mode, doublings, zoomed, sort, max_ms, max_calls = case
    return {"case": name, "mode": mode, "n": START_COUNT << doublings, "visible": "10%" if zoomed else "all",
            "sorted": sort, "maxRenderCpuMs": max_ms, "maxDrawCalls": max_calls}


def launch_steps(mode, doublings, zoomed, sorts):
    steps = ["scene Stress2D", "wait-loaded", "window vsync false", "batch mode orphan"]
    presses, keys = MODES[mode]
    for _ in range(presses):
        steps += ["input key F", "sleep:0.3"]
    for key in keys:
        steps += ["input key " + key, "sleep:0.3"]
    for _ in range(doublings):
        steps += ["input key K", "sleep:0.2"]
    if zoomed:
        steps += ["camera main2D zoom %s" % ZOOM_10_PERCENT]
    steps.append("sleep:2")
    sorted_now = False
    for sort in sorts:
        if sort != sorted_now:
            steps += ["input key O", "sleep:1"]
            sorted_now = sort
        for _ in range(SAMPLES):
            steps += ["sleep:1.2", STATS]
    return steps


def stats_lines(output):
    found = []
    for line in output.splitlines():
        start = line.find('{"')
        if start >= 0 and '"renderCpuMs"' in line:
            found.append(json.loads(line[start:line.rfind("}") + 1]))
    return found


def run_launch(cases, compile_sources):
    """Launches the game once for the cases (same mode, N and view); one row of medians per case."""
    _, mode, doublings, zoomed, _, _, _ = cases[0]
    sorts = [case[4] for case in cases]
    command = [sys.executable, os.path.join(scenario.ROOT, "tools", "scenario.py")]
    if not compile_sources:
        command.append("--no-compile")
    command += launch_steps(mode, doublings, zoomed, sorts)
    result = subprocess.run(command, cwd=scenario.ROOT, capture_output=True, text=True, encoding="utf-8",
                            errors="replace", timeout=900)
    found = stats_lines(result.stdout)
    if len(found) != SAMPLES * len(cases):
        print(result.stdout[-3000:] + result.stderr[-1000:])
        raise SystemExit("expected %d samples of stats, got %d" % (SAMPLES * len(cases), len(found)))
    rows = []
    for index, case in enumerate(cases):
        part = found[index * SAMPLES:(index + 1) * SAMPLES]
        row = case_dict(case)
        for key in KEYS:
            row[key] = statistics.median(sample.get(key, 0) for sample in part)
        row["samplesRenderCpuMs"] = [sample.get("renderCpuMs", 0) for sample in part]
        rows.append(row)
    return rows


def combine_runs(runs):
    """One row from the rows of the same case in several launches: median of each key, spread of renderCpuMs."""
    row = dict(runs[0])
    for key in KEYS:
        row[key] = statistics.median(run[key] for run in runs)
    medians = [run["renderCpuMs"] for run in runs]
    row["runsRenderCpuMs"] = medians
    row["minRenderCpuMs"] = min(medians)
    row["maxRunRenderCpuMs"] = max(medians)
    row.pop("samplesRenderCpuMs", None)
    if len(runs) == 1:
        row["samplesRenderCpuMs"] = runs[0]["samplesRenderCpuMs"]
    return judge(row)


def judge(row):
    """Sets row["pass"] from the thresholds of the case."""
    passed = row["maxRenderCpuMs"] is None or row["renderCpuMs"] <= row["maxRenderCpuMs"]
    if row["maxDrawCalls"] is not None:
        passed = passed and row["drawCallsPerFrame"] <= row["maxDrawCalls"]
    row["pass"] = passed
    return row


def print_table(rows):
    print(f"{'case':18} {'n':>7} {'cpu ms':>7} {'spread':>13} {'max':>6} {'calls':>7} {'max':>6} {'frame ms':>8}"
          "  result")
    for row in rows:
        max_ms = "" if row["maxRenderCpuMs"] is None else f"{row['maxRenderCpuMs']:.1f}"
        max_calls = "" if row["maxDrawCalls"] is None else row["maxDrawCalls"]
        checked = row["maxRenderCpuMs"] is not None or row["maxDrawCalls"] is not None
        spread = f"{row['minRenderCpuMs']:.1f}-{row['maxRunRenderCpuMs']:.1f}"
        print(f"{row['case']:18} {row['n']:7} {row['renderCpuMs']:7.2f} {spread:>13} {max_ms:>6} "
              f"{row['drawCallsPerFrame']:7.0f} {max_calls:>6} {row['frameMs']:8.2f}  "
              + (("PASS" if row["pass"] else "FAIL") if checked else "-"))


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--case", nargs="+", help="only the cases whose name contains one of these words")
    parser.add_argument("--json", action="store_true", help="one JSON line per case")
    parser.add_argument("--list", action="store_true", help="print the cases and their thresholds, run nothing")
    parser.add_argument("--no-compile", action="store_true", help="skip the compilation")
    parser.add_argument("--repeat", type=int, default=1, help="game launches per case (median of the medians)")
    args = parser.parse_args()
    if args.repeat < 1:
        parser.error("--repeat must be at least 1")

    cases = [case for case in CASES if not args.case or any(word in case[0] for word in args.case)]
    if not cases:
        print("no case matches; the cases: " + ", ".join(case[0] for case in CASES))
        return 1
    if args.list:
        for case in cases:
            print(json.dumps(case_dict(case)))
        return 0

    # One game launch per mode, N and view, unsorted cases first
    launches = {}
    for case in cases:
        launches.setdefault((case[1], case[2], case[3]), []).append(case)
    rows = []
    compile_sources = not args.no_compile
    for group in launches.values():
        group.sort(key=lambda case: case[4])
        runs = []
        for _ in range(args.repeat):
            runs.append(run_launch(group, compile_sources))
            compile_sources = False
        group_rows = [combine_runs([run[index] for run in runs]) for index in range(len(group))]
        rows += group_rows
        if args.json:
            for row in group_rows:
                print(json.dumps(row))
            sys.stdout.flush()

    if not args.json:
        print_table(rows)
    return 0 if all(row["pass"] for row in rows) else 1


if __name__ == "__main__":
    sys.exit(main())

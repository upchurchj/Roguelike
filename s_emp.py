"""s_emp.py - empirical survival from BOT-SUMMARY deathFloors histograms."""
import glob, re, sys

N, Q, GAMMA = 99, 0.25, 2.0
SPIKES = {33: 4.0, 66: 4.0, 99: 4.0}

def targets():
    raw = [((i / N) ** GAMMA - ((i - 1) / N) ** GAMMA) * SPIKES.get(i, 1.0)
           for i in range(1, N + 1)]
    s = sum(raw); a = [r / s for r in raw]
    S, out = 1.0, []
    for ai in a:
        S *= Q ** ai; out.append(S)
    return out

def hist(path):
    d = {}
    with open(path, errors='ignore') as f:
        for line in f:
            if 'BOT-SUMMARY deathFloors' in line:
                for tok in line.split('deathFloors', 1)[1].split():
                    fl, _, n = tok.partition(':')
                    if fl.isdigit() and n.isdigit():
                        d[int(fl)] = int(n)
                break
    return d

T = targets()
for path in sys.argv[1:] or sorted(glob.glob('bot_arm_*.log')):
    d = hist(path)
    total = sum(d.values())
    if not total:
        print(f"{path}: no deathFloors line"); continue
    print(f"\n=== {path}  n={total} ===")
    print(f"{'fl':>4} {'reach':>6} {'S_emp':>7} {'S_tgt':>7} {'gap_pp':>7}")
    for fl in (10, 20, 25, 28, 29, 30, 31, 32, 33, 34, 35, 36, 40, 50, 66, 99):
        reach = sum(n for f, n in d.items() if f >= fl)
        S = reach / total
        print(f"{fl:>4} {reach:>6} {S:>7.3f} {T[fl-1]:>7.3f} {(S-T[fl-1])*100:>7.1f}")
    first = next((fl for fl in range(1, N + 1)
                  if sum(n for f, n in d.items() if f >= fl) / total
                  < T[fl-1] - 0.10), None)
    print(f"  first floor >10pp below target: {first}")

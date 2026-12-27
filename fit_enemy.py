"""fit_enemy.py - required vs actual enemy scaling, calibrated on measured k."""
import math, sys
from collections import defaultdict

N, Q, GAMMA = 99, 0.25, 2.0
SPIKES = {33: 4.0, 66: 4.0, 99: 4.0}

def shares():
    raw = [((i / N) ** GAMMA - ((i - 1) / N) ** GAMMA) * SPIKES.get(i, 1.0)
           for i in range(1, N + 1)]
    s = sum(raw)
    return [r / s for r in raw]

def logit(p):
    p = min(max(p, 1e-6), 1 - 1e-6)
    return math.log(p / (1 - p))

def fnum(tok):
    return float(''.join(c for c in tok if c.isdigit() or c in '.+-'))

def load(path):
    rows = defaultdict(lambda: defaultdict(list))
    for line in open(path, errors='ignore'):
        if 'FLOORSTAT' not in line:
            continue
        d = {}
        for t in line.split():
            if '=' in t:
                k, v = t.split('=', 1)
                d[k] = v
        if 'floor' not in d:
            continue
        try:
            fl = int(fnum(d['floor']))
        except ValueError:
            continue
        if not fl:
            continue
        rows[fl]['n'].append(1)
        for k in ('atk', 'max', 'eAtk', 'eHp'):
            if k in d:
                try:
                    rows[fl][k].append(fnum(d[k]))
                except ValueError:
                    pass
    return rows

def main(path):
    rows = load(path)
    stat = {}
    for fl, r in rows.items():
        n = len(r['n'])
        if n:
            stat[fl] = dict(n=n, **{k: (sum(r[k]) / n if r[k] else 0.0)
                                    for k in ('atk', 'max', 'eAtk', 'eHp')})
    floors = sorted(stat)
    print(f"{len(floors)} floors parsed, runs on floor 1: {stat[floors[0]]['n']}")

    pts = []
    for fl in floors:
        if fl + 1 not in stat:
            continue
        h = 1.0 - stat[fl + 1]['n'] / stat[fl]['n']
        if not (0.0 < h < 1.0):
            continue
        s = stat[fl]
        M = s['atk'] * s['max'] / (s['eHp'] * s['eAtk'])
        if M > 0:
            pts.append((math.log(M), logit(1.0 - h), fl))
    if len(pts) < 3:
        print("not enough floors with 0 < hazard < 1"); return

    mx = sum(p[0] for p in pts) / len(pts)
    my = sum(p[1] for p in pts) / len(pts)
    k = (sum((p[0] - mx) * (p[1] - my) for p in pts)
         / sum((p[0] - mx) ** 2 for p in pts))
    c = my - k * mx
    print(f"k = {k:.2f}  intercept = {c:.2f}  ({len(pts)} floors: "
          + " ".join(str(p[2]) for p in pts) + ")\n")

    a = shares()
    print(f"{'fl':>4} {'n':>4} {'M_act':>7} {'M_tgt':>7} {'scale':>6} "
          f"{'eHp_act':>8} {'eHp_tgt':>8} {'eAtk_act':>8} {'eAtk_tgt':>8}")
    scales = []
    for fl in floors:
        s = stat[fl]
        M = s['atk'] * s['max'] / (s['eHp'] * s['eAtk'])
        p_t = Q ** a[fl - 1]
        M_t = math.exp((logit(p_t) - c) / k)
        ratio = M_t / M if M > 0 else float('nan')
        scales.append((fl, ratio))
        if fl <= 6 or fl % 3 == 0:
            print(f"{fl:>4} {s['n']:>4} {M:>7.3f} {M_t:>7.3f} {ratio:>6.2f} "
                  f"{s['eHp']:>8.0f} {s['eHp'] * math.sqrt(ratio):>8.0f} "
                  f"{s['eAtk']:>8.0f} {s['eAtk'] * math.sqrt(ratio):>8.0f}")

    print("\nenemy-product growth, 5-floor blocks (actual vs target-permitted):")
    for lo in range(1, max(floors) - 4, 5):
        seg = [(f, r) for f, r in scales if lo <= f < lo + 5 and f in stat]
        if len(seg) < 5:
            continue
        f0, f1 = seg[0][0], seg[-1][0]
        p0 = stat[f0]['eHp'] * stat[f0]['eAtk']
        p1 = stat[f1]['eHp'] * stat[f1]['eAtk']
        g = math.log(p1 / p0) / (f1 - f0) * 100
        print(f"  floors {lo:>2}-{lo+4:<2} enemyProduct +{g:5.1f}%/fl   "
              f"mean scale {sum(r for _, r in seg) / len(seg):.2f}")

if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "bot_v3_baseline.log")

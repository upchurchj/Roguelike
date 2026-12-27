"""growth.py - growth-rate diagnosis from a log with FLOORSTAT lines."""
import math, sys
from collections import defaultdict

N, Q, GAMMA = 99, 0.25, 2.0
FIELDS = ('lvl', 'hp', 'max', 'atk', 'def', 'eAtk', 'eHp', 'eDef', 'cnt')

def load(path):
    rows = defaultdict(lambda: defaultdict(list))
    for line in open(path, errors='ignore'):
        if 'FLOORSTAT' not in line:
            continue
        d = {}
        for tok in line.split():
            if '=' in tok:
                k, v = tok.split('=', 1)
                d[k] = v
        if 'floor' not in d:
            continue
        fl = int(d['floor'])
        rows[fl]['n'].append(1)
        for k in FIELDS:
            if k in d:
                try:
                    rows[fl][k].append(float(d[k]))
                except ValueError:
                    pass
    return rows

def avg(v):
    return sum(v) / len(v) if v else float('nan')

def main(path):
    rows = load(path)
    runs = len(rows[1]['n']) if 1 in rows else 0
    if not runs:
        print(f"{path}: no FLOORSTAT lines"); return

    floors = sorted(f for f in rows if rows[f]['n'])
    pts = []
    prev = None
    print(f"{'fl':>4} {'n':>4} {'atk':>7} {'hp':>6} {'eAtk':>7} {'eHp':>8} {'cnt':>5} "
          f"{'TTK':>6} {'TTD':>6} {'dgr':>6} {'g_atk':>7} {'g_eHp':>7}")
    for fl in floors:
        r = rows[fl]
        n = len(r['n'])
        atk, hp, defn = avg(r['atk']), avg(r['max']), avg(r['def'])
        eatk, ehp, cnt = avg(r['eAtk']), avg(r['eHp']), avg(r['cnt'])
        edef = avg(r['eDef'])
        ttk = ehp / max(1.0, atk - edef)
        ttd = hp / max(1.0, eatk)
        fights = max(1.0, round(cnt * 0.5))
        danger = ttk / ttd * fights
        ga = ge = float('nan')
        if prev:
            ga = (math.log(atk / prev[0])) * 100
            ge = (math.log(ehp / prev[1])) * 100
        prev = (atk, ehp)
        if fl <= 40 or fl % 10 == 0:
            print(f"{fl:>4} {n:>4} {atk:>7.0f} {hp:>6.0f} {eatk:>7.0f} {ehp:>8.0f} "
                  f"{cnt:>5.0f} {ttk:>6.2f} {ttd:>6.2f} {danger:>6.2f} "
                  f"{ga:>7.2f} {ge:>7.2f}")
        # hazard from reach counts
        nxt = len(rows[fl + 1]['n']) if (fl + 1) in rows else 0
        h = 1.0 - nxt / n if n else 0.0
        if 0.0 < h < 1.0:
            x = math.log(atk * hp / max(1.0, ehp * eatk))
            y = math.log((1.0 - h) / h)
            pts.append((x, y, fl))

    if len(pts) >= 3:
        mx = sum(p[0] for p in pts) / len(pts)
        my = sum(p[1] for p in pts) / len(pts)
        k = (sum((p[0] - mx) * (p[1] - my) for p in pts)
             / sum((p[0] - mx) ** 2 for p in pts))
        print(f"\nlogit-clear vs ln(atk*hp/(eHp*eAtk)): slope k = {k:.2f} "
              f"({len(pts)} floors with 0<h<1)")

    print("\nexcess growth the target allows, (gamma-1)/(k(i-1)), k=4:")
    for fl in (5, 10, 20, 30, 50, 99):
        print(f"  floor {fl:>3}: {100 * (GAMMA - 1) / (4.0 * (fl - 1)):.2f}%/floor")

if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "bot_v3_baseline.log")

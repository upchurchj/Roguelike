"""retune_enemy.py - required enemy curve + fit of current scaling form."""
import math, sys
from collections import defaultdict

N, Q, GAMMA = 99, 0.25, 2.0
SPIKES = {33: 4.0, 66: 4.0, 99: 4.0}

def fnum(tok):
    return float(''.join(c for c in tok if c.isdigit() or c in '.+-'))

def shares():
    raw = [((i / N) ** GAMMA - ((i - 1) / N) ** GAMMA) * SPIKES.get(i, 1.0)
           for i in range(1, N + 1)]
    s = sum(raw); return [r / s for r in raw]

def logit(p):
    p = min(max(p, 1e-6), 1 - 1e-6); return math.log(p / (1 - p))

def load(path):
    rows = defaultdict(lambda: defaultdict(list))
    for line in open(path, errors='ignore'):
        if 'FLOORSTAT' not in line: continue
        d = dict(t.split('=', 1) for t in line.split()[1:] if '=' in t)
        if 'floor' not in d: continue
        fl = int(fnum(d['floor']))
        if not fl: continue
        rows[fl]['n'].append(1.0)
        for k in ('atk', 'max', 'eAtk', 'eHp'):
            if k in d: rows[fl][k].append(fnum(d[k]))
    return {fl: dict(n=len(r['n']), **{k: sum(r[k]) / len(r['n'])
            for k in ('atk', 'max', 'eAtk', 'eHp')}) for fl, r in rows.items() if r['n']}

def wlstsq(X, y, w):
    m = len(X[0])
    A = [[sum(w[i] * X[i][a] * X[i][b] for i in range(len(X))) for b in range(m)]
         for a in range(m)]
    B = [sum(w[i] * X[i][a] * y[i] for i in range(len(X))) for a in range(m)]
    for i in range(m):
        p = max(range(i, m), key=lambda r: abs(A[r][i]))
        A[i], A[p] = A[p], A[i]; B[i], B[p] = B[p], B[i]
        if abs(A[i][i]) < 1e-12: return None
        for r in range(i + 1, m):
            f = A[r][i] / A[i][i]
            for c in range(i, m): A[r][c] -= f * A[i][c]
            B[r] -= f * B[i]
    x = [0.0] * m
    for i in range(m - 1, -1, -1):
        x[i] = (B[i] - sum(A[i][c] * x[c] for c in range(i + 1, m))) / A[i][i]
    return x

def fit_hp(fl, y, w):
    best = None
    for e in [0.25 + 0.01 * t for t in range(250)]:
        X = [[1.0, f ** e] for f in fl]
        c = wlstsq(X, y, w)
        if not c: continue
        sse = sum(w[i] * (y[i] - c[0] - c[1] * fl[i] ** e) ** 2 for i in range(len(fl)))
        if best is None or sse < best[0]: best = (sse, c[0], c[1], e)
    return best

def fit_atk(fl, y, w):
    X = [[1.0, f - 1.0, (f - 1.0) ** 2] for f in fl]
    c = wlstsq(X, y, w)
    return c

def main(path):
    st = load(path); floors = sorted(st)
    a = shares(); pts = []
    for fl in floors:
        if fl + 1 not in st: continue
        h = 1.0 - st[fl + 1]['n'] / st[fl]['n']
        if not (0 < h < 1): continue
        s = st[fl]
        pts.append((math.log(s['atk'] * s['max'] / (s['eHp'] * s['eAtk'])),
                    logit(1 - h)))
    mx = sum(p[0] for p in pts) / len(pts); my = sum(p[1] for p in pts) / len(pts)
    k = sum((p[0] - mx) * (p[1] - my) for p in pts) / sum((p[0] - mx) ** 2 for p in pts)
    c = my - k * mx
    print(f"k={k:.2f}  c={c:.2f}  ({len(pts)} floors)\n")

    print(f"{'fl':>4} {'n':>4} {'scale':>6} {'eHp_act':>8} {'eHp_need':>9} "
          f"{'eAtk_act':>8} {'eAtk_need':>9}")
    need = {}
    for fl in floors:
        s = st[fl]
        M = s['atk'] * s['max'] / (s['eHp'] * s['eAtk'])
        M_t = math.exp((logit(Q ** a[fl - 1]) - c) / k)
        sc = M_t / M
        need[fl] = (s['eHp'] / math.sqrt(sc), s['eAtk'] / math.sqrt(sc))
        if fl <= 6 or fl % 3 == 0:
            print(f"{fl:>4} {s['n']:>4.0f} {sc:>6.2f} {s['eHp']:>8.0f} "
                  f"{need[fl][0]:>9.0f} {s['eAtk']:>8.0f} {need[fl][1]:>9.0f}")

    fl = [f for f in floors if st[f]['n'] >= 20 and 6 <= f <= 34]
    w = [st[f]['n'] for f in fl]
    print("\nfit to current shape, weighted by runs:")
    for name, ys in (("eHp ACTUAL", [st[f]['eHp'] for f in fl]),
                     ("eHp NEEDED", [need[f][0] for f in fl])):
        sse, base, coeff, e = fit_hp([float(f) for f in fl], ys, w)
        print(f"  {name:11s} base={base:7.1f} coeff={coeff:8.2f} exp={e:.2f}")
    for name, ys in (("eAtk ACTUAL", [st[f]['eAtk'] for f in fl]),
                     ("eAtk NEEDED", [need[f][1] for f in fl])):
        cc = fit_atk([float(f) for f in fl], ys, w)
        print(f"  {name:11s} base={cc[0]:6.1f} perFloor={cc[1]:6.2f} quad={cc[2]:6.3f}")

if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "bot_v3_baseline.log")

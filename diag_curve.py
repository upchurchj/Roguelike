"""diag_curve.py - empirical survival vs target, plus atk/eAtk growth rates."""
import glob, sys
from collections import defaultdict

N, Q, GAMMA = 99, 0.25, 2.0
SPIKES = {33: 4.0, 66: 4.0, 99: 4.0}

def targets():
    raw = [((i / N) ** GAMMA - ((i - 1) / N) ** GAMMA) * SPIKES.get(i, 1.0)
           for i in range(1, N + 1)]
    s = sum(raw)
    a = [r / s for r in raw]
    S, Ss, Hs = 1.0, [], []
    for ai in a:
        Hs.append(1 - Q ** ai)
        S *= Q ** ai
        Ss.append(S)
    return Ss, Hs

def kv(line):
    d = {}
    for tok in line.split()[1:]:
        if '=' in tok:
            k, v = tok.split('=', 1)
            d[k] = v
    return d

def num(d, k, default=0.0):
    try:
        return float(d[k])
    except (KeyError, ValueError):
        return default

def load(path):
    reach = defaultdict(int)
    atk, eatk, ehp = (defaultdict(float) for _ in range(3))
    with open(path, errors='ignore') as f:
        for line in f:
            if not line.startswith('FLOORSTAT'):
                continue
            d = kv(line)
            fl = int(num(d, 'floor'))
            reach[fl] += 1
            atk[fl] += num(d, 'atk')
            eatk[fl] += num(d, 'eAtk')
            ehp[fl] += num(d, 'eHp')
    return reach, atk, eatk, ehp

def main(paths):
    S_t, H_t = targets()
    for path in paths:
        reach, atk, eatk, ehp = load(path)
        runs = reach.get(1, 0)
        if not runs:
            print(f"\n{path}: no FLOORSTAT lines - stale log, re-run the test")
            continue
        print(f"\n=== {path}  runs={runs} ===")
        print(f"{'fl':>4} {'S_emp':>7} {'S_tgt':>7} {'h_emp%':>7} {'h_tgt%':>7} "
              f"{'atk':>9} {'eAtk':>9} {'eHp':>10} {'g_atk%':>8} {'g_eAtk%':>8}")
        prev = None
        for fl in range(1, N + 1):
            r = reach.get(fl, 0)
            if not r:
                break
            S = r / runs
            h = 1 - reach.get(fl + 1, 0) / r
            a_m = atk[fl] / r
            e_m = eatk[fl] / r
            hp_m = ehp[fl] / r
            g_a = g_e = float('nan')
            if prev:
                if prev[0]:
                    g_a = (a_m / prev[0] - 1) * 100
                if prev[1]:
                    g_e = (e_m / prev[1] - 1) * 100
            prev = (a_m, e_m)
            print(f"{fl:>4} {S:>7.3f} {S_t[fl-1]:>7.3f} {h*100:>7.3f} "
                  f"{H_t[fl-1]*100:>7.3f} {a_m:>9.0f} {e_m:>9.0f} {hp_m:>10.0f} "
                  f"{g_a:>8.2f} {g_e:>8.2f}")

if __name__ == "__main__":
    files = sys.argv[1:] or sorted(glob.glob('bot_arm_*.log'))
    main(files)

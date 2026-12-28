#!/usr/bin/env python3
# agg_flat.py -- per-floor table from bot log, flat damage formula (+ K column),
# plus XP/level-stall diagnosis. Pure stdlib.
# Usage: python3 agg_flat.py [build/bot.log] [K=11.5]
import re, sys, statistics as st
from collections import defaultdict, Counter

LOG = sys.argv[1] if len(sys.argv) > 1 else "build/bot.log"
K   = float(sys.argv[2]) if len(sys.argv) > 2 else 11.5
OUT = "build/floorstats_flat.csv"
CAP = 15.0   # = GameBalance.LIFESTEAL_HEAL_CAP_PERCENT

TOK = re.compile(r'([A-Za-z_][A-Za-z0-9_]*)=([^\s]+)')

def kv(line):
    d = {}
    for k, v in TOK.findall(line):
        try:
            d[k] = float(v) if any(c in v for c in '.eE') else int(v)
        except ValueError:
            d[k] = v
    return d

fl = defaultdict(list)   # floor -> FLOORSTAT dicts
fi = defaultdict(list)   # floor -> FIGHTSTAT dicts
deaths = Counter()
killers = defaultdict(Counter)

with open(LOG, errors='replace') as fh:
    for line in fh:
        if 'FLOORSTAT' in line:
            d = kv(line)
            if isinstance(d.get('floor'), (int, float)):
                fl[int(d['floor'])].append(d)
        elif 'FIGHTSTAT' in line:
            d = kv(line)
            if isinstance(d.get('floor'), (int, float)):
                fi[int(d['floor'])].append(d)
        elif 'BOT' in line:
            d = kv(line)
            if str(d.get('died', '')).lower() not in ('false', '0', '', 'none') and str(d.get('killer', '-')) not in ('-', '', 'None'):
                f = d.get('floor')
                if isinstance(f, (int, float)):
                    deaths[int(f)] += 1
                    k = d.get('killer')
                    if k:
                        killers[int(f)][k] += 1

def med(rows, key):
    xs = [r[key] for r in rows if isinstance(r.get(key), (int, float))]
    return float(st.median(xs)) if xs else float('nan')

allf = sorted(fl)
if not allf:
    print("No FLOORSTAT lines found in %s" % LOG)
    sys.exit(1)

hdr = ("fl  n   lvl   H    atk  def  eAtk  eDef  dFlt  dHyp   h     q   "
       "rhoF  rhoH  empD/rd  deaths haz%")
print(hdr)
print("-" * len(hdr))
if K <= 0:
    print("NOTE: MITIGATION_K=0 -> dHyp/rhoH are nan (hyperbolic model inactive); use dFlt/rhoF")

out_rows = []
prev_lvl = None
stall_ranges = []
stall_start = None

for f in allf:
    R = fl[f]
    n = len(R)
    H    = med(R, 'max')
    atk  = med(R, 'atk')
    dfn  = med(R, 'def')
    dodge= med(R, 'dodge')
    ls   = med(R, 'ls')
    eAtk = med(R, 'eAtk')
    eDef = med(R, 'eDef')
    eHp  = med(R, 'eHp')
    lvl  = med(R, 'lvl')

    d_flat = max(1.0, eAtk - 0.5 * dfn)
    d_hyp  = max(1.0, eAtk * K / (K + 0.5 * dfn)) if K > 0 else float('nan')
    p_dmg  = max(1.0, atk - 0.5 * eDef)
    h      = min(CAP / 100.0 * H, p_dmg * ls / 100.0) if ls > 0 else 0.0
    q      = max(0.05, 1.0 - dodge / 100.0)
    rhoF   = (q * d_flat / h) if h > 0 else float('inf')
    rhoH   = (q * d_hyp  / h) if h > 0 else float('inf')

    F = fi[f]
    dt  = sum(r['dmgTaken'] for r in F if isinstance(r.get('dmgTaken'), (int, float)))
    rnd = sum(r['rounds']  for r in F if isinstance(r.get('rounds'),  (int, float)))
    emp = (dt / rnd) if rnd else float('nan')

    dth = deaths.get(f, 0)
    haz = 100.0 * dth / n if n else 0.0

    print("%3d %4d %5.1f %4.0f %4.0f %4.0f %5.0f %5.0f %5.1f %5.1f %5.1f %4.2f "
          "%5.2f %5.2f %8.1f %6d %5.1f"
          % (f, n, lvl, H, atk, dfn, eAtk, eDef, d_flat, d_hyp, h, q,
             rhoF, rhoH, emp, dth, haz))

    out_rows.append(dict(floor=f, n=n, lvl=lvl, H=H, atk=atk, defn=dfn,
                         eAtk=eAtk, eDef=eDef, eHp=eHp, dodge=dodge, ls=ls,
                         d_flat=d_flat, d_hyp=d_hyp, h=h, q=q,
                         rho_flat=rhoF, rho_hyp=rhoH, emp_dmg_round=emp,
                         deaths=dth, hazard_pct=haz,
                         fights=len(F), fights_per_run=len(F) / n if n else 0))

    # level-freeze runs (median lvl identical to previous floor)
    if prev_lvl is not None and lvl == prev_lvl:
        if stall_start is None:
            stall_start = f - 1
    else:
        if stall_start is not None:
            stall_ranges.append((stall_start, f - 1, prev_lvl))
            stall_start = None
    prev_lvl = lvl
if stall_start is not None:
    stall_ranges.append((stall_start, allf[-1], prev_lvl))

with open(OUT, 'w') as fh:
    keys = list(out_rows[0].keys())
    fh.write(",".join(keys) + "\n")
    for r in out_rows:
        fh.write(",".join(str(r[k]) for k in keys) + "\n")

print("\nwrote %s (%d floors, max floor reached %d)"
      % (OUT, len(out_rows), max(allf)))

print("\n== Level-freeze runs (median lvl unchanged across floors) ==")
if stall_ranges:
    for a, b, L in stall_ranges:
        if b > a:
            print("  floors %d-%d: lvl %.0f  (%d floors)" % (a, b, L, b - a + 1))
else:
    print("  none")

print("\n== XP vs threshold ==")
def T(L): return 30 * (L - 1) ** 2  # ExperienceSystem.calculateExperienceThreshold
print(" lvl   XP to next")
for L in range(10, 26):
    print("%4d %12d" % (L, T(L)))

print("\n== Est XP income vs threshold per floor ==")
print(" fl  lvl  thr(lvl+1)  fights/run  estXP/fl   fl-to-next-lvl")
MEAN_XP = 22.2  # mean EnemyType xpReward over regulars (base); x1.00 (level-1) after e425105
for r in out_rows:
    f = r['floor']
    if f < 5 or f > 60:
        continue
    lvl = r['lvl']
    if lvl != lvl:
        continue
    est = r['fights_per_run'] * (MEAN_XP * 1.00 + 10.0 * f)
    nxt = T(int(round(lvl)) + 1)
    fpl = nxt / est if est > 0 else float('nan')
    print("%3d %5.1f %12d %10.2f %10.0f %12.1f"
          % (f, lvl, nxt, r['fights_per_run'], est, fpl))

print("\n== Top killers by floor (top 3 per floor with deaths) ==")
for f in sorted(killers):
    top = killers[f].most_common(3)
    print("  floor %2d: %s" % (f, ", ".join("%s x%d" % (k, c) for k, c in top)))

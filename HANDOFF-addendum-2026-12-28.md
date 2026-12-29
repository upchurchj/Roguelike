# Knightlight — addendum to handoff v2 (2026-12-28, later session)

v2 itself lives in chat only; HANDOFF.md on disk is the tracked 2026-12-25 version (HEAD 5adc6c3 era).
This addendum records what changed after v2. HEAD b24f686, branch in sync.

## Closed: hazard table (§5)
- awk verified against floorstats_flat.csv: only the floor table has NF=17; f99 n=82 d=4 haz=4.9% (CSV hazard_pct 4.878); floors 50-99 contiguous, no gaps.
- Binned: f50-59 0.24% (7/2908), f60-69 0.95% (26/2740), f70-79 2.35% (56/2384), f80-89 3.94% (68/1726), f90-99 5.49% (57/1039).
- 214/292 floor-50 reachers die by f99; 78 clear (= pooled clears). Gentle decelerating ramp, no wall. Peak 7.6% at f92; f96-98 dip is noise.

## Withdrawn: k bootstrap (3.01 vs 4.82)
- Neither number exists anywhere: tracked files, git history (-S search), untracked build/*.py, HANDOFF.md.bak, _attic, .backup-batch6, apply-fixes*.sh, LOG.log. Only matches were buildozer comments and floor-9 h=4.82 in floorstats_flat.csv (coincidence; hazard_pct there is 0).
- No fitting method reproduces them. Reproducible replacements on build/agg.q034.postlvl.all.txt:
  - Weibull MLE: k~5.00 (f>=1), 6.59 (f>=50), 6.96 (f>=60), 8.23 (f>=70). Across 8 aggregates: 3.88-6.26 / 5.67-6.89 / 6.48-7.19 / 7.54-8.65.
  - Binned hazard log-log slope+1: 6.69 (all 5 bins), 5.59 (f60-99). Per-decade slopes 8.14, 6.29, 4.11, 2.96.
- Low-floor fits unstable (only 5 early deaths); quote f>=50. The bootstrap item is withdrawn, not carried.

## Corrected: REST_HEAL_PCT / KILL_HEAL_PCT (§6)
- Both are 0.0 in every current-era run. "Never measured" is wrong: both were swept pre-alignment in bot_arm_rest*/kill*/loot*/exp* (~261 lines each, old header without armorMult, all cleared=0/100, deaths f30-40).
- Directional, single run per setting, n=100, old era only: killHeal 0->0.20 mean death floor 30.43->40.09 (+32%); restHeal 0->1.00 30.9->34.2 (+11%); lootQ 0->100 30.37->32.22 (marginal); expMult 1.0->2.0 31.57->31.13 (flat). Rest arm carries noFloorHeal=yes.
- Rest/kill healing remains unmeasured in the current era; still a new lever.

## Inventory: bot_arm_*.log (~49 untracked root logs)
- Old-era sweeps: armor 1.5/2.0, atkproxy, combo a/b/c, dodge77, lsCap 4-100, lsChance100, scale_hp/atk, spend 003/102/120, rest/kill/loot/exp, forge, baseline.
- Not current data; do not pool with q034/postlvl/quad logs.

## Still open
- Dose-response kink -0.33->-0.34: unproven, irrelevant unless retuning. If retuning: re-baseline from 78/300.
- Early-death killers cover 3 of 5 deaths (f6 WOLF, f8 CLown+ZOMBIE_M; f4 and f14 have no killer line).

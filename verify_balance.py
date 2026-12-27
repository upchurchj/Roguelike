"""verify_balance.py — checks the target curve and the document's claims.
Pure stdlib. Run: python3 verify_balance.py
"""
N, Q, GAMMA, K, P1, G = 99, 0.25, 2.0, 4.0, 15.0, 0.044
SPIKES = {33: 4.0, 66: 4.0, 99: 4.0}

def raw_weights(gamma=GAMMA, spikes=SPIKES):
    return [((i / N) ** gamma - ((i - 1) / N) ** gamma) * spikes.get(i, 1.0)
            for i in range(1, N + 1)]

def weights(gamma=GAMMA, spikes=SPIKES):
    raw = raw_weights(gamma, spikes)
    s = sum(raw)
    return [a / s for a in raw]

def clearance(i, **kw):                       # S(i): probability of reaching floor i
    return Q ** sum(weights(**kw)[:i])

def hazard(i, **kw):                          # per-floor death rate
    return 1.0 - Q ** weights(**kw)[i - 1]

def e_star(i, cumulative=True, **kw):
    p = clearance(i, **kw) if cumulative else Q ** weights(**kw)[i - 1]
    return ((1 - p) / p) ** (1.0 / K)

def power(i):
    return P1 * (1 + G) ** (i - 1)

FLOORS = (1, 25, 32, 33, 50, 65, 66, 75, 99)

def table(**kw):
    print(f"{'floor':>5} {'S':>9} {'haz%':>7} {'E*cum':>7} {'E*flr':>7} {'P':>8}")
    for i in FLOORS:
        print(f"{i:>5} {clearance(i, **kw):>9.5f} {hazard(i, **kw) * 100:>7.3f} "
              f"{e_star(i, **kw):>7.3f} {e_star(i, cumulative=False, **kw):>7.3f} "
              f"{power(i):>8.1f}")

def checks():
    print("-- document's own claims --")
    q1 = Q ** (1 / 99)
    print(f"  Q^(1/99)      = {q1:.5f}    doc 0.98610")
    print(f"  E* per floor  = {((1 - q1) / q1) ** 0.25:.4f}    doc 0.344 (text: 0.35)")
    p_doc = Q ** (5 / 103)
    print(f"  Q^(5/103)     = {p_doc:.4f}    doc 0.9349 -> death {1 - p_doc:.1%}")
    print("  -> doc pairs 0.9349 with 'death 9.5%'; those two disagree (6.5%)")

    print("\n  model-derived boss weight (the old script hard-coded 5/103):")
    for g, sp, label in ((1.0, {}, "gamma=1, no spikes"),
                         (1.0, {33: 4., 66: 4., 99: 4.}, "gamma=1 + spikes"),
                         (2.0, {}, "gamma=2, no spikes"),
                         (2.0, {33: 4., 66: 4., 99: 4.}, "gamma=2 + spikes")):
        raw = raw_weights(g, sp)
        w99 = raw[-1] / sum(raw)
        print(f"    {label:20s} rawsum {sum(raw):.4f}  w99 {w99:.5f}  "
              f"death {1 - Q ** w99:.2%}")
    print(f"    raw weight sum (gamma=2 + spikes) = {sum(raw_weights()):.4f}  doc 1.1206")

    print("\n-- floor 25 (doc: E*=0.208, hazard 0.31%) --")
    print(f"  per floor, no spikes : hazard {hazard(25, gamma=2.0, spikes={}) * 100:.3f}%"
          f"  E* {e_star(25, cumulative=False, gamma=2.0, spikes={}):.3f}")
    print(f"  per floor, w/ spikes : hazard {hazard(25) * 100:.3f}%"
          f"  E* {e_star(25, cumulative=False):.3f}")
    print(f"  cumulative           : S {clearance(25):.5f}"
          f"  E* {e_star(25):.3f}")
    print("  -> the doc's E* column is per-floor; 0.289 reproduces, 0.208 does not,")
    print("     and 0.31% matches no convention")

    print("\n-- spikes, gamma=2 --")
    print(f"  boss clear {Q ** weights()[-1]:.4f} -> death {hazard(99):.2%}  (doc 9.5%)")
    print(f"  floor 50 per-floor hazard {hazard(50):.3%}  (doc 1.24%)")
    print(f"  (old script printed 1-S(50) = {1 - clearance(50):.2%}: cumulative, not hazard)")

def monotone_report():
    S, out = 1.0, []
    for a in weights():
        S *= Q ** a
        out.append(S)
    bad = [i for i in range(1, N) if out[i] >= out[i - 1]]
    print("  violations:", bad or "none", f"  S(99)={out[-1]:.6f} (must equal {Q})")

def run_count():
    print("\n-- measurement cost (95% CI) --")
    for p, delta in ((0.98, 0.01), (0.972, 0.01), (0.50, 0.05)):
        n = (1.96 / delta) ** 2 * p * (1 - p)
        print(f"  p={p:<6} +-{delta:<5} -> n={n:7.0f} reaching runs"
              f"  ({n / Q:8.0f} full runs at Q={Q})")

if __name__ == "__main__":
    checks()
    print()
    table()
    monotone_report()
    run_count()

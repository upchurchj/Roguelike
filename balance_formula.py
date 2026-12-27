"""balance_formula.py - closed-form target table from the risk budget."""
import math
N, Q, P1, G, K = 99, 0.25, 15.0, 0.044, 4.0
SPIKES = {33: 4.0, 66: 4.0, 99: 4.0}

def shares(gamma=2.0, spikes=None):
    m = spikes or {}
    raw = [((i / N) ** gamma - ((i - 1) / N) ** gamma) * m.get(i, 1.0)
           for i in range(1, N + 1)]
    s = sum(raw)
    return [r / s for r in raw]

def E(ai, k=K):
    return (Q ** (-ai) - 1.0) ** (1.0 / k)

def power(i):
    return P1 * (1 + G) ** (i - 1)

def table(k=K, spikes=SPIKES, floors=(1, 10, 25, 33, 50, 66, 75, 99)):
    a = shares(2.0, spikes)
    print(f"{'floor':>5} {'a_i':>9} {'p*':>8} {'h%':>7} {'E*':>7} {'P':>8} {'D':>9}")
    for i in floors:
        ai = a[i - 1]
        p = Q ** ai
        print(f"{i:>5} {ai:>9.5f} {p:>8.5f} {(1-p)*100:>7.3f} "
              f"{E(ai,k):>7.3f} {power(i):>8.1f} {power(i)*E(ai,k):>9.1f}")

def rule_check(k=K):
    a = shares(2.0, None)
    print("\nexcess enemy scaling ln(E_i/E_{i-1}) vs (gamma-1)/(k(i-1/2))")
    for i in (5, 10, 25, 50, 75, 99):
        exact = math.log(E(a[i - 1], k) / E(a[i - 2], k))
        print(f"  floor {i:>3}: exact {exact:.5f}   approx {1/(k*(i-0.5)):.5f}")

def spike_sizing(k=K):
    print("\nrisk-share multiplier m -> difficulty multiplier m^(1/k)")
    for m in (2, 4, 8, 16):
        print(f"  m={m:>3} -> x{m ** (1/k):.3f}")

if __name__ == "__main__":
    table()
    rule_check()
    spike_sizing()

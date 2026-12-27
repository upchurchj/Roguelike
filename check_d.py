"""check_d.py - boss-spike dips, corrected difference rule, monotone option."""
import math
N, Q, P1, G, K = 99, 0.25, 15.0, 0.044, 4.0
SPIKES = {33: 4.0, 66: 4.0, 99: 4.0}

def units(spikes):
    return [(2 * i - 1) * (spikes or {}).get(i, 1.0) for i in range(1, N + 1)]

def shares(spikes):
    u = units(spikes)
    return [x / sum(u) for x in u]

def E(a, k=K):
    return (Q ** (-a) - 1.0) ** (1.0 / k)

def D(i, a, k=K):
    return P1 * (1 + G) ** (i - 1) * E(a[i - 1], k)

a = shares(SPIKES)
Ds = [D(i + 1, a) for i in range(N)]

print("floors around each boss")
for b in (33, 66):
    for i in (b - 1, b, b + 1):
        print(f"  {i:>3} D={Ds[i-1]:>8.1f}")
print("\nD decreases on steps:", [(i + 1) for i in range(1, N) if Ds[i] < Ds[i - 1]])

print("\ndifference rule: exact vs (g-1)/(k(i-1))")
for i in (5, 10, 25, 50, 99):
    print(f"  {i:>3}: exact {math.log((2*i-1)/(2*i-3))/K:.5f}"
          f"   approx {1/(K*(i-1)):.5f}")

clamped = [max(Ds[:i + 1]) for i in range(N)]
print(f"\nrunning-max clamp: D(34) {Ds[33]:.1f} -> {clamped[33]:.1f},"
      f" D(67) {Ds[66]:.1f} -> {clamped[66]:.1f}")
print("clamped violations:", [i + 1 for i in range(1, N) if clamped[i] < clamped[i - 1]] or "none")

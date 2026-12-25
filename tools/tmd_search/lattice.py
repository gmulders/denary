"""Find where a walk around a circle comes close to a target, after Lefevre.

The points p_i = i*alpha mod m, for i = 0, 1, 2, ..., walk around a circle of
circumference m in steps of alpha. We want to know how close the first n of
them come to a target t from above, which is min over i < n of
(p_i - t) mod m, and which i gets there.

Placing the points one by one would take n steps, and n is often in the
billions. Instead we use the three-distance theorem: however many points are
placed, they cut the circle into gaps of at most three different lengths. At
some stages there are only two lengths, x and y, and then the picture is
simple. There are u gaps of length x, and each runs from some point i to the
point i + v. There are v gaps of length y, and each runs from some point j to
the point j - u.

Going from one such stage to the next is a step of Euclid's algorithm on x
and y. When x > y, the next u points split every x-gap into a gap of length
x - y and a gap of length y. When y > x, the next v points split every y-gap
into a gap of length x and a gap of length y - x. So we never place the
points. We run Euclid on the gap lengths, and follow only the gap that holds
t. On the way we keep d, the distance from t up to the right end of that gap,
and the index of the point at that end. The number of steps grows with the
number of digits of n, not with n itself.

A small example, with m = 10 and alpha = 3, so the points are 0, 3, 6, 9, 2,
5, 8, 1, 4, 7:

- Points 0 and 1, at 0 and 3, leave a gap of 3 and a gap of 7. So x = 3,
  y = 7, u = 1 and v = 1.
- y > x, so the next point, at 6, splits the gap of 7 into 3 and 4. Now
  x = 3, y = 4, u = 2 and v = 1.
- y > x again, and the next point, at 9, splits the gap of 4 into 3 and 1.
  Now x = 3, y = 1, u = 3 and v = 1.
- x > y, so the next three points, at 2, 5 and 8, split each gap of 3 into
  2 and 1. Now x = 2, y = 1, u = 3 and v = 4, and seven points are placed.

Take t = 7 and n = 7. At first t lies in the gap from 3 to 10, 3 below its
end. The point at 6 leaves it in the gap from 6 to 10, still 3 below the end.
The point at 9 leaves it in the gap from 6 to 9, 2 below the end. The point
at 8 leaves it in the gap from 6 to 8, 1 below the end. Seven points are
placed now, so the walk stops: the closest of the first seven lies 1 above t,
at 8, which is point 6.

Everything is integer arithmetic on a fixed scale, so there is no rounding
anywhere in here. The caller folds its own approximation error into the
threshold it passes to `points_below`.
"""

from __future__ import annotations


def closest_above(alpha: int, t: int, n: int, m: int) -> tuple[int, int]:
    """Return (d, r): a lower bound d on min over 0 <= i < n of (i*alpha - t) mod m,
    and the index r of the point that sits d above t.

    The walk stops at the first two-length configuration that holds at least
    n points, so d is the exact minimum over that configuration and therefore
    at most the minimum over the first n points. When r < n, point r is one
    of the first n, so d is exactly their minimum. When r >= n the true
    minimum over the first n points is strictly larger than d.
    """
    if n < 1:
        raise ValueError("need at least one point")
    alpha %= m
    t %= m
    if alpha == 0 or n == 1 or t == 0:
        return (-t) % m, 0

    x, y = alpha, m - alpha
    u = v = 1
    # A gap includes its right end and not its left, so a target sitting
    # exactly on a point has distance 0 to it. With two points, 0 and alpha,
    # the x-gap runs from 0 to alpha and the y-gap from alpha to m. In the
    # code, left is the index of the point at the left end of our gap.
    if t <= alpha:
        in_x, d, left = True, alpha - t, 0
    else:
        in_x, d, left = False, m - t, 1

    while u + v < n and x != y:
        if x > y:
            # Each step takes y off x and adds u points. It is allowed while x
            # stays above y and while the configuration still has fewer than n
            # points, so we can take all of those steps at once.
            k = min((x - 1) // y, (n - v - 1) // u)
            if in_x:
                # Our x-gap runs from point left to point left + v. The new
                # point in it lies y before its right end, so it splits into a
                # front part of length x - y and a back part of length y. As
                # long as d >= y, t lies in the front part, which is again an
                # x-gap, and d shrinks by y. The first time d < y, t lies in the
                # back part, a y-gap that starts at the new point, and the
                # x-steps after that no longer touch it.
                stays = min(k, d // y)
                d -= stays * y
                if stays < k:
                    left += u + v + stays * u
                    in_x = False
            x -= k * y
            v += k * u
        else:
            k = min((y - 1) // x, (n - u - 1) // v)
            if not in_x:
                # Our y-gap runs from point left to point left - u. The new
                # point in it, left + v, lies x after its left end, so it
                # splits into an x-gap at the front and a y-gap of length
                # y - x at the back. As long as d < y - x, t lies in the back
                # part, which starts at the new point, so left moves on by v.
                # The first time d >= y - x, t lies in the x-gap, and d
                # shrinks by y - x.
                stays = min(k, (y - d - 1) // x)
                left += stays * v
                if stays < k:
                    d -= y - stays * x - x
                    in_x = True
            y -= k * x
            u += k * v

    r = left + v if in_x else left - u
    if x == y:
        # alpha * (u + v) is a multiple of m, so the points repeat with period
        # u + v and the smallest index at this position is r mod the period.
        r %= u + v
    return d, r


def points_below(alpha: int, t: int, n: int, m: int, bound: int) -> list[tuple[int, int]]:
    """Return every (i, (i*alpha - t) mod m) with i < n whose distance is below bound.

    Uses `closest_above` to prune: a block whose lower bound is already at or
    past the threshold holds nothing, and the rest is split in half until it is
    small enough to look at directly.
    """
    out: list[tuple[int, int]] = []
    alpha %= m
    t %= m
    _collect(alpha, t, n, m, bound, 0, out)
    return out


def _collect(alpha: int, t: int, n: int, m: int, bound: int, base: int, out: list) -> None:
    d, _ = closest_above(alpha, t, n, m)
    if d >= bound:
        return
    if n <= 64:
        for i in range(n):
            dist = (i * alpha - t) % m
            if dist < bound:
                out.append((base + i, dist))
        return
    half = n // 2
    _collect(alpha, t, half, m, bound, base, out)
    # The second half is the same walk started half steps later, so it is
    # a walk of n - half points from 0, with the target moved back by
    # half steps.
    _collect(alpha, (t - half * alpha) % m, n - half, m, bound, base + half, out)


def selftest(trials: int = 20000, seed: int = 1) -> None:
    """Compare both functions with brute force on small random instances."""
    import random

    rng = random.Random(seed)
    for trial in range(trials):
        m = rng.randint(2, 400)
        n = rng.randint(1, 120)
        alpha = rng.randint(0, m - 1)
        t = rng.randint(0, m - 1)
        # Every seventh trial takes an awkward step: 0, the smallest steps
        # forward and back, or a step that brings the points round again
        # after two or three. Every eleventh puts t exactly on a point.
        if trial % 7 == 0:
            alpha = rng.choice([0, 1, m - 1, m // 2, m // 3 if m > 2 else 1])
        if trial % 11 == 0:
            t = (rng.randint(0, n - 1) * alpha) % m
        dists = [(i * alpha - t) % m for i in range(n)]
        best = min(dists)
        d, r = closest_above(alpha, t, n, m)
        assert d <= best, (m, n, alpha, t, d, best)
        assert (r * alpha - t) % m == d, (m, n, alpha, t, d, r)
        if r < n:
            assert d == best, (m, n, alpha, t, d, best, r)
        bound = rng.randint(0, m)
        want = [(i, dist) for i, dist in enumerate(dists) if dist < bound]
        got = sorted(points_below(alpha, t, n, m, bound))
        assert got == want, (m, n, alpha, t, bound, got, want)
    print(f"lattice selftest: {trials} trials ok")


if __name__ == "__main__":
    selftest()

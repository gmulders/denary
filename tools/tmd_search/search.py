"""Search parts of a domain for arguments whose true result lies closest to a
rounding boundary.

The search works on runs of consecutive decimal128 arguments,
x_i = (c0 + i) * 10^ex, inside one decade. For each argument it looks at
g(i) = 2|f(x_i)|/u, the result counted in halves of u, the unit in its last
place. At an even whole number the true value is a decimal128 number, which
is where the directed modes must decide. At an odd whole number it is a tie,
which is where the nearest modes must decide. Over a short run g is almost a
straight line in i, and the second derivative bounds how far it strays. So
the walk in lattice.py finds every i where g comes within the threshold of a
whole number, and mpmath at 120 digits then measures each of those.
"""

from __future__ import annotations

import random
from dataclasses import dataclass
from decimal import Decimal
from fractions import Fraction

from mpmath import mp, mpf, mpc

from .functions import Function, function_for
from .lattice import points_below

PRECISION = 34
SCALE = 10 ** 60
VERIFY_DPS = 120
AFFINE_DPS = 100
# At 120 digits an exact result still comes out a tiny distance from its
# breakpoint, around 10^-86 half ulps, while among 10^16 arguments a real near
# miss comes no closer than about 10^-16. So anything under this is exact.
EXACT_HALF_ULPS = 1e-80


@dataclass(frozen=True)
class Candidate:
    op: str
    coefficient: int
    exponent: int
    half_ulps: float          # distance to the breakpoint in half ulps of the result
    relative: float           # the same distance relative to the result
    above: bool               # the true value sits above the breakpoint
    tie: bool                 # the breakpoint is a tie (odd multiple of half an ulp)

    negative: bool = False
    exact: bool = False       # the true value is the breakpoint itself
    second: str | None = None # the second argument, for a function of two

    @property
    def text(self) -> str:
        x = ("-" if self.negative else "") + format_decimal(self.coefficient, self.exponent)
        return x if self.second is None else f"{x}\t{self.second}"

    @property
    def comment(self) -> str:
        side = "above" if self.above else "below"
        what = "tie" if self.tie else "representable"
        return f"true value {self.relative:.1E} {side} a {what}"


@dataclass(frozen=True)
class Decade:
    exponent: int             # exponent of the 34-digit coefficient
    first: int                # first coefficient inside the domain
    last: int                 # one past the last coefficient inside the domain
    negative: bool = False    # the arguments are -(coefficient * 10^exponent)


def format_decimal(coefficient: int, exponent: int) -> str:
    return str(Decimal(f"{coefficient}E{exponent}"))


def decades(lo: str, hi: str) -> list[Decade]:
    """Split the domain between lo and hi into decades of 34-digit coefficients.

    The domain must not contain zero. A negative domain is searched as the
    mirror image, with the sign carried on each decade."""
    a, b = Fraction(Decimal(lo)), Fraction(Decimal(hi))
    negative = a < 0
    if negative:
        a, b = -b, -a
    if not 0 < a < b:
        raise ValueError("the domain must lie on one side of zero, with lo < hi")
    out = []
    e = _floor_log10(a)
    while Fraction(10) ** e < b:
        ex = e - (PRECISION - 1)
        unit = Fraction(10) ** ex
        first = max(10 ** (PRECISION - 1), -(-a // unit))
        last = min(10 ** PRECISION, -(-b // unit))
        if last - first >= 2:
            out.append(Decade(ex, int(first), int(last), negative))
        e += 1
    return out


def _floor_log10(q: Fraction) -> int:
    e = 0
    while Fraction(10) ** e > q:
        e -= 1
    while Fraction(10) ** (e + 1) <= q:
        e += 1
    return e


def _decade_of(y) -> int:
    e = int(mp.floor(mp.log10(abs(y))))
    while mpf(10) ** e > abs(y):
        e -= 1
    while mpf(10) ** (e + 1) <= abs(y):
        e += 1
    return e


def _real(y):
    if isinstance(y, mpc):
        raise ValueError("the function is not real on this domain")
    return y


def search_interval(fn: Function, c0: int, ex: int, n_max: int, threshold: float,
                    negative: bool = False) -> tuple[int, list[Candidate]]:
    """Search the arguments (c0 + i) * 10^ex, negated when asked, for 0 <= i < n,
    with n chosen so that g stays close enough to a straight line, and return
    (n, candidates found)."""
    mp.dps = AFFINE_DPS
    h = -mpf(10) ** ex if negative else mpf(10) ** ex
    x0 = mpf(c0) * h
    y0 = _real(fn.f(x0))
    if y0 == 0:
        return 0, []
    sign = 1 if y0 > 0 else -1
    ey = _decade_of(y0)
    u = mpf(10) ** (ey - (PRECISION - 1))
    # A relative threshold is at most this many half ulps anywhere in the result's decade.
    thr_half = 2 * mpf(threshold) * mpf(10) ** PRECISION
    # Pick the run so short that g strays from a straight line by only
    # about a hundredth of the threshold.
    target = thr_half / 100

    d2_0 = abs(_real(fn.d2(x0)))
    n = n_max
    if d2_0 > 0:
        n = min(n, int(mp.sqrt(target * u / (2 * d2_0 * h * h))))
    if n < 2:
        return 0, []

    while True:
        x1 = mpf(c0 + n - 1) * h
        y1 = _real(fn.f(x1))
        if y1 != 0 and (1 if y1 > 0 else -1) == sign and _decade_of(y1) == ey:
            break
        n //= 2
        if n < 2:
            return 0, []

    # The 1E-38 is room for the rounding of g0 and g1, to 100 digits and then
    # to the scale of the walk. Over n steps that adds up to far less.
    d2_max = 2 * max(d2_0, abs(_real(fn.d2(x1))))
    error = d2_max * h * h * n * n / u + mpf(10) ** -38
    if error > thr_half:
        # This only happens when f'' is far larger at the end of the run than
        # at its start, as when the run starts close to a point where f'' is
        # zero. Then the run is too long, so shrink it and try again.
        return search_interval(fn, c0, ex, max(2, n // 4), threshold, negative)

    g0 = 2 * abs(y0) / u
    g1 = 2 * sign * _real(fn.d1(x0)) * h / u
    alpha = int(mp.nint(mp.frac(g1) * SCALE)) % SCALE
    t = int(mp.nint(mp.frac(-g0) * SCALE)) % SCALE
    bound = int(mp.ceil((thr_half + error) * SCALE))

    found: list[Candidate] = []
    seen = set()
    # The walk only finds the i where g lands just above a whole number. So
    # we walk twice: with g itself, and with -g for the i where g lands just
    # below one.
    for side, (a, tt) in enumerate(((alpha, t), ((-alpha) % SCALE, (-t) % SCALE))):
        for i, dist in points_below(a, tt, n, SCALE, bound):
            if i in seen:
                continue
            seen.add(i)
            predicted = mpf(dist) / SCALE * (1 if side == 0 else -1)
            cand, delta = _verify(fn, c0 + i, ex, negative, ey, float(thr_half))
            if delta is not None and abs(delta - predicted) > error:
                # The straight line and the 120-digit value disagree by more
                # than the bound allows, so something upstream is wrong: a
                # derivative, a constant, or the bound itself. Better to stop
                # than to report a clean search that looked at nothing.
                raise RuntimeError(
                    f"{fn.name}({format_decimal(c0 + i, ex)}): the straight line predicts {predicted}, "
                    f"mpmath finds {delta}, bound {error}")
            if cand is not None:
                found.append(cand)
    mp.dps = AFFINE_DPS
    return n, found


def _verify(fn: Function, c: int, ex: int, negative: bool, ey: int, thr_half: float) -> tuple[Candidate | None, object]:
    """Measure one argument at 120 digits; returns the candidate (if under the
    threshold) and the signed distance in half ulps, positive above."""
    mp.dps = VERIFY_DPS
    x = mpf(c) * mpf(10) ** ex
    if negative:
        x = -x
    y = _real(fn.f(x))
    if y == 0 or _decade_of(y) != ey:
        return None, None
    u = mpf(10) ** (ey - (PRECISION - 1))
    g = 2 * abs(y) / u
    k = int(mp.nint(g))
    delta = g - k
    if abs(delta) >= thr_half:
        return None, delta
    return Candidate(
        op=fn.name,
        coefficient=c,
        exponent=ex,
        half_ulps=float(abs(delta)),
        relative=float(abs(delta) * u / (2 * abs(y))),
        above=delta > 0,
        tie=k % 2 == 1,
        negative=negative,
        exact=abs(delta) < EXACT_HALF_ULPS,
        second=fn.second,
    ), delta


def search_one(args: tuple) -> tuple[int, list[Candidate]]:
    """One random interval; the unit of work handed to a worker process."""
    op, second, decs, seed, n_max, threshold = args
    fn = function_for(op, second)
    rng = random.Random(seed)
    dec = rng.choice(decs)
    c0 = rng.randrange(dec.first, dec.last - 1)
    return search_interval(fn, c0, dec.exponent, min(n_max, dec.last - c0), threshold, dec.negative)

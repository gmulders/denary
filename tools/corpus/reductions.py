"""
Corpus for the reductions of IEEE 754-2019 section 9.4.

Section 9.4 leaves the accuracy of these to the implementation, and denary
gives the exact result rounded once. sum, dot, sumSquare and sumAbs round the
exact sum, and the three scaled products round the exact product, as a product
part and a scale, apart from the last choice in the list below. So the oracle
is simple: Python's decimal module (libmpdec) adds and multiplies in a context
wide enough to hold every digit, and then rounds that exact value once into a
34-digit context, which also names the signals. Nothing in it is shared with
the library.

Five more things are the library's own choice where section 9.4 leaves one,
and this file makes the same choices:

- An exact sum sits on the smallest exponent of any term, as far as 34 digits
  allow, which is where the exact additions put it by themselves.
- The NaN that comes back is the first signaling one, and else the first
  quiet one. Section 6.2.3 leaves that open.
- sumSquare and sumAbs with an infinite term return +Infinity, but with a
  signaling NaN among the terms they return a NaN. Section 9.4 asks for
  +Infinity and for invalid, and section 7.2 makes the result of invalid a
  quiet NaN.
- A scaled product has a product part of at least 1 and below 10, and an
  exact one drops its trailing zeros.
- A scaled product is worked out in 76 digits. When the exact product is not
  on a rounding boundary but lies within 1E-70 of one, measured against its
  own size, those digits may not show on which side it lies, and the last
  digit of the result can be one unit off. Such a case is held back. That
  happens when the file is written and not when the cases are drawn, so the
  case ids and the random stream stay the same.

A vector operand is written `[a,b,c]`, and a scaled product as
`<product>*10^<scale>`.

Usage:
    uv run python -m tools.corpus.reductions > lib/src/commonTest/resources/corpora/d128test/reductionsCorpus.d128test
"""

from __future__ import annotations

import random
import sys
from decimal import Context, Decimal, Inexact, Rounded

from .d128test_format import HEADER, MODES, context, flags, write_case

NAN = Decimal("NaN")
POS_INF = Decimal("Infinity")
NEG_INF = Decimal("-Infinity")


def wide(mode: str) -> Context:
    """Holds every digit of any sum or product here, so nothing rounds. The
    mode still matters, because it picks the sign of a zero that two opposite
    terms leave behind."""
    return Context(prec=400_000, Emin=-10**9, Emax=10**9, traps=[], rounding=MODES[mode])


class Specials:
    """What the NaNs and infinities among the terms make of the result."""

    def __init__(self, infinity_beats_quiet_nan: bool = False):
        self.infinity_beats_quiet_nan = infinity_beats_quiet_nan
        self.snan = self.qnan = None
        self.pos_inf = self.neg_inf = self.invalid = False

    def see(self, v: Decimal):
        if v.is_snan():
            self.snan = self.snan if self.snan is not None else v
        elif v.is_nan():
            self.qnan = self.qnan if self.qnan is not None else v
        elif v.is_signed():
            self.neg_inf = True
        else:
            self.pos_inf = True

    def result(self):
        if self.snan is not None:
            t = self.snan.as_tuple()
            # The signaling NaN comes back quiet, with its sign and payload.
            return Decimal((t.sign, t.digits, "n")), {"invalid"}
        any_inf = self.pos_inf or self.neg_inf
        if self.infinity_beats_quiet_nan and any_inf:
            return POS_INF, set()
        if self.invalid or (self.pos_inf and self.neg_inf):
            return (self.qnan if self.qnan is not None else NAN), {"invalid"}
        if self.qnan is not None:
            return self.qnan, set()
        if any_inf:
            return (NEG_INF if self.neg_inf else POS_INF), set()
        return None


def exact_sum(terms: list, mode: str) -> Decimal:
    w = wide(mode)
    total = terms[0]
    for t in terms[1:]:
        total = w.add(total, t)
    assert not w.flags[Inexact] and not w.flags[Rounded]
    return total


def rounded_sum(terms: list, mode: str):
    if not terms:
        return Decimal(0), set()
    c = context(mode)
    return c.create_decimal(exact_sum(terms, mode)), flags(c)


def eval_sum(op: str, vectors: list, mode: str):
    w = wide(mode)
    specials = Specials(infinity_beats_quiet_nan=op in ("sumSquare", "sumAbs"))
    terms = []
    if op == "dot":
        for x, y in zip(*vectors):
            negative = x.is_signed() != y.is_signed()
            if x.is_nan() or y.is_nan():
                if x.is_nan(): specials.see(x)
                if y.is_nan(): specials.see(y)
            elif x.is_infinite() or y.is_infinite():
                if x.is_zero() or y.is_zero():
                    specials.invalid = True
                else:
                    specials.see(NEG_INF if negative else POS_INF)
            else:
                terms.append(w.multiply(x, y))
    else:
        for v in vectors[0]:
            if not v.is_finite():
                # In sumAbs and sumSquare every infinite term counts as +Infinity.
                specials.see(POS_INF if v.is_infinite() and op != "sum" else v)
            elif op == "sum":
                terms.append(v)
            elif op == "sumAbs":
                terms.append(v.copy_abs())
            else:
                terms.append(w.multiply(v, v))
    return specials.result() or rounded_sum(terms, mode)


def eval_scaled(op: str, vectors: list, mode: str):
    w = wide(mode)
    specials = Specials()
    saw_inf = saw_zero = negative = False
    product = Decimal(1)
    if op == "scaledProd":
        factors = [(v, None) for v in vectors[0]]
    else:
        flip = op == "scaledProdDiff"
        factors = [(x, y.copy_negate() if flip and not y.is_nan() else y) for x, y in zip(*vectors)]
    if len(factors) > LONGEST_PRODUCT:
        raise ValueError(f"a product of {len(factors)} factors is too long for TOO_CLOSE")
    for x, y in factors:
        if y is None:
            f = x
        elif x.is_nan() or y.is_nan():
            if x.is_nan(): specials.see(x)
            if y.is_nan(): specials.see(y)
            continue
        elif x.is_infinite() and y.is_infinite() and x.is_signed() != y.is_signed():
            specials.invalid = True
            continue
        elif x.is_infinite() or y.is_infinite():
            f = x if x.is_infinite() else y
        else:
            f = w.add(x, y)
        if f.is_nan():
            specials.see(f)
            continue
        negative ^= f.is_signed()
        if f.is_infinite():
            saw_inf = True
        elif f.is_zero():
            saw_zero = True
        else:
            product = w.multiply(product, f)
    assert not w.flags[Inexact] and not w.flags[Rounded]

    if specials.snan is not None:
        return specials.result()[0], 0, {"invalid"}
    if specials.invalid or (saw_inf and saw_zero):
        return (specials.qnan if specials.qnan is not None else NAN), 0, {"invalid"}
    if specials.qnan is not None:
        return specials.qnan, 0, set()
    if saw_inf:
        return (NEG_INF if negative else POS_INF), 0, set()
    if saw_zero:
        return Decimal("-0" if negative else "0"), 0, set()

    # Put the point after the first digit. An exact product drops its trailing
    # zeros first, so it has one way to be written.
    t = product.as_tuple()
    digits = list(t.digits)
    exponent = t.exponent
    while len(digits) > 1 and digits[-1] == 0:
        digits.pop()
        exponent += 1
    if next_to_a_boundary(digits):
        return None
    leading = len(digits) - 1
    c = context(mode)
    part = c.create_decimal(Decimal((t.sign, tuple(digits), -leading)))
    signals = flags(c)
    scale = exponent + leading
    # A row of nines rounds up to 10, which goes back to 1 with the scale one
    # higher. Only the exponent moves, so the 34 digits stay.
    if part.adjusted() == 1:
        pt = part.as_tuple()
        part = Decimal((pt.sign, pt.digits, pt.exponent - 1))
        scale += 1
    return part, scale, signals


# A scaled product is held back when it lies closer to a rounding boundary
# than its own size divided by TOO_CLOSE. The 76 digits of denary lose about
# three units of the 75th digit with every factor. So after LONGEST_PRODUCT
# factors they still place the product to within 3E-71 of its size, and that
# stays inside 1E-70.
TOO_CLOSE = 10 ** 70
LONGEST_PRODUCT = 1000


def next_to_a_boundary(digits: list) -> bool:
    """Whether a product with these digits lies within 1E-70 of a rounding
    boundary without being on it. The boundaries are the values of 34 digits
    and the ties between them, so they lie five units of the 35th digit apart."""
    if len(digits) <= 34:
        return False
    value = int(Decimal((0, tuple(digits), 0)))
    step = 5 * 10 ** (len(digits) - 35)
    distance = min(value % step, step - value % step)
    return distance != 0 and distance * TOO_CLOSE <= value


HELD_BACK = "held back"
SUMS = ("sum", "sumAbs", "sumSquare", "dot")
PRODUCTS = ("scaledProd", "scaledProdSum", "scaledProdDiff")
TWO_VECTORS = ("dot", "scaledProdSum", "scaledProdDiff")

SPECIAL_POOL = [
    "0", "-0", "0E+10", "-0E-20", "0E-6176", "0E+6111", "Infinity", "-Infinity",
    "NaN", "-NaN", "NaN123", "sNaN", "-sNaN7", "sNaN999",
    "1", "-1", "1.000", "2.5", "-7.5", "1E+6111", "9.999999999999999999999999999999999E+6144",
    "-9.999999999999999999999999999999999E+6144", "1E-6176", "-1E-6176", "1E-6143", "12345.6789",
]


def number(rng: random.Random, low: int, high: int, digits=None) -> Decimal:
    digits = digits or rng.choice([1, 1, 2, 5, 17, 33, 34, 34])
    coeff = rng.randrange(10 ** (digits - 1), 10 ** digits)
    return Decimal((rng.randrange(2), tuple(int(d) for d in str(coeff)), rng.randrange(low, high + 1)))


def near(rng: random.Random, n: int) -> list:
    """Values whose digits overlap, so the sum carries and rounds."""
    base = rng.randrange(-40, 20)
    return [number(rng, base - 20, base + 20) for _ in range(n)]


def far(rng: random.Random, n: int) -> list:
    """Values from anywhere in the range, mostly far apart."""
    return [number(rng, -6176, 6111) for _ in range(n)]


def cancelling(rng: random.Random, n: int) -> list:
    """Big values that cancel and leave something small behind."""
    out = []
    for _ in range(max(1, n // 2)):
        v = number(rng, 6000, 6111) if rng.random() < 0.5 else number(rng, -10, 30)
        out += [v, v.copy_negate()]
    out += [number(rng, -6176, 10) for _ in range(rng.randrange(0, 3))]
    rng.shuffle(out)
    return out


def padded(rng: random.Random, n: int) -> list:
    """An exact total that sits far above the smallest exponent of its terms,
    because a zero or a pair that cancels reaches further down. The result is
    padded with zeros toward that exponent, and often cannot get there."""
    base = rng.randrange(-20, 20)
    out = [number(rng, base, base + 5, rng.choice([1, 3, 17])) for _ in range(max(1, n // 3))]
    low = base - rng.choice([1, 5, 15, 30, 33, 34, 40, 3000])
    if rng.random() < 0.5:
        out.append(Decimal((rng.randrange(2), (0,), low)))
    else:
        v = number(rng, low, low, rng.choice([1, 5]))
        out += [v, v.copy_negate()]
    rng.shuffle(out)
    return out


def tie(rng: random.Random, n: int) -> list:
    """A 34-digit value, exactly half a unit in its last place, and sometimes
    a speck far below that pushes it off the tie."""
    t = number(rng, 0, 0, 34).as_tuple()
    e = rng.randrange(-30, 30)
    lead = Decimal((t.sign, t.digits, e))
    half = Decimal((t.sign, (5,), e - 1))
    out = [lead, half]
    if rng.random() < 0.6:
        out.append(Decimal((rng.randrange(2), (rng.randrange(1, 10),), rng.randrange(-6176, e - 40))))
    out += [Decimal(0).scaleb(rng.randrange(-50, 50)) for _ in range(rng.randrange(0, 2))]
    rng.shuffle(out)
    return out


def edges(rng: random.Random, n: int) -> list:
    """Sums that end near the top of the range or among the subnormals."""
    if rng.random() < 0.5:
        return [number(rng, 6100, 6111, 34) for _ in range(n)]
    return [number(rng, -6176, -6140) for _ in range(n)]


def specials(rng: random.Random, n: int) -> list:
    return [Decimal(rng.choice(SPECIAL_POOL)) for _ in range(n)]


def zeros(rng: random.Random, n: int) -> list:
    return [Decimal((rng.randrange(2), (0,), rng.randrange(-6176, 6112))) for _ in range(n)]


def factors(rng: random.Random, n: int) -> list:
    """Factors with few digits, so many of the products are exact."""
    return [number(rng, -30, 30, rng.choice([1, 1, 2, 3])) for _ in range(n)]


def nines(rng: random.Random, n: int) -> list:
    """Factors of 34 nines, a hair under a power of ten, so the product part
    comes out next to 10."""
    return [Decimal((0, (9,) * 34, rng.randrange(-40, 40))) for _ in range(n)]


def partner(rng: random.Random, xs: list, kind: str) -> list:
    """A second vector for the two-vector operations. For the scaled products
    it often sits close to the first, so the sums or differences nearly cancel."""
    out = []
    for x in xs:
        r = rng.random()
        if not x.is_finite() or r < 0.3:
            out.append(Decimal(rng.choice(SPECIAL_POOL)) if kind == "specials" else number(rng, -40, 40))
        elif r < 0.5:
            out.append(x if rng.random() < 0.5 else x.copy_negate())
        elif r < 0.8:
            t = x.as_tuple()
            nudged = int("".join(map(str, t.digits))) + rng.choice([-2, -1, 1, 2])
            nudged = min(max(nudged, 0), 10 ** 34 - 1)
            out.append(Decimal((rng.randrange(2), tuple(int(d) for d in str(nudged)), t.exponent)))
        else:
            out.append(number(rng, -6176, 6111))
    return out


def vector(vs: list) -> str:
    return "[" + ",".join(str(v) for v in vs) + "]"


def emit(out, counter: dict, op: str, vectors: list):
    for mode in MODES:
        counter[op] = counter.get(op, 0) + 1
        if op in SUMS:
            result, signals = eval_sum(op, vectors, mode)
            shown = str(result)
        else:
            scaled = eval_scaled(op, vectors, mode)
            # A case that is held back still takes its number, so the cases
            # after it keep theirs.
            if scaled is None:
                counter[HELD_BACK] = counter.get(HELD_BACK, 0) + 1
                continue
            part, scale, signals = scaled
            shown = f"{str(part)}*10^{scale}"
        exact = "false" if "inexact" in signals else "true"
        write_case(out, f"reductions_{op}_{counter[op]:06d}", op, mode, [vector(v) for v in vectors], shown,
                   signals, {"oracle": "exact", "exact": exact})


def main() -> int:
    out = sys.stdout
    out.write(HEADER)
    rng = random.Random(20261118)
    counter: dict = {}

    sum_kinds = [(near, 150), (far, 80), (cancelling, 80), (tie, 120), (edges, 60), (specials, 120), (zeros, 40), (padded, 80)]
    for op in SUMS:
        # The empty vector, which gives +0.
        emit(out, counter, op, [[]] * (2 if op in TWO_VECTORS else 1))
        for kind, count in sum_kinds:
            for _ in range(count):
                xs = kind(rng, rng.choice([1, 2, 2, 3, 3, 4, 5, 8, 13]))
                emit(out, counter, op, [xs, partner(rng, xs, kind.__name__)] if op == "dot" else [xs])
        for _ in range(12):
            xs = near(rng, rng.choice([100, 300, 1000]))
            emit(out, counter, op, [xs, near(rng, len(xs))] if op == "dot" else [xs])

    product_kinds = [(factors, 150), (near, 120), (far, 80), (nines, 40), (edges, 40), (specials, 120), (zeros, 20)]
    for op in PRODUCTS:
        # The empty vector, which gives 1.
        emit(out, counter, op, [[]] * (2 if op in TWO_VECTORS else 1))
        for kind, count in product_kinds:
            for _ in range(count):
                xs = kind(rng, rng.choice([1, 2, 2, 3, 3, 4, 5, 8, 13]))
                emit(out, counter, op, [xs, partner(rng, xs, kind.__name__)] if op in TWO_VECTORS else [xs])
        for _ in range(12):
            xs = factors(rng, rng.choice([50, 100, 200]))
            emit(out, counter, op, [xs, partner(rng, xs, "factors")] if op in TWO_VECTORS else [xs])
        # A hundred halves and a hundred twos: the product is exactly 1, though
        # the halves alone run to 70 digits.
        halves_and_twos = [Decimal("0.5")] * 100 + [Decimal(2)] * 100
        rng.shuffle(halves_and_twos)
        emit(out, counter, op, [halves_and_twos, zeros(rng, 200)] if op in TWO_VECTORS else [halves_and_twos])

    held_back = counter.pop(HELD_BACK, 0)
    total = sum(counter.values())
    print(f"{total} cases, {held_back} of them held back: " + ", ".join(f"{k} {v}" for k, v in sorted(counter.items())),
          file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())

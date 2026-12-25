"""
Differential corpus from Python's decimal module (libmpdec).

The Wolfram corpus checks values; its special cases, signals and preferred
exponents come from our own IEEE 754-2019 engine in tools/corpus/wolfram. So
if we misread the standard, the library and that engine make the same
mistake, and the corpus cannot see it. libmpdec, the C implementation behind
Python's decimal module, is an independent implementation of the General
Decimal Arithmetic specification, with its own signal model, NaN propagation,
min/max tie-breaking and ideal exponents. This script runs a structured
operand pool and a seeded random sample through it in a 34-digit context and
writes the results in .d128test format, so the same runner that checks the
Wolfram corpus checks these.

Where IEEE 754-2019 and GDA part ways the library follows IEEE, and so does
this corpus: the handful of adjustments live in `ieee_adjustments` below,
each with the section that calls for it. Everything else is libmpdec's
answer as given, so a disagreement is either a bug on one side or a new
spec-choice to write down there.

Usage:
    uv run python -m tools.corpus.mpdec > lib/src/commonTest/resources/corpora/d128test/mpdecCorpus.d128test
"""

from __future__ import annotations

import math
import random
import sys
from fractions import Fraction
from decimal import Context, Decimal

from .d128test_format import GDA_MODES, HEADER, MODES, context, flags, write_case

ALL_MODES = (*MODES, *GDA_MODES)
# The four modes besides tiesToEven, for the cases that are sampled in them.
OTHER_MODES = tuple(mode for mode in MODES if mode != "tiesToEven")

# denary has neither the GDA rounding modes nor these four operations, so
# their cases are not written. They are still drawn and counted, and held
# back only at the very end, so that leaving them out changes neither the
# random stream nor the numbers of the other cases.
NOT_IN_DENARY_OPS = ("divideint", "nexttoward", "plus", "reduce")

# One of everything the format can express, so every special-case branch
# meets every other one: both zeros in several cohorts, infinities, quiet and
# signaling NaNs with and without payloads, 1, 10, 0.1 and 100 in two cohorts
# each, full-width coefficients, the edges of the normal range, deep
# subnormals, and some plain middling values that a human would type. Every
# exponent stays within what the encoding holds (at most 6111), because a
# value like 1E+6144 gets folded to 1.000...0E+6144 on the way in by us and
# by GDA alike, and GDA then charges a Clamped signal to the operation that
# we charge to the conversion; the dectest overrides already record that
# choice.
POOL = [
    "0", "-0", "0E+10", "-0E-20", "0E-6176", "0E+6111",
    "Infinity", "-Infinity", "NaN", "-NaN", "NaN123", "sNaN", "-sNaN7", "sNaN999",
    "1", "1.000000000000000000000000000000000", "-1", "1E+1", "10", "0.1", "1E-1",
    "1.234567890123456789012345678901234", "-9.876543210987654321098765432109876",
    "9.999999999999999999999999999999999", "3.141592653589793238462643383279503E-20",
    "7.777777777777777777777777777777777E+15", "1000000000000000000000000000000001E-10",
    "9.999999999999999999999999999999999E+6144", "-9.999999999999999999999999999999999E+6144",
    "1E+6111", "1E-6143", "1.000000000000000000000000000000000E-6143", "9.99E-6143",
    "1E-6176", "-1E-6176", "5E-6176", "1.23456789E-6150", "9.99E-6170", "1.5E-6160",
    "2", "0.5", "3", "7", "12345.6789", "-0.001", "1E+30", "1E-30", "2.5", "-7.5",
    "0.3333333333333333333333333333333333", "6.02214076E+23", "-2.5E-3", "100", "1E+2",
]

UNARY = ("squareroot", "exp", "ln", "log10", "plus", "reduce", "nextplus", "nextminus", "logb",
         "tointegral", "tointegralx")
BINARY = ("add", "subtract", "multiply", "divide", "divideint", "remainder", "remaindernear",
          "quantize", "max", "min", "maxmag", "minmag", "copysign", "compare", "comparetotal",
          "comparetotmag", "samequantum", "nexttoward", "scaleb", "power")
# denary's name for each operation that GDA names differently. GDA's
# remainder truncates the quotient, like fmod, and the two agree wherever
# GDA gives an answer at all.
D128_NAMES = {
    "squareroot": "sqrt", "nextplus": "nextUp", "nextminus": "nextDown", "logb": "logB",
    "tointegral": "roundToIntegral", "tointegralx": "roundToIntegralExact",
    "remainder": "fmod", "remaindernear": "remainder",
    "max": "maximumNumber", "min": "minimumNumber",
    "maxmag": "maximumMagnitudeNumber", "minmag": "minimumMagnitudeNumber",
    "copysign": "copySign", "compare": "compareTo", "comparetotal": "totalOrderCompare",
    "comparetotmag": "totalOrderMagCompare", "samequantum": "sameQuantum", "scaleb": "scaleB",
    "power": "pow",
}
# libmpdec rounds these to nearest whatever the rounding mode of the context:
# exp(1) comes out the same rounding up as rounding down. So they are only an
# oracle in round-half-even, and the Wolfram corpus holds the directed modes.
NEAREST_ONLY = {"exp", "ln", "log10", "squareroot"}


def apply(op: str, operands: list, c: Context):
    a = operands[0]
    b = operands[1] if len(operands) > 1 else None
    if op == "add": return c.add(a, b)
    if op == "subtract": return c.subtract(a, b)
    if op == "multiply": return c.multiply(a, b)
    if op == "divide": return c.divide(a, b)
    if op == "divideint": return c.divide_int(a, b)
    if op == "remainder": return c.remainder(a, b)
    if op == "remaindernear": return c.remainder_near(a, b)
    if op == "fma": return c.fma(a, b, operands[2])
    if op == "quantize": return c.quantize(a, b)
    if op == "max": return c.max(a, b)
    if op == "min": return c.min(a, b)
    if op == "maxmag": return c.max_mag(a, b)
    if op == "minmag": return c.min_mag(a, b)
    if op == "copysign": return c.copy_sign(a, b)
    if op == "compare": return c.compare(a, b)
    if op == "comparetotal": return c.compare_total(a, b)
    if op == "comparetotmag": return c.compare_total_mag(a, b)
    if op == "samequantum": return Decimal(1 if c.same_quantum(a, b) else 0)
    if op == "nexttoward": return c.next_toward(a, b)
    if op == "scaleb": return c.scaleb(a, b)
    if op == "power": return c.power(a, b)
    if op == "squareroot": return c.sqrt(a)
    if op == "exp": return c.exp(a)
    if op == "ln": return c.ln(a)
    if op == "log10": return c.log10(a)
    if op == "plus": return c.plus(a)
    if op == "reduce": return c.normalize(a)
    if op == "nextplus": return c.next_plus(a)
    if op == "nextminus": return c.next_minus(a)
    if op == "logb": return c.logb(a)
    if op == "tointegral": return c.to_integral_value(a)
    if op == "tointegralx": return c.to_integral_exact(a)
    raise ValueError(op)


def is_one(d: Decimal) -> bool:
    return d.is_finite() and not d.is_signed() and d == 1


def exact_remainder(a: Decimal, b: Decimal, nearest: bool):
    """a - n*b, with n the integer nearest a/b (ties to even) for the IEEE
    remainder, or a/b cut off toward zero for fmod.

    Exact in rationals, then written at the ideal exponent min(ea, eb). That
    always fits in 34 digits: |r| is at most |a| and below |b|, so its
    coefficient at that exponent is no longer than the one of a or of b.
    """
    fa, fb = Fraction(a), Fraction(b)
    n = round(fa / fb) if nearest else math.trunc(fa / fb)
    r = fa - n * fb
    e = min(a.as_tuple().exponent, b.as_tuple().exponent)
    coeff = r / Fraction(10) ** e
    assert coeff.denominator == 1
    coeff = int(coeff)
    sign = a.is_signed() if coeff == 0 else coeff < 0
    digits = tuple(int(d) for d in str(abs(coeff)))
    return Decimal((1 if sign else 0, digits, e))


def ieee_adjustments(op: str, operands: list, result: Decimal, signals: set, mode: str):
    """Where the library follows IEEE 754-2019 over GDA, or names what
    libmpdec cannot, say what it does.

    Returns (result, signals), or None to drop the case because neither side
    can be held to a value there.
    """
    a = operands[0]
    b = operands[1] if len(operands) > 1 else None
    finite_pair = b is not None and a.is_finite() and b.is_finite()

    # Section 5.3.3: scaleB(x, N) is x times 10^N for every whole N. GDA only
    # takes an N written with exponent 0 and no larger than 12356, and calls
    # any other invalid. So for a whole N the answer here is x with N added to
    # its exponent, rounded into the format by libmpdec, which also names the
    # signals. Past 20000 either way every finite x has long overflowed or
    # underflowed, so a huge N is cut off there.
    if op == "scaleb" and "invalid" in signals and not a.is_nan() and b.is_finite() \
            and b == b.to_integral_value():
        if a.is_infinite():
            return a, set()
        n = max(-20000, min(20000, int(b)))
        t = a.as_tuple()
        c = context(mode)
        scaled = c.create_decimal(Decimal((t.sign, t.digits, t.exponent + n)))
        return scaled, flags(c)

    # GDA calls 0/0 division undefined, and gives up with division impossible
    # on a remainder whose quotient would need more than 34 digits. libmpdec
    # folds both into the one invalid flag, so the operands say which it was.
    if op in ("divide", "remainder", "remaindernear") and "invalid" in signals and finite_pair:
        if a.is_zero() and b.is_zero():
            signals = signals | {"divisionUndefined"}
        elif op != "divide" and not b.is_zero():
            # Section 5.3.1 puts no limit on remainder: the exact result is
            # always representable, so the library returns it where GDA
            # gives up. The same holds for the truncating form, which the
            # library has as fmod, and under that name these cases are
            # written.
            exact = exact_remainder(a, b, nearest=(op == "remaindernear"))
            tiny = {"subnormal"} if exact.is_subnormal(context("tiesToEven")) and not exact.is_zero() else set()
            return exact, tiny

    # Section 7.3: log of zero is a pole, so it signals divideByZero. GDA
    # returns -Infinity without a word.
    if op in ("ln", "log10") and a.is_finite() and a.is_zero():
        return result, signals | {"divisionByZero"}

    # Section 9.2.1: x to the power +-0 is 1 for every x, a NaN included. GDA
    # calls 0^0 invalid and lets a NaN through. A signaling NaN still has to
    # raise first.
    if op == "power" and not a.is_snan() and not b.is_snan():
        if b.is_finite() and b.is_zero():
            return Decimal(1), set()
        # Section 9.2.1: pow(+1, y) is 1 for every y, a quiet NaN included.
        # GDA lets the NaN through.
        if is_one(a) and b.is_nan():
            return Decimal(1), set()
        # Section 9.2.1: pow(-Infinity, y) is +Infinity for y > 0 and +0 for
        # y < 0, turning negative only for an odd whole y. GDA calls it
        # invalid unless y is whole, so every case it rejects has a positive
        # answer here.
        if a.is_infinite() and a.is_signed() and "invalid" in signals and not b.is_nan():
            return (Decimal("Infinity") if b > 0 else Decimal(0)), set()
        # Section 7.3: a zero base to a negative power is a pole, so the
        # infinity comes with divideByZero. GDA hands it over silently.
        if a.is_finite() and a.is_zero() and b.is_finite() and b.is_signed():
            return result, signals | {"divisionByZero"}
        # Section 9.2.2: a zero base to a positive power gives an exact zero,
        # and its preferred exponent is floor(y * Q(x)), as for every exact
        # pow result. libmpdec puts it at exponent 0, so 0E-3 squared comes
        # back as 0 where IEEE asks for 0E-6. Past the range it clamps, with
        # CLAMPED, the way GDA treats any exponent it has to constrain.
        if a.is_finite() and a.is_zero() and b.is_finite() and not b.is_signed() and not b.is_zero():
            preferred = math.floor(Fraction(b) * a.as_tuple().exponent)
            etiny, etop = -6176, 6111
            exp = max(etiny, min(preferred, etop))
            zero = Decimal((result.as_tuple().sign, (0,), exp))
            return zero, (signals | {"clamped"}) if exp != preferred else signals
        # Section 9.2.1: pow(x, +-Infinity) depends only on |x| against 1,
        # for a negative x too. GDA treats an infinite exponent of a
        # negative base as a non-integer and calls it invalid.
        if a.is_finite() and a.is_signed() and b.is_infinite():
            mag = a.copy_abs()
            if mag == 1:
                return Decimal(1), set()
            big = mag > 1
            to_inf = big != b.is_signed()
            return (Decimal("Infinity") if to_inf else Decimal(0)), set()
    # libmpdec only promises that power is almost always correctly rounded,
    # and the Wolfram corpus already checks the values, so only the exact and
    # special cases are kept here.
    if op == "power" and "inexact" in signals:
        return None

    # Section 7.2 leaves it to the implementation whether fma(0, Inf, qNaN)
    # signals invalid. The library propagates the quiet NaN without a word;
    # GDA signals. With a signaling NaN in the mix the two also disagree on
    # whose payload the result carries (section 6.2.3 leaves that open too),
    # so those cases are dropped rather than judged.
    if op == "fma" and any(o.is_nan() for o in operands):
        zero_times_inf = any(o.is_finite() and o.is_zero() for o in operands[:2]) and any(o.is_infinite() for o in operands[:2])
        if zero_times_inf and any(o.is_snan() for o in operands):
            return None
        if zero_times_inf and operands[2].is_nan():
            return result, signals - {"invalid"}

    # Section 9.6: the *Number minimum and maximum return the number when the
    # other operand is a lone signaling NaN, and raise invalid. GDA returns the
    # NaN instead. A subnormal number raises subnormal too, as any subnormal
    # result does.
    if op in ("max", "min", "maxmag", "minmag"):
        lone = None
        if a.is_snan() and not b.is_nan():
            lone = b
        elif b.is_snan() and not a.is_nan():
            lone = a
        if lone is not None:
            extra = {"subnormal"} if lone.is_subnormal(context("tiesToEven")) else set()
            return lone, {"invalid"} | extra

    return result, signals


def evaluate(op: str, operands: list, mode: str):
    c = context(mode)
    try:
        result = apply(op, operands, c)
    except Exception:  # a path libmpdec refuses outright
        return None
    return ieee_adjustments(op, operands, result, flags(c), mode)


def random_value(rng: random.Random) -> str:
    """A full-width or short coefficient at a random exponent, both signs."""
    digits = rng.choice([1, 2, 5, 17, 33, 34, 34, 34])
    coeff = rng.randrange(10 ** (digits - 1), 10 ** digits)
    band = rng.random()
    if band < 0.6:
        exp = rng.randrange(-60, 30)
    elif band < 0.8:
        exp = rng.randrange(-6176, -6100)
    else:
        exp = rng.randrange(6050, 6112)
    sign = "-" if rng.random() < 0.5 else ""
    return f"{sign}{coeff}E{exp:+d}"


def emit(out, counter: dict, op: str, mode: str, operands: list):
    if op in NEAREST_ONLY and mode != "tiesToEven":
        return
    evaluated = evaluate(op, operands, mode)
    if evaluated is None:
        return
    result, signals = evaluated
    counter[op] = counter.get(op, 0) + 1
    ident = f"mpdec_{op}_{counter[op]:06d}"
    if op in NOT_IN_DENARY_OPS or mode in GDA_MODES:
        return
    name = D128_NAMES.get(op, op)
    # GDA's compare answers NaN when the two are unordered, and IEEE's
    # compareQuietUnordered says that with true.
    if op == "compare" and result.is_nan():
        name, result = "compareQuietUnordered", Decimal(1)
    exact = "false" if "inexact" in signals else "true"
    write_case(out, ident, name, mode, [str(o) for o in operands], str(result), signals,
               {"oracle": "mpdec", "exact": exact})


def main() -> int:
    out = sys.stdout
    out.write(HEADER)
    rng = random.Random(20261016)
    pool = [Decimal(s) for s in POOL]
    counter: dict = {}

    for op in UNARY:
        for a in pool:
            for mode in ALL_MODES:
                emit(out, counter, op, mode, [a])
        for _ in range(300):
            a = Decimal(random_value(rng))
            for mode in MODES:
                emit(out, counter, op, mode, [a])

    for op in BINARY:
        for a in pool:
            for b in pool:
                emit(out, counter, op, "tiesToEven", [a, b])
                if rng.random() < 0.25:
                    for mode in OTHER_MODES:
                        emit(out, counter, op, mode, [a, b])
        for _ in range(400):
            a, b = Decimal(random_value(rng)), Decimal(random_value(rng))
            for mode in MODES:
                emit(out, counter, op, mode, [a, b])

    for _ in range(2500):
        triple = [rng.choice(pool) for _ in range(3)]
        emit(out, counter, "fma", "tiesToEven", triple)
        if rng.random() < 0.3:
            for mode in OTHER_MODES:
                emit(out, counter, "fma", mode, triple)
    for _ in range(800):
        triple = [Decimal(random_value(rng)) for _ in range(3)]
        for mode in MODES:
            emit(out, counter, "fma", mode, triple)

    total = sum(counter.values())
    print(f"{total} cases: " + ", ".join(f"{k} {v}" for k, v in sorted(counter.items())), file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())

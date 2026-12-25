"""
Corpus of results that are hard to round, because they lie next to a rounding
boundary.

In denary, the transcendental functions work with 76 digits and round those
to 34. That can only go wrong when the true value lies closer to a rounding
boundary than the 76 digits can show. A rounding boundary is a 34-digit
number, or the midpoint between two of them. A random input never lands
there. A short input at the right exponent does: sin(1E-20), ln(1 + 1E-30),
or pow of a base next to 1 with an exponent that is tuned to it.

So this script lists short inputs next to the special points of each
function. For pow it also works out the exponent that puts the result on a
boundary next to 1. log2, log10, log2p1, log10p1, tanPi, asinPi, acosPi,
atanPi and atan2Pi get no inputs. Next to their special points the result is
a simple value plus a short number times a constant such as 1/ln(2) or 1/π,
and that is as good as never next to a boundary. It computes the true value of
each with mpmath, first with 420 digits and with 1,400 when those cannot tell
on which side of the boundary the value lies. It keeps an input when the true
value lies closer to a boundary than 1E-20 units in the last place, and writes
the correctly rounded result in all five rounding modes in .d128test format.

Three kinds of input are left out:

- One with an exact result. Its preferred exponent is not mpmath's to say,
  and the Wolfram corpus has those.
- One where even 1,400 digits cannot tell the side.
- One whose result is outside the normal range.

Rounding the long value once into a 34-digit context of Python's decimal
module gives the result, and names the signals.

Usage:
    uv run python -m tools.corpus.hard_to_round > lib/src/commonTest/resources/corpora/d128test/hardToRoundCorpus.d128test
"""

from __future__ import annotations

import sys
from decimal import Context, Decimal, ROUND_CEILING, ROUND_FLOOR, ROUND_HALF_EVEN
from multiprocessing import Pool

from mpmath import mp, mpc, mpf

from .d128test_format import HEADER, MODES, context, flags, write_case

NEAREST_MODES = ("tiesToEven", "tiesToAway")

PRECISION = 34
FIRST_LOOK = 420
SECOND_LOOK = 1400
# mpmath's last digits are not to be trusted, so we leave the last 60 out.
SPARE_DIGITS = 60
# An input is kept when its true value lies closer than this to a boundary,
# counted in units of the last place of the result.
CLOSE = Decimal("1E-20")

# Python's decimal module rounds every sum and product to the precision of its
# context, and the default is 28 digits. A unary minus rounds as well. So all
# arithmetic on inputs goes through this context, which is wide enough to hold
# every digit, and a sign is changed with minus() below.
WIDE = Context(prec=5000, Emin=-10**9, Emax=10**9, traps=[])
ONE = Decimal(1)
TWO = Decimal(2)

# The operations whose second operand is a decimal. For compound it is a
# whole number.
TWO_DECIMALS = {"pow", "powr", "atan2"}

SHORT = [1, 2, 3, 4, 5, 6, 7, 8, 9, 12, 15, 16, 18, 24, 25, 27, 32, 36, 45, 48, 72, 75, 96, 120, 125, 144,
         1125, 2187, 15625]
SHORTEST = SHORT[:14]


def small(c: int, j: int) -> Decimal:
    """c * 10^-j."""
    return Decimal(c).scaleb(-j, WIDE)


def minus(d: Decimal) -> Decimal:
    return d.copy_negate()


def digits(d: Decimal) -> int:
    return len(d.as_tuple().digits)


# The inputs. Each family below yields (op, first operand, second operand
# or None) for one kind of input, and FAMILIES lists them.

def tiny_arguments():
    """
    A short x from 1E-1 down to 1E-45, where f(x) is a simple value, such as x,
    1 or πx, plus a tiny correction. Below 1E-27 that correction lies far below
    the last digit for every x, so a few coefficients are enough there.
    """
    ops = ["sin", "cos", "tan", "asin", "acos", "atan", "sinh", "cosh", "tanh", "asinh", "atanh",
           "exp", "expm1", "exp2", "exp2m1", "exp10", "exp10m1", "logp1", "sinPi", "cosPi"]
    for op in ops:
        for j in range(1, 46):
            for c in (SHORT if j <= 27 else (1, 3, 7)):
                yield op, small(c, j), None
                yield op, minus(small(c, j)), None


def next_to_one():
    """x = 1 plus or minus a short step, down to the last digit of x."""
    for j in range(1, 35):
        for c in SHORTEST:
            up = WIDE.add(ONE, small(c, j))
            down = WIDE.subtract(ONE, small(c, j))
            for op in ("ln", "sqrt", "cbrt", "rSqrt", "atan", "tan", "sinh", "cosh", "exp"):
                yield op, up, None
                yield op, down, None
            yield "acosh", up, None
            for op in ("asin", "acos", "atanh"):
                yield op, down, None
                yield op, minus(down), None


def small_whole_numbers_and_tenths():
    for c in range(1, 200):
        for op in ("tanh", "sinh", "cosh", "exp", "sin", "cos", "tan", "atan"):
            yield op, Decimal(c), None
            yield op, small(c, 1), None


def pi_scaled_next_to_an_exact_point():
    """sinPi and cosPi next to a multiple of 1/2, and next to 1/6, 1/4, 1/3, 5/6 and 3/4."""
    for half in (0, 1, 2, 3, 4, 5, 7, 201, 2001, 20000000001, 4 * 10**20 + 1):
        centre = WIDE.divide(Decimal(half), TWO)
        for j in range(1, 35):
            for c in (1, 2, 3, 5, 7):
                for v in (WIDE.add(centre, small(c, j)), WIDE.subtract(centre, small(c, j))):
                    for op in ("sinPi", "cosPi"):
                        yield op, v, None
                        yield op, minus(v), None
    for numerator, denominator in ((1, 6), (1, 4), (1, 3), (5, 6), (3, 4)):
        v = Context(prec=PRECISION).divide(Decimal(numerator), Decimal(denominator))
        for k in (-2, -1, 0, 1, 2):
            w = WIDE.add(v, Decimal(k).scaleb(v.adjusted() - (PRECISION - 1), WIDE))
            for op in ("sinPi", "cosPi"):
                yield op, w, None


def bases_next_to_one() -> list:
    bases = []
    for j in (10, 17, 20, 26, 30, 32, 33):
        for c in (1, 2, 5):
            bases.append(WIDE.add(ONE, small(c, j)))
            bases.append(WIDE.subtract(ONE, small(c, j)))
    for c in (1, 2, 5, 7):
        bases.append(WIDE.subtract(ONE, small(c, 34)))
    return bases


def exponents_next_to_a_short_one() -> list:
    ys = []
    for m in ("1", "2", "3", "-1", "-2", "10", "0.5", "1.5", "-0.5", "0.25", "7"):
        for i in (13, 14, 17, 20, 26, 30, 32, 33):
            for d in (1, 3):
                ys.append(WIDE.add(Decimal(m), small(d, i)))
                ys.append(WIDE.subtract(Decimal(m), small(d, i)))
    return ys


def pow_next_to_one():
    """pow with a base next to 1, or an exponent next to a whole number or a short fraction."""
    ys = exponents_next_to_a_short_one()
    for b in bases_next_to_one():
        for y in ys:
            yield "pow", b, y
    for b in ("2", "4", "8", "9", "10", "100", "1E+5", "0.5", "0.25", "1E-3", "27", "1024", "2.25"):
        for y in ys:
            yield "pow", Decimal(b), y
    # x^y is about 1 + y * (x - 1), and here y * (x - 1) lands on the last
    # digits of the result.
    for j in range(1, 34):
        for c in (1, 2, 5):
            for total in (32, 33, 34, 35, 36):
                for d in (1, 2, 3, 5, 15):
                    for b in (WIDE.add(ONE, small(c, j)), WIDE.subtract(ONE, small(c, j))):
                        yield "pow", b, small(d, total - j)
                        yield "pow", b, minus(small(d, total - j))
    # A whole exponent too large for a Kotlin Int. Up to that size denary's
    # pow uses repeated squaring, and beyond it the general way through ln
    # and exp.
    for b in bases_next_to_one():
        for y in ("3E+9", "1E+10", "12345678901", "1E+15", "3E+20", "1E+25", "7E+30", "1E+33", "-1E+10",
                  "-3E+20", "-1E+33", "1234567890123456789012345678901234"):
            yield "pow", b, Decimal(y)


def pow_with_a_tuned_exponent():
    """
    (1 + u)^(m + d) is 1 + m*u, then m(m-1)/2 * u^2 + d*u, and then much
    smaller terms. With d = -m(m-1)/2 * u the second term is 0, and what is
    left lies far below the last digit of 1 + m*u. The y one step above and
    one step below are tried as well.
    """
    for j in range(14, 34):
        for c in (1, 3, 7):
            for u in (small(c, j), minus(small(c, j))):
                x = WIDE.add(ONE, u)
                for m in (2, 3, 7, 10, -1, -3, -10):
                    d = WIDE.multiply(WIDE.multiply(Decimal(-m * (m - 1)), u), Decimal("0.5"))
                    y = WIDE.add(Decimal(m), d)
                    last = Decimal(1).scaleb(y.adjusted() - (PRECISION - 1), WIDE)
                    yield "pow", x, y
                    yield "powr", x, y
                    yield "pow", x, WIDE.add(y, last)
                    yield "pow", x, WIDE.subtract(y, last)


def compound_with_a_long_one_plus_x():
    """compound with a fraction for x, where 1 + x does not fit in 34 digits."""
    for j in range(1, 26):
        for c in (1, 2, 5, 25, 125):
            for tail in (1, 5, 25):
                x = WIDE.add(small(c, j), small(tail, j + PRECISION - len(str(c))))
                for n in (2, 3, 4, 5, 10, 100, 1000, 10**6, 10**9, -1, -2, -3, -10, -1000, -10**9):
                    yield "compound", x, n
                    yield "compound", minus(x), n


def compound_of_a_large_whole_x():
    """compound of a short whole x from 1E+60 to 1E+79, where 1 + x has about 76 digits."""
    for e in (60, 64, 68, 70, 72, 73, 74, 75, 76, 77, 78, 79):
        for c in (1, 2, 3, 4, 5, 7, 12, 25, 32, 33, 128, 3125):
            for n in (2, 3, 5, 10, -1, -2, -3, -10):
                yield "compound", Decimal(c).scaleb(e, WIDE), n


def compound_of_a_whole_x_in_two_groups():
    """
    compound of a whole x like 5E+51 - 5E+25, with a negative n. For some of
    these 1 / (1 + x)^n lies closer to a short number than the 76 digits that
    compound keeps can show.
    """
    for j in (50, 51, 52, 53, 56, 60, 61, 62):
        for c in (1, 2, 4, 5, 8):
            for d in (-5, -4, -2, -1, 1, 2, 4, 5):
                x = WIDE.add(Decimal(c).scaleb(j, WIDE), Decimal(d).scaleb(j // 2, WIDE))
                for n in (-1, -2, -3, -4, -7):
                    yield "compound", x, n


def atan2_with_a_short_quotient():
    for j in range(0, 46):
        for c in (1, 2, 3, 5, 15):
            short = small(c, j)
            for other in ("1", "-1", "3", "-7", "1E+10", "-25"):
                yield "atan2", short, Decimal(other)
                yield "atan2", Decimal(other).copy_abs(), short


def exponent_for(boundary: Decimal, x: Decimal) -> Decimal:
    """The y for which x^y is the boundary, rounded to 34 digits."""
    mp.dps = 120
    y = mp.log1p(mpf(str(WIDE.subtract(boundary, ONE)))) / log_of(str(x))
    return Context(prec=PRECISION).create_decimal(mp.nstr(y, 60))


def pow_with_a_very_small_exponent():
    """
    For a very small y, x^y is 1 + y * ln(x), and then much smaller terms. So
    every x has a y that puts x^y on a rounding boundary next to 1. Rounding
    that y to 34 digits moves x^y off the boundary, but by far less than a
    unit in the last place. exp2 and exp10 are tried with the y of the bases
    2 and 10.

    The pairs at the end were found by a search. Their x^y lies within 1E-72
    of a boundary, so pow has to add up the series of exp for a small
    y * ln(x) to round them right.
    """
    steps = list(range(1, 13)) + [10**e for e in range(2, 17, 2)]
    for x in ("2", "10", "3", "7", "0.5", "1.5", "0.9", "123456789", "2.718281828459045235360287471352662",
              "1E+100", "1E-100", "9.999999999999999999999999999999999E+6144", "1E-6176"):
        for j in steps:
            # Above 1 a boundary comes every 5E-34, and below 1 every 5E-35.
            for boundary in (WIDE.add(ONE, small(5 * j, 34)), WIDE.subtract(ONE, small(5 * j, 35))):
                y = exponent_for(boundary, Decimal(x))
                yield "pow", Decimal(x), y
                if j <= 3:
                    yield "powr", Decimal(x), y
                if x == "2":
                    yield "exp2", y, None
                if x == "10":
                    yield "exp10", y, None
    for x, y in (
        ("0.999999999999999952750635384259944", "2.116430576649220418108241554546324E-18"),
        ("0.999999999999999957242206970143909", "-3.508132421504095779141100250568135E-17"),
        ("1.000000000000000062268396771633746", "8.029755476662185382874508432408232E-18"),
        ("0.999999999999999912672212348892768", "-5.725554413419981573342574586404014E-18"),
        ("2.738502337412980935441403144480111", "9.926433427233222167269160398013860E-34"),
        ("3.865451", "-7.396021022341677362588248234416836E-35"),
        ("7.156825453153800050171983103028571", "-7.621693638065461990616106252779425E-35"),
        ("6.8475694975850689403", "-7.796688269731336132020738655447335E-35"),
        ("132.3832974498761343607742898259848", "1.023394494533824225518174862552015E-34"),
        ("4914718406.457500827180869256452952", "-4.481190144634057339151741960438410E-36"),
        ("267266550508811947729.9042826925327", "-3.189129531322946368738083345080639E-36"),
        ("7.008293E+30", "-2.111942916118897723469770312393778E-36"),
    ):
        yield "pow", Decimal(x), Decimal(y)
        yield "powr", Decimal(x), Decimal(y)


def compound_with_a_tiny_x_on_a_boundary():
    """
    compound with a tiny x, solved so that the result lands on a boundary next
    to 1. Both 34-digit neighbors of that x land very close to it.
    """
    mp.dps = 150
    down, up = (Context(prec=PRECISION, rounding=r) for r in (ROUND_FLOOR, ROUND_CEILING))
    for n in (2, 3, 7, 1000, 10**6, -1, -3, -1000):
        for j in range(18, 36):
            for above in (True, False):
                step = Decimal(1).scaleb(-33 if above else -34, WIDE)
                toward = step if above else minus(step)
                near = WIDE.add(ONE, small(3, j) if above else minus(small(3, j)))
                number = near.quantize(step, ROUND_HALF_EVEN, WIDE)
                if number == ONE:
                    number = WIDE.add(ONE, toward)
                midpoint = WIDE.add(number, WIDE.multiply(toward, Decimal("0.5")))
                for boundary in (number, midpoint):
                    x = mp.expm1(mp.log1p(mpf(str(WIDE.subtract(boundary, ONE)))) / n)
                    for c in (down, up):
                        yield "compound", c.create_decimal(mp.nstr(x, 60)), n


# A new family goes at the end of this list, so that the cases already in the
# corpus keep their ids.
FAMILIES = [
    tiny_arguments, next_to_one, small_whole_numbers_and_tenths, pi_scaled_next_to_an_exact_point,
    pow_next_to_one, pow_with_a_tuned_exponent, compound_with_a_long_one_plus_x,
    compound_of_a_large_whole_x, atan2_with_a_short_quotient, pow_with_a_very_small_exponent,
    compound_of_a_whole_x_in_two_groups, compound_with_a_tiny_x_on_a_boundary,
]


def all_inputs() -> list:
    """Every input once, as (op, text of the first operand, text of the second or None)."""
    seen = set()
    inputs = []
    for family in FAMILIES:
        for op, a, b in family():
            # An operand of more than 34 digits would be rounded when it is read.
            if digits(a) > PRECISION or (op in TWO_DECIMALS and digits(b) > PRECISION):
                continue
            key = (op, str(a), None if b is None else str(b))
            if key not in seen:
                seen.add(key)
                inputs.append(key)
    return inputs


# The oracle.

def log_of(x_text: str):
    """ln(x), through log1p next to 1, so the digits of x - 1 are not lost."""
    t = WIDE.subtract(Decimal(x_text).copy_abs(), ONE)
    return mp.log1p(mpf(str(t))) if t.copy_abs() < Decimal("0.5") else mp.log(abs(mpf(x_text)))


def evaluate(op: str, a: str, b, dps: int):
    """The value with mpmath at dps digits, or None when the function has no finite real value there."""
    mp.dps = dps
    X = Decimal(a)
    x = mpf(a)
    ln2 = mp.log(2)
    ln10 = mp.log(10)
    if op == "exp": return mp.exp(x)
    if op == "expm1": return mp.expm1(x)
    if op == "exp2": return mp.exp(x * ln2)
    if op == "exp2m1": return mp.expm1(x * ln2)
    if op == "exp10": return mp.exp(x * ln10)
    if op == "exp10m1": return mp.expm1(x * ln10)
    if op == "ln": return log_of(a) if X > 0 else None
    if op == "logp1": return mp.log1p(x) if X > -1 else None
    if op == "sqrt": return mp.sqrt(x) if X > 0 else None
    if op == "rSqrt": return 1 / mp.sqrt(x) if X > 0 else None
    if op == "cbrt": return mp.cbrt(x) if X > 0 else -mp.cbrt(-x)
    if op in ("sin", "cos", "tan", "atan", "sinh", "cosh", "tanh", "asinh"):
        return getattr(mp, op)(x)
    if op in ("asin", "acos"):
        return getattr(mp, op)(x) if X.copy_abs() <= 1 else None
    if op == "atanh": return mp.atanh(x) if X.copy_abs() < 1 else None
    if op == "acosh": return mp.acosh(x) if X >= 1 else None
    if op in ("sinPi", "cosPi"):
        # x mod 2 is exact in decimal, and it keeps mpmath away from a huge x.
        # At a multiple of 1/2 the result is exact, so we leave it out.
        r = WIDE.remainder(X, TWO)
        if WIDE.multiply(r, TWO) == WIDE.multiply(r, TWO).to_integral_value():
            return None
        t = mp.pi * mpf(str(r))
        return mp.sin(t) if op == "sinPi" else mp.cos(t)
    if op == "atan2": return mp.atan2(x, mpf(b))
    if op in ("pow", "powr"):
        if X <= 0: return None
        return mp.exp(mpf(b) * log_of(a))
    if op == "compound":
        if X <= -1: return None
        return mp.exp(int(b) * mp.log1p(x))
    raise ValueError(op)


def looks_out_of_range(op: str, a: str, b) -> bool:
    """A quick estimate of whether x^y lies far outside decimal128, so that mpmath is not asked for 10^(10^30)."""
    if op not in ("pow", "powr", "compound"):
        return False
    mp.dps = 40
    x = mpf(a)
    if op == "compound":
        if x <= -1: return True
        log10 = int(b) * mp.log1p(x) / mp.log(10)
    else:
        if x <= 0: return True
        log10 = mpf(b) * mp.log10(x)
    return abs(log10) > 6200


def place(d: Decimal, shown: int):
    """
    Where d lies between the rounding boundaries. Returns the distance to the
    nearest boundary in units of the last place, whether that boundary is a
    midpoint, and whether the shown digits of d are too few to tell the side.
    """
    last_place = d.adjusted() - (PRECISION - 1)
    in_half_units = WIDE.multiply(d.copy_abs().scaleb(-last_place, WIDE), TWO)
    nearest = in_half_units.to_integral_value(ROUND_HALF_EVEN)
    distance = WIDE.divide(WIDE.subtract(in_half_units, nearest).copy_abs(), TWO)
    is_midpoint = int(nearest) % 2 == 1
    # Of the shown digits, 34 are above the last place. We ask for 25 digits
    # of the distance itself before we believe it.
    trusted = shown - PRECISION - 25
    cannot_tell = distance.is_zero() or distance.adjusted() < -trusted
    return distance, is_midpoint, cannot_tell


def judge(key):
    """One input: ('keep', key, lines), or the reason it is left out."""
    op, a, b = key
    try:
        if looks_out_of_range(op, a, b):
            return "out of range", key, None
        for dps in (FIRST_LOOK, SECOND_LOOK):
            v = evaluate(op, a, b, dps)
            if v is None or isinstance(v, mpc) or not mp.isfinite(v) or v == 0:
                return "no finite value", key, None
            shown = dps - SPARE_DIGITS
            d = Decimal(mp.nstr(v, shown, strip_zeros=False, min_fixed=0, max_fixed=0))
            if not -6143 <= d.adjusted() <= 6144:
                return "out of range", key, None
            distance, is_midpoint, cannot_tell = place(d, shown)
            if not cannot_tell:
                break
        else:
            # After 1,400 digits the value still sits on a boundary. For most
            # of these the result is exact.
            return "exact or not settled", key, None
    except Exception as ex:
        return "error: " + repr(ex), key, None
    if distance >= CLOSE:
        return "far", key, None

    lines = []
    for mode in MODES:
        c = context(mode)
        result = c.plus(d)
        signals = flags(c)
        # The margin is the distance to the boundary that matters in this
        # mode: a midpoint when rounding to nearest, and else a 34-digit number.
        # When the nearest boundary is the other kind, the one that matters
        # lies about half a unit away.
        margin = distance if is_midpoint == (mode in NEAREST_MODES) else Decimal("0.5")
        # A float can't hold a distance much below 1E-300, so a smaller one is
        # written from the Decimal itself.
        text = "%.6e" % float(margin) if margin >= Decimal("1E-300") else format(margin, ".6e")
        lines.append((mode, str(result), signals, text))
    return "keep", key, lines


def main() -> int:
    inputs = all_inputs()
    out = sys.stdout
    out.write(HEADER)
    counter: dict = {}
    reasons: dict = {}
    with Pool() as pool:
        for verdict, (op, a, b), lines in pool.imap(judge, inputs, chunksize=200):
            reasons[verdict] = reasons.get(verdict, 0) + 1
            if verdict != "keep":
                continue
            operands = [a] if b is None else [a, b]
            for mode, result, signals, margin in lines:
                counter[op] = counter.get(op, 0) + 1
                write_case(out, f"hard_to_round_{op}_{counter[op]:06d}", op, mode, operands, result, signals,
                           {"oracle": "mpmath", "exact": "false", "margin": margin})

    total = sum(counter.values())
    print(f"{len(inputs)} inputs: " + ", ".join(f"{k} {v}" for k, v in sorted(reasons.items())), file=sys.stderr)
    print(f"{total} cases: " + ", ".join(f"{k} {v}" for k, v in sorted(counter.items())), file=sys.stderr)
    return 1 if any(k.startswith("error") for k in reasons) else 0


if __name__ == "__main__":
    sys.exit(main())

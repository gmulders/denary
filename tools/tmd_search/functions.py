"""The functions the search knows, with their first two derivatives in mpmath.

The search uses the second derivative to know how far the result can stray
from a straight line over a run of arguments. So it is written out as a
formula, and not estimated numerically. The names are the `.d128in` section
names, so the output drops straight into
`tools/corpus/wolfram/data/special_cases.d128in`.
"""

from __future__ import annotations

from dataclasses import dataclass
from decimal import Decimal
from fractions import Fraction
from typing import Callable

from mpmath import mp, mpf


@dataclass(frozen=True)
class Function:
    name: str
    f: Callable
    d1: Callable
    d2: Callable
    # The second argument as written, for a function of two arguments.
    second: str | None = None


def _sec2(x):
    c = mp.cos(x)
    return 1 / (c * c)


def _sech2(x):
    c = mp.cosh(x)
    return 1 / (c * c)


def _define() -> dict[str, Function]:
    # These three are lazy constants, evaluated at the precision in force when
    # they are used. A plain mp.log(2) here would be frozen at the 15 digits
    # mpmath starts with, and a slope wrong in the 15th digit is a million
    # times the search threshold after a billion steps.
    pi = mp.pi
    ln2 = mp.ln2
    ln10 = mp.ln10
    fs = [
        Function("exp", mp.exp, mp.exp, mp.exp),
        Function("expm1", mp.expm1, mp.exp, mp.exp),
        Function("exp2m1", lambda x: mp.expm1(x * ln2), lambda x: ln2 * mp.power(2, x),
                 lambda x: ln2 * ln2 * mp.power(2, x)),
        Function("exp10m1", lambda x: mp.expm1(x * ln10), lambda x: ln10 * mp.power(10, x),
                 lambda x: ln10 * ln10 * mp.power(10, x)),
        Function("exp2", lambda x: mp.power(2, x), lambda x: ln2 * mp.power(2, x),
                 lambda x: ln2 * ln2 * mp.power(2, x)),
        Function("exp10", lambda x: mp.power(10, x), lambda x: ln10 * mp.power(10, x),
                 lambda x: ln10 * ln10 * mp.power(10, x)),
        Function("ln", mp.log, lambda x: 1 / x, lambda x: -1 / (x * x)),
        Function("log10", mp.log10, lambda x: 1 / (x * ln10), lambda x: -1 / (x * x * ln10)),
        Function("log2", lambda x: mp.log(x, 2), lambda x: 1 / (x * ln2), lambda x: -1 / (x * x * ln2)),
        Function("logp1", mp.log1p, lambda x: 1 / (1 + x), lambda x: -1 / ((1 + x) * (1 + x))),
        Function("log2p1", lambda x: mp.log1p(x) / ln2, lambda x: 1 / ((1 + x) * ln2),
                 lambda x: -1 / ((1 + x) * (1 + x) * ln2)),
        Function("log10p1", lambda x: mp.log1p(x) / ln10, lambda x: 1 / ((1 + x) * ln10),
                 lambda x: -1 / ((1 + x) * (1 + x) * ln10)),
        Function("sin", mp.sin, mp.cos, lambda x: -mp.sin(x)),
        Function("cos", mp.cos, lambda x: -mp.sin(x), lambda x: -mp.cos(x)),
        Function("tan", mp.tan, _sec2, lambda x: 2 * _sec2(x) * mp.tan(x)),
        Function("asin", mp.asin, lambda x: 1 / mp.sqrt(1 - x * x),
                 lambda x: x / mp.power(1 - x * x, mpf(3) / 2)),
        Function("acos", mp.acos, lambda x: -1 / mp.sqrt(1 - x * x),
                 lambda x: -x / mp.power(1 - x * x, mpf(3) / 2)),
        Function("atan", mp.atan, lambda x: 1 / (1 + x * x),
                 lambda x: -2 * x / ((1 + x * x) * (1 + x * x))),
        Function("sinh", mp.sinh, mp.cosh, mp.sinh),
        Function("cosh", mp.cosh, mp.sinh, mp.cosh),
        Function("tanh", mp.tanh, _sech2, lambda x: -2 * _sech2(x) * mp.tanh(x)),
        Function("asinh", mp.asinh, lambda x: 1 / mp.sqrt(1 + x * x),
                 lambda x: -x / mp.power(1 + x * x, mpf(3) / 2)),
        Function("acosh", mp.acosh, lambda x: 1 / mp.sqrt(x * x - 1),
                 lambda x: -x / mp.power(x * x - 1, mpf(3) / 2)),
        Function("atanh", mp.atanh, lambda x: 1 / (1 - x * x),
                 lambda x: 2 * x / ((1 - x * x) * (1 - x * x))),
        Function("sinPi", mp.sinpi, lambda x: pi * mp.cospi(x), lambda x: -pi * pi * mp.sinpi(x)),
        Function("cosPi", mp.cospi, lambda x: -pi * mp.sinpi(x), lambda x: -pi * pi * mp.cospi(x)),
        Function("tanPi", lambda x: mp.tan(pi * x), lambda x: pi * _sec2(pi * x),
                 lambda x: 2 * pi * pi * _sec2(pi * x) * mp.tan(pi * x)),
        Function("asinPi", lambda x: mp.asin(x) / pi, lambda x: 1 / (pi * mp.sqrt(1 - x * x)),
                 lambda x: x / (pi * mp.power(1 - x * x, mpf(3) / 2))),
        Function("acosPi", lambda x: mp.acos(x) / pi, lambda x: -1 / (pi * mp.sqrt(1 - x * x)),
                 lambda x: -x / (pi * mp.power(1 - x * x, mpf(3) / 2))),
        Function("atanPi", lambda x: mp.atan(x) / pi, lambda x: 1 / (pi * (1 + x * x)),
                 lambda x: -2 * x / (pi * (1 + x * x) * (1 + x * x))),
    ]
    return {f.name: f for f in fs}


FUNCTIONS = _define()


# For a function of two arguments the search holds the second one fixed and
# works on the first, so pown with n = 7 is just x^7. pown, rootn, compound and
# pow are all powers of (shift + x). The exponent is kept exact, and only turned into an mpf when
# it is used, so that it gets the precision in force, like the constants
# above.
def _number(text: str) -> Callable:
    num, den = Fraction(Decimal(text)).as_integer_ratio()
    return lambda: mpf(num) / den


def _integer(text: str) -> int:
    n = int(text)
    if n == 0:
        raise ValueError("the second argument must not be 0")
    return n


def _power_of(name: str, second: str, a: Callable, shift: int = 0) -> Function:
    return Function(
        name,
        lambda x: mp.power(shift + x, a()),
        lambda x: a() * mp.power(shift + x, a() - 1),
        lambda x: a() * (a() - 1) * mp.power(shift + x, a() - 2),
        second,
    )


def _pown(s: str) -> Function:
    n = _integer(s)
    return _power_of("pown", s, lambda: n)


def _rootn(s: str) -> Function:
    n = _integer(s)
    return _power_of("rootn", s, lambda: 1 / mpf(n))


def _compound(s: str) -> Function:
    n = _integer(s)
    return _power_of("compound", s, lambda: n, shift=1)


def _pow(s: str) -> Function:
    return _power_of("pow", s, _number(s))


# atan2(y, x) takes y first, so here x is the one that stays fixed.
def _arc_tangent_of(name: str, second: str, scale: Callable) -> Function:
    if Decimal(second) == 0:
        raise ValueError("the second argument must not be 0")
    x = _number(second)
    return Function(
        name,
        lambda y: mp.atan2(y, x()) / scale(),
        lambda y: x() / (scale() * (x() * x() + y * y)),
        lambda y: -2 * x() * y / (scale() * (x() * x() + y * y) ** 2),
        second,
    )


def _atan2(s: str) -> Function:
    return _arc_tangent_of("atan2", s, lambda: 1)


def _atan2_pi(s: str) -> Function:
    return _arc_tangent_of("atan2Pi", s, lambda: mp.pi)


TWO_ARGUMENTS: dict[str, Callable[[str], Function]] = {
    "pown": _pown,
    "rootn": _rootn,
    "compound": _compound,
    "pow": _pow,
    "atan2": _atan2,
    "atan2Pi": _atan2_pi,
}


def function_for(op: str, second: str | None) -> Function:
    """Return the function to search, with its second argument when it takes one."""
    if op in FUNCTIONS:
        if second is not None:
            raise ValueError(f"{op} takes one argument, so --second does not apply")
        return FUNCTIONS[op]
    if second is None:
        raise ValueError(f"{op} takes two arguments; give the second one with --second")
    return TWO_ARGUMENTS[op](second)

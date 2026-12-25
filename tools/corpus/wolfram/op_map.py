"""
The Wolfram expression for each operation.

Each operand goes in as an exact number, so Wolfram works with the value the
operand really has, and not with a rounded one.
"""

from .model import Dec128, OpKind

_EXTREME_ADJ_THRESHOLD = 39


def _operand_adj(v: Dec128) -> int:
    return v.exponent + len(str(v.coefficient)) - 1


def dec128_to_rational(v: Dec128) -> str:
    """The operand as an exact Wolfram number: 7 stays 7, 1.23 becomes
    Rational[123,10^2], and 1E+3 becomes 1*10^3."""
    if not v.is_finite:
        raise ValueError(f"Cannot convert non-finite {v.special.value} to rational")
    sign = "-" if v.sign else ""
    if v.exponent >= 0:
        if v.exponent == 0:
            return f"{sign}{v.coefficient}"
        return f"{sign}{v.coefficient}*10^{v.exponent}"
    else:
        return f"Rational[{sign}{v.coefficient},10^{-v.exponent}]"


_UNARY_TEMPLATES = {
    OpKind.EXP:    "Exp[{x}]",
    OpKind.EXPM1:  "Subtract[Exp[{x}],1]",
    OpKind.EXP2M1: "Subtract[Power[2,{x}],1]",
    OpKind.EXP10M1: "Subtract[Power[10,{x}],1]",
    OpKind.EXP2:   "Power[2,{x}]",
    OpKind.EXP10:  "Power[10,{x}]",
    OpKind.LN:     "Log[{x}]",
    OpKind.LOGP1:  "Log[Plus[1,{x}]]",
    OpKind.LOG2P1: "Log[2,Plus[1,{x}]]",
    OpKind.LOG10P1: "Log[10,Plus[1,{x}]]",
    OpKind.LOG10:  "Log[10,{x}]",
    OpKind.LOG2:   "Log[2,{x}]",
    OpKind.SIN:    "Sin[{x}]",
    OpKind.COS:    "Cos[{x}]",
    OpKind.TAN:    "Tan[{x}]",
    OpKind.ASIN:   "ArcSin[{x}]",
    OpKind.ACOS:   "ArcCos[{x}]",
    OpKind.ATAN:   "ArcTan[{x}]",
    OpKind.SINH:   "Sinh[{x}]",
    OpKind.COSH:   "Cosh[{x}]",
    OpKind.TANH:   "Tanh[{x}]",
    OpKind.ASINH:  "ArcSinh[{x}]",
    OpKind.ACOSH:  "ArcCosh[{x}]",
    OpKind.ATANH:  "ArcTanh[{x}]",
    OpKind.SINPI:  "Sin[Times[Pi,{x}]]",
    OpKind.COSPI:  "Cos[Times[Pi,{x}]]",
    OpKind.TANPI:  "Divide[Sin[Times[Pi,{x}]],Cos[Times[Pi,{x}]]]",
    OpKind.ASINPI: "Divide[ArcSin[{x}],Pi]",
    OpKind.ACOSPI: "Divide[ArcCos[{x}],Pi]",
    OpKind.ATANPI: "Divide[ArcTan[{x}],Pi]",
    OpKind.SQRT:   "Sqrt[{x}]",
    OpKind.RSQRT:  "Power[{x},Rational[-1,2]]",
    # Surd takes the real cube root. Power[x, 1/3] would give the
    # principal complex root for a negative argument.
    OpKind.CBRT:   "Surd[{x}, 3]",
}

_BINARY_TEMPLATES = {
    OpKind.ADD:      "Plus[{x},{y}]",
    OpKind.SUBTRACT: "Subtract[{x},{y}]",
    OpKind.MULTIPLY: "Times[{x},{y}]",
    OpKind.DIVIDE:   "Divide[{x},{y}]",
    # Wolfram's ArcTan[x, y] is atan2(y, x), so the operands go in swapped.
    OpKind.ATAN2:    "ArcTan[{y},{x}]",
    OpKind.ATAN2PI:  "Divide[ArcTan[{y},{x}],Pi]",
    OpKind.HYPOT:    "Sqrt[Plus[Power[{x},2],Power[{y},2]]]",
    OpKind.POW:      "Power[{x},{y}]",
    OpKind.POWR:     "Power[{x},{y}]",
}

_TERNARY_TEMPLATES = {
    OpKind.FMA: "Plus[Times[{x},{y}],{z}]",
}


_LOG_BASE_P1 = {OpKind.LOG2P1: 2, OpKind.LOG10P1: 10}
_EXP_BASE_M1 = {OpKind.EXP2M1: 2, OpKind.EXP10M1: 10}


def build_expression(kind: OpKind, operands: tuple[Dec128, ...]) -> str:
    """The Wolfram expression for one operation; the backend asks for its value."""
    # At the far ends Wolfram would have to work with 1 + x as a rational of
    # thousands of digits, which is slow. So there it gets the first terms of
    # the series instead. For a tiny x the terms left out are below 1E-44 of a
    # unit in the last place. For logp1 of a huge x, leaving out the 1 moves
    # the value by at most 1E-8 of a unit, so only a value that close to a
    # boundary could come out wrong.
    if kind == OpKind.LOGP1 and operands[0].is_finite and _operand_adj(operands[0]) > _EXTREME_ADJ_THRESHOLD:
        x = dec128_to_rational(operands[0])
        return f"Log[{x}]"

    if kind == OpKind.LOGP1 and operands[0].is_finite and _operand_adj(operands[0]) < -_EXTREME_ADJ_THRESHOLD:
        x = dec128_to_rational(operands[0])
        return f"Subtract[{x},Divide[Power[{x},2],2]]"

    if kind in _LOG_BASE_P1 and operands[0].is_finite and _operand_adj(operands[0]) > _EXTREME_ADJ_THRESHOLD:
        x = dec128_to_rational(operands[0])
        return f"Log[{_LOG_BASE_P1[kind]},{x}]"

    if kind in _LOG_BASE_P1 and operands[0].is_finite and _operand_adj(operands[0]) < -_EXTREME_ADJ_THRESHOLD:
        x = dec128_to_rational(operands[0])
        return f"Divide[Subtract[{x},Divide[Power[{x},2],2]],Log[{_LOG_BASE_P1[kind]}]]"

    if kind == OpKind.EXPM1 and operands[0].is_finite and _operand_adj(operands[0]) < -_EXTREME_ADJ_THRESHOLD:
        x = dec128_to_rational(operands[0])
        return f"Plus[{x},Divide[Power[{x},2],2]]"

    # exp2m1 and exp10m1 are expm1 of y = x * ln(b), with the same shortcut.
    if kind in _EXP_BASE_M1 and operands[0].is_finite and _operand_adj(operands[0]) < -_EXTREME_ADJ_THRESHOLD:
        y = f"Times[{dec128_to_rational(operands[0])},Log[{_EXP_BASE_M1[kind]}]]"
        return f"Plus[{y},Divide[Power[{y},2],2]]"

    if kind in _UNARY_TEMPLATES:
        x = dec128_to_rational(operands[0])
        return _UNARY_TEMPLATES[kind].format(x=x)

    if kind in _BINARY_TEMPLATES:
        x = dec128_to_rational(operands[0])
        y = dec128_to_rational(operands[1])
        # Wolfram raises an exact rational to an exact integer power before N
        # gets a say, and a 34-digit base to the 10^19 never finishes. The
        # pown mapping below sidesteps that with Exp[n Log[x]], so do the same
        # here once the integer exponent is past anything a sane expansion
        # could handle. Only a positive base takes this road; the negative
        # ones in the corpus never pair with an exponent this wide.
        if kind in (OpKind.POW, OpKind.POWR) and not operands[0].sign \
                and operands[1].exponent >= 0 \
                and operands[1].coefficient * 10 ** operands[1].exponent > 10 ** 6:
            return f"Exp[Times[{y},Log[{x}]]]"
        return _BINARY_TEMPLATES[kind].format(x=x, y=y)

    if kind in _TERNARY_TEMPLATES:
        x = dec128_to_rational(operands[0])
        y = dec128_to_rational(operands[1])
        z = dec128_to_rational(operands[2])
        return _TERNARY_TEMPLATES[kind].format(x=x, y=y, z=z)

    if kind == OpKind.ROOTN:
        x = dec128_to_rational(operands[0])
        n = dec128_to_rational(operands[1])
        # Negative x with odd n: compute -(|x|^(1/n))
        if operands[0].sign and operands[1].coefficient and operands[1].coefficient % 2 != 0:
            abs_x = dec128_to_rational(Dec128.finite(0, operands[0].coefficient, operands[0].exponent))
            return f"-Power[{abs_x},Rational[1,{n}]]"
        return f"Power[{x},Rational[1,{n}]]"

    if kind == OpKind.POWN:
        x = dec128_to_rational(operands[0])
        n = dec128_to_rational(operands[1])
        n_val = operands[1].coefficient * (10 ** max(0, operands[1].exponent))
        if operands[0].sign:
            abs_x = dec128_to_rational(Dec128.finite(0, operands[0].coefficient, operands[0].exponent))
            sign_prefix = "-" if n_val % 2 != 0 else ""
            # Use Exp[n*Log[x]] for large n to avoid expanding huge integer powers
            if n_val > 1000:
                return f"{sign_prefix}Exp[Times[{n},Log[{abs_x}]]]"
            return f"{sign_prefix}Power[{abs_x},{n}]"
        if n_val > 1000:
            return f"Exp[Times[{n},Log[{x}]]]"
        return f"Power[{x},{n}]"

    if kind == OpKind.COMPOUND:
        x = dec128_to_rational(operands[0])
        n = dec128_to_rational(operands[1])
        # For a tiny x, Exp[n Log[1 + x]] is slow in Wolfram, so it gets the
        # binomial series up to x^3 instead. The next term is about
        # (n x)^4 / 24, so the series is only used while n x stays below 1E-15.
        n_val = operands[1].coefficient * 10 ** max(0, operands[1].exponent)
        if _operand_adj(operands[0]) < -17 \
                and n_val * operands[0].coefficient * 10 ** 15 < 10 ** -operands[0].exponent:
            return f"Plus[1,Times[{n},{x}],Times[{n},({n}-1)/2,Power[{x},2]],Times[{n},({n}-1),({n}-2)/6,Power[{x},3]]]"
        # Use Exp[n*Log[1+x]] to avoid Wolfram expanding huge integer powers
        return f"Exp[Times[{n},Log[Plus[1,{x}]]]]"

    raise ValueError(f"No Wolfram mapping for {kind}")

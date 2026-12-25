"""
Recompute every constant table in the library and compare.

The transcendentals lean on constants such as pi and ln 10 and their
reciprocals, on lookup tables such as ln(r) and atan(k/20), on the digits of
2/pi for Payne-Hanek reduction, and on minimax polynomials. All of them are
literals in the Kotlin code. So a digit that went wrong when a table was
pasted would go unnoticed by the code, and the corpora would only catch it
if a case happened to land on it. This script reads the literals back out of
the code and recomputes each constant and table entry with mpmath at 120
digits or more. For every polynomial it measures the real maximum error over
its interval, and holds it against the error its header claims. That is the
error of the polynomial as stored, with the rounding of its coefficients.

Usage:
    uv run python tools/verify_tables.py

Exits non-zero when anything disagrees.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

from mpmath import mp, mpf, pi, log, exp, sin, cos, atan, asinh, acosh, atanh, sinh, cosh, sqrt, expm1

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "lib/src/commonMain/kotlin/io/github/gmulders/denary"

BINARY_SCALE = 2 ** 252

mp.dps = 120

failures = 0


def report(ok: bool, name: str, detail: str) -> None:
    global failures
    if not ok:
        failures += 1
    print(f"{'OK  ' if ok else 'FAIL'} {name}: {detail}")


def read(path: str) -> str:
    return (SRC / path).read_text()


def parse_uint256_arrays(text: str) -> dict:
    """Every `val NAME = arrayOf(UInt256(...), ...)` as name -> list of (value, comment)."""
    out = {}
    for m in re.finditer(r"val (\w+)(?:: *[\w<>]+)? *= *arrayOf\((.*?)\n\)", text, re.S):
        entries = []
        for line in m.group(2).splitlines():
            e = re.search(r"UInt256\(0x([0-9a-f]+)uL, *0x([0-9a-f]+)uL, *0x([0-9a-f]+)uL, *0x([0-9a-f]+)uL\)(.*)", line)
            if e:
                words = [int(e.group(i), 16) for i in range(1, 5)]
                value = (words[0] << 192) | (words[1] << 128) | (words[2] << 64) | words[3]
                entries.append((value, e.group(5)))
        if entries:
            out[m.group(1)] = entries
    return out


def parse_decimal_constants(text: str) -> dict:
    return {m.group(1): int(m.group(2))
            for m in re.finditer(r"val (\w+): UInt256 = uint256FromDecimalString\(\s*\"(\d+)\"", text)}


def parse_hex_constants(text: str) -> dict:
    out = {}
    for m in re.finditer(r"val (\w+) = UInt256\(0x([0-9a-f]+)uL, *0x([0-9a-f]+)uL, *0x([0-9a-f]+)uL, *0x([0-9a-f]+)uL\)", text):
        words = [int(m.group(i), 16) for i in range(2, 6)]
        out[m.group(1)] = (words[0] << 192) | (words[1] << 128) | (words[2] << 64) | words[3]
    return out


def header_before(text: str, name: str) -> str:
    """The run of // comment lines right above the line declaring `val NAME`."""
    idx = text.index(f"val {name}")
    lines = text[:text.rfind("\n", 0, idx)].splitlines()
    out = []
    while lines and lines[-1].startswith("//"):
        out.insert(0, lines.pop()[2:].strip())
    return " ".join(out)


def check_scaled(name: str, actual: int, exact, scale: int) -> None:
    """[actual] should be [exact] * [scale], rounded to nearest or down."""
    scaled = exact * scale
    nearest = int(mp.nint(scaled))
    floored = int(mp.floor(scaled))
    if actual == nearest:
        report(True, name, "correctly rounded")
    elif actual == floored:
        report(True, name, "truncated (one below the correctly rounded value)")
    else:
        report(False, name, f"off by {actual - nearest} units from the correctly rounded value")


def check_table(name: str, entries: list, f, expected_len: int) -> None:
    if len(entries) != expected_len:
        report(False, name, f"{len(entries)} entries, expected {expected_len}")
        return
    worst = 0
    how = set()
    for k, (value, _) in enumerate(entries):
        scaled = f(k) * BINARY_SCALE
        nearest = int(mp.nint(scaled))
        delta = value - nearest
        worst = max(worst, abs(delta))
        how.add("nearest" if delta == 0 else "floor" if delta == -1 and value == int(mp.floor(scaled)) else "off")
    if "off" in how:
        report(False, name, f"an entry is off by up to {worst} units at scale 2^252")
    else:
        report(True, name, f"{expected_len} entries, " + " and ".join(sorted(how)) + " rounded")


def _ratio(g):
    """g(sqrt(t)) / sqrt(t), with the limit 1 at t = 0."""
    return lambda t: mpf(1) if t == 0 else g(sqrt(t)) / sqrt(t)


POLYNOMIALS = {
    # name: (file, lower, upper, target function of the polynomial variable)
    "SIN_MINIMAX_COEFFS": ("trig/TrigTables.kt", 0, (pi / 128) ** 2, _ratio(sin)),
    "COS_MINIMAX_COEFFS": ("trig/TrigTables.kt", 0, (pi / 128) ** 2, lambda t: cos(sqrt(t))),
    "ATAN_MINIMAX_COEFFS": ("trig/TrigTables.kt", 0, mpf("0.1005") ** 2, _ratio(atan)),
    "ASINH_MINIMAX_COEFFS": ("trig/HyperbolicTables.kt", 0, mpf("0.01"), _ratio(asinh)),
    "ACOSH_MINIMAX_COEFFS": ("trig/HyperbolicTables.kt", 0, mpf("0.1"),
                             lambda t: mpf(1) if t == 0 else acosh(1 + t) / sqrt(2 * t)),
    "ATANH_MINIMAX_COEFFS": ("trig/HyperbolicTables.kt", 0, mpf("0.01"), _ratio(atanh)),
    "SINH_MINIMAX_COEFFS": ("trig/HyperbolicTables.kt", 0, mpf("0.25"), _ratio(sinh)),
    "COSH_MINIMAX_COEFFS": ("trig/HyperbolicTables.kt", 0, mpf("0.25"), lambda t: cosh(sqrt(t))),
    "LN_MINIMAX_COEFFS": ("log/LnTables.kt", mpf("-0.1"), mpf("0.1"),
                          lambda u: mpf(1) if u == 0 else log(1 + u) / u),
    "EXP_MINIMAX_COEFFS": ("exp/ExpTables.kt", mpf("-0.018"), mpf("0.018"), exp),
    "EXPM1_MINIMAX_COEFFS": ("exp/ExpTables.kt", 0, mpf(1) / 64,
                             lambda s: mpf(1) if s == 0 else expm1(s) / s),
}


def polynomial_from(entries: list) -> list:
    """Signed coefficients c_0..c_N as mpf, from the c_N-first array with (neg) marks."""
    coeffs = []
    for value, comment in entries:
        m = re.search(r"c_(\d+)", comment)
        if not m:
            raise ValueError(f"entry without a c_N tag: {comment}")
        sign = -1 if "(neg)" in comment else 1
        coeffs.append((int(m.group(1)), sign * mpf(value) / BINARY_SCALE))
    coeffs.sort()
    degrees = [d for d, _ in coeffs]
    if degrees != list(range(len(coeffs))):
        raise ValueError(f"degrees are not 0..N: {degrees}")
    return [c for _, c in coeffs]


def horner(coeffs: list, x):
    acc = mpf(0)
    for c in reversed(coeffs):
        acc = acc * x + c
    return acc


def check_polynomial(name: str, entries: list, header: str, lo, hi, f, points: int = 1200) -> None:
    coeffs = polynomial_from(entries)
    claimed_terms = re.search(r"using (\d+) terms", header)
    claimed_error = re.search(r"maximum error of ~([0-9.]+e-?\d+)", header)
    if claimed_terms and int(claimed_terms.group(1)) != len(coeffs):
        report(False, name, f"header says {claimed_terms.group(1)} terms, array has {len(coeffs)}")
        return
    # A minimax polynomial's error peaks at both ends of the interval and at
    # points in between. So we look at the ends, and at Chebyshev nodes,
    # which crowd towards the ends, as the peaks do.
    lo, hi = mpf(lo), mpf(hi)
    xs = [lo, hi] + [(lo + hi) / 2 + (hi - lo) / 2 * cos(pi * (2 * k + 1) / (2 * points)) for k in range(points)]
    worst = mpf(0)
    for x in xs:
        worst = max(worst, abs(horner(coeffs, x) - f(x)))
    # The header's maximum error is the error of the polynomial as stored,
    # with its coefficients rounded to 2^-252, because that is the polynomial
    # the code evaluates. What we measure here may come out a little above
    # it, because the header gives only two digits, and a little below,
    # because the Chebyshev nodes miss the exact peaks. If the header is more
    # than four times what we measure, it is left over from an earlier fit.
    detail = f"{len(coeffs)} terms, measured max error {mp.nstr(worst, 3)}"
    if claimed_error:
        claimed = mpf(claimed_error.group(1))
        detail += f" against ~{claimed_error.group(1)} in the header"
        report(worst <= mpf("1.25") * claimed and worst > claimed / 4, name, detail)
    else:
        report(False, name, detail + ", header states no maximum error")


def main() -> int:
    constants_text = read("internal/MathConstants.kt")
    dec = parse_decimal_constants(constants_text)
    hexes = parse_hex_constants(constants_text)

    e40, e76 = 10 ** 40, 10 ** 76
    ln10, ln2 = log(10), log(2)
    check_scaled("LN10_SCALED", dec["LN10_SCALED"], ln10, e40)
    check_scaled("INV_LN10_SCALED", dec["INV_LN10_SCALED"], 1 / ln10, e40)
    check_scaled("LN10_EXTENDED", dec["LN10_EXTENDED"], ln10, e76)
    check_scaled("INV_LN10_EXTENDED", dec["INV_LN10_EXTENDED"], 1 / ln10, e76)
    check_scaled("LN2_EXTENDED", dec["LN2_EXTENDED"], ln2, e76)
    check_scaled("INV_LN2_EXTENDED", dec["INV_LN2_EXTENDED"], 1 / ln2, e76)
    check_scaled("PI_HALF_HI", dec["PI_HALF_HI"], pi / 2, e40)
    check_scaled("PI_HALF_HI * 10^36 + PI_HALF_LO", dec["PI_HALF_HI"] * 10 ** 36 + dec["PI_HALF_LO"], pi / 2, e76)
    pi_half_112 = (dec["PI_HALF_HI"] * 10 ** 36 + dec["PI_HALF_LO"]) * 10 ** 36 + dec["PI_HALF_TAIL"]
    check_scaled("(PI_HALF_HI * 10^36 + PI_HALF_LO) * 10^36 + PI_HALF_TAIL", pi_half_112, pi / 2, 10 ** 112)
    check_scaled("TWO_OVER_PI_SCALED", dec["TWO_OVER_PI_SCALED"], 2 / pi, e40)
    check_scaled("PI_SCALED", dec["PI_SCALED"], pi, e76)
    check_scaled("PI_OVER_4_SCALED", dec["PI_OVER_4_SCALED"], pi / 4, e76)
    check_scaled("THREE_PI_OVER_4_SCALED", dec["THREE_PI_OVER_4_SCALED"], 3 * pi / 4, e76)
    check_scaled("PI_HALF_SCALED", dec["PI_HALF_SCALED"], pi / 2, e76)
    report(hexes["BINARY_ONE"] == BINARY_SCALE, "BINARY_ONE", "2^252")
    check_scaled("PI_HALF_BIN", hexes["PI_HALF_BIN"], pi / 2, BINARY_SCALE)

    ln_arrays = parse_uint256_arrays(read("log/LnTables.kt"))
    check_table("LN_TABLE_BIN", ln_arrays["LN_TABLE_BIN"], lambda i: log(mpf(10 + i) / 10), 90)
    trig_arrays = parse_uint256_arrays(read("trig/TrigTables.kt"))
    check_table("ATAN_TABLE_BIN", trig_arrays["ATAN_TABLE_BIN"], lambda k: atan(mpf(k) / 20), 21)
    exp_arrays = parse_uint256_arrays(read("exp/ExpTables.kt"))
    check_table("EXPM1_TABLE", exp_arrays["EXPM1_TABLE"], lambda k: expm1(mpf(k) / 64), 64)

    two_over_pi = read("trig/TwoOverPiTable.kt")
    limbs = re.search(r"val TWO_OVER_PI_DIGITS: ULongArray = ulongArrayOf\((.*?)\n\)", two_over_pi, re.S)
    limbs = [int(x) for x in re.findall(r"(\d+)uL", limbs.group(1))]
    digits = "".join(f"{limb:018d}" for limb in limbs)
    with mp.workdps(len(digits) + 40):
        expected = mp.nstr(2 / pi, len(digits) + 20, strip_zeros=False)[2:len(digits) + 2]
    if digits == expected:
        report(True, "TWO_OVER_PI_DIGITS", f"{len(limbs)} limbs, {len(digits)} digits of 2/pi agree")
    else:
        first = next(i for i, (a, b) in enumerate(zip(digits, expected)) if a != b)
        report(False, "TWO_OVER_PI_DIGITS", f"{len(limbs)} limbs; first wrong digit at position {first}")

    arrays = {**ln_arrays, **trig_arrays, **exp_arrays, **parse_uint256_arrays(read("trig/HyperbolicTables.kt"))}
    texts = {p: read(p) for p in {spec[0] for spec in POLYNOMIALS.values()}}
    for name, (path, lo, hi, f) in POLYNOMIALS.items():
        check_polynomial(name, arrays[name], header_before(texts[path], name), lo, hi, f)

    print()
    if failures:
        print(f"{failures} check(s) failed")
        return 1
    print("every constant, table and polynomial agrees with mpmath")
    return 0


if __name__ == "__main__":
    sys.exit(main())

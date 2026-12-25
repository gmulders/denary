"""
The Wolfram side of the oracle.

One Wolfram kernel stays running for the whole run. For each expression
from op_map.py it gives the first 35 digits of the value, and a few facts
about where the value lies between two decimal128 numbers. Both go into a
SQLite cache, keyed by the expression. So a case in five rounding modes
asks Wolfram only once, and a later run needs Wolfram only for new
expressions.
"""

from __future__ import annotations

import hashlib
import os
import re
import sqlite3
import subprocess
from dataclasses import dataclass
from pathlib import Path
from typing import Optional

from .model import Operation
from .op_map import build_expression

_DEFAULT_CACHE_PATH = Path(__file__).parent / ".wolfram_cache.db"


_EMIN = -6143
_EMAX = 6144
_ETINY = -6176
_PRECISION = 34
_MAX_COEFF = 10**_PRECISION - 1
_ETOP = _EMAX - _PRECISION + 1

_MARGIN_FLOOR = 36

# Unique delimiters that won't appear in mathematical output
_BEGIN = "<<::RESULT_BEGIN::>>"
_END = "<<::RESULT_END::>>"


def _parse_wolfram_real(s: str) -> float:
    """Parse a Wolfram arbitrary-precision real into a Python float.

    Wolfram's InputForm decorates these reals in ways that float() rejects,
    and the exact decorations vary by Wolfram version: a `precision tag
    (e.g. `1.`50.*^-36`), `*^` for the exponent, and line wrapping that
    splits a long mantissa across physical lines with backslashes and
    indentation. A decimal real has no valid internal whitespace, backslash,
    or precision tag, so we strip all three before converting."""
    s = re.sub(r"[\s\\]", "", s)
    s = s.replace("*^", "e")
    s = re.sub(r"`[0-9.]*", "", s)
    return float(s)


@dataclass(frozen=True)
class BackendResult:
    value_str: str
    is_exact: bool
    midpoint_sign: int
    is_subnormal: bool
    overflows: bool
    margin_lo: float
    margin_hi: float
    margin_tie: float

class WolframBackend:
    """A running Wolfram kernel, with the SQLite cache in front of it."""

    def __init__(self, cache_path: Optional[Path] = None):
        self._cache_path = cache_path or _DEFAULT_CACHE_PATH
        self._db: Optional[sqlite3.Connection] = None
        self._proc: Optional[subprocess.Popen] = None
        self._hits = 0
        self._misses = 0
        self._wolframscript = os.environ.get("WOLFRAMSCRIPT", "wolframscript")
        self._ensure_db()

    def evaluate(self, op: Operation) -> BackendResult:
        """Build expression from operation, evaluate, return all properties."""
        expr = build_expression(op.kind, op.operands)
        value_str = self._evaluate_value(expr)
        props = self._get_properties(expr)
        return BackendResult(
            value_str=value_str,
            is_exact=bool(props[0]),
            is_subnormal=bool(props[1]),
            midpoint_sign=int(props[2]),
            overflows=bool(props[3]),
            margin_lo=float(props[4]),
            margin_hi=float(props[5]),
            margin_tie=float(props[6]),
        )


    def _evaluate_value(self, expr: str) -> str:
        """The first 35 digits of the value, from the cache or else from
        Wolfram, as a string such as '49999...4E-59'."""
        cached = self._cache_get(expr)
        if cached is not None:
            self._hits += 1
            return cached

        self._misses += 1
        result = self._compute_exact_value(expr)
        self._cache_put(expr, result)
        return result

    def _compute_exact_value(self, expr: str) -> str:
        """Ask Wolfram for the first 35 digits of the value. It computes them
        exactly and cuts them off, without rounding, and the facts from
        _check_properties tell what lies beyond them."""
        n = _PRECISION
        query = (
            f'Module[{{v = {expr}}},'
            f' If[v == 0, {{0, 0, 0}},'
            f'  Module[{{a = Floor[Log10[Abs[v]]]}},'
            f'   {{If[v < 0, -1, 1], a, IntegerPart[Abs[v] * 10^({n} - a)]}}]]]'
        )
        raw = self._evaluate_symbolic(query)

        raw = raw.strip().strip("{}")
        parts = [p.strip() for p in raw.split(",")]
        if len(parts) != 3:
            raise WolframError(f"Unexpected value response: {raw}")

        sign_val = int(parts[0])
        adjusted = int(parts[1])
        coeff = parts[2]

        if sign_val == 0:
            return "0"
        if not coeff.isdigit():
            raise WolframError(f"Non-integer coefficient: {coeff}")

        sign = "-" if sign_val < 0 else ""
        exp = adjusted - n
        return f"{sign}{coeff}E{exp}"

    def _evaluate_symbolic(self, expr: str) -> str:
        """Evaluate an expression symbolically and return the raw string."""
        proc = self._ensure_proc()
        wolfram_code = (
            f'Print["{_BEGIN}"]; '
            f'Print[ToString[{expr}, InputForm]]; '
            f'Print["{_END}"];\n'
        )
        try:
            proc.stdin.write(wolfram_code)
            proc.stdin.flush()
        except (BrokenPipeError, OSError):
            self._proc = None
            proc = self._ensure_proc()
            proc.stdin.write(wolfram_code)
            proc.stdin.flush()

        collecting = False
        result_lines = []
        max_lines = 200
        lines_read = 0
        while lines_read < max_lines:
            line = proc.stdout.readline()
            if not line:
                break
            lines_read += 1
            line = line.rstrip('\n')
            if _END in line:
                break
            if collecting:
                result_lines.append(line)
            if _BEGIN in line:
                collecting = True
        return ''.join(result_lines).strip()

    def close(self):
        """Shut down subprocess and close the cache."""
        if self._proc is not None:
            try:
                self._proc.stdin.write("Exit[]\n")
                self._proc.stdin.flush()
                self._proc.wait(timeout=5)
            except Exception:
                try:
                    self._proc.kill()
                except Exception:
                    pass
            self._proc = None
        if self._db is not None:
            self._db.close()
            self._db = None

    @property
    def stats(self) -> dict:
        return {"hits": self._hits, "misses": self._misses}

    def _ensure_proc(self) -> subprocess.Popen:
        """Start or return the persistent wolframscript process."""
        if self._proc is not None and self._proc.poll() is None:
            return self._proc

        try:
            self._proc = subprocess.Popen(
                [self._wolframscript],
                stdin=subprocess.PIPE,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
                text=True,
                bufsize=1,
            )
        except FileNotFoundError:
            raise WolframError(
                "wolframscript not found. Install Wolfram Engine or set "
                "WOLFRAMSCRIPT environment variable."
            )

        # Turn off line wrapping, so each answer comes back on one line. And
        # Wolfram decides Floor, IntegerPart and a comparison on an exact value
        # by working out more digits until it is sure, but by default it stops
        # after 50 extra digits. That is too few for a huge trig argument or a
        # value very close to a boundary, so there is no limit.
        self._proc.stdin.write("$PageWidth = Infinity; $MaxExtraPrecision = Infinity;\n")
        self._proc.stdin.flush()
        # Wait for kernel to be ready
        ready_code = f'Print["{_BEGIN}"]; Print["ready"]; Print["{_END}"];\n'
        self._proc.stdin.write(ready_code)
        self._proc.stdin.flush()

        max_lines = 100
        for _ in range(max_lines):
            line = self._proc.stdout.readline()
            if not line:
                raise WolframError("wolframscript failed to start")
            if _END in line:
                break

        return self._proc

    def _ensure_db(self):
        """Initialize SQLite cache."""
        self._db = sqlite3.connect(str(self._cache_path), check_same_thread=False)
        self._db.execute("""
            CREATE TABLE IF NOT EXISTS cache (
                key TEXT PRIMARY KEY,
                expr TEXT NOT NULL,
                value TEXT NOT NULL,
                is_exact INTEGER NOT NULL,
                is_subnormal INTEGER NOT NULL,
                midpoint_sign INTEGER NOT NULL,
                overflows INTEGER NOT NULL,
                margin_lo REAL NOT NULL DEFAULT 0.5,
                margin_hi REAL NOT NULL DEFAULT 0.5,
                margin_tie REAL NOT NULL DEFAULT 0.5
            )
        """)
        self._db.commit()

    def _cache_key(self, expr: str) -> str:
        return hashlib.sha256(expr.encode()).hexdigest()[:24]

    def _cache_get(self, expr: str) -> Optional[str]:
        if self._db is None:
            return None
        key = self._cache_key(expr)
        row = self._db.execute(
            "SELECT value FROM cache WHERE key = ?", (key,)
        ).fetchone()
        return row[0] if row else None

    def _cache_put(self, expr: str, value: str):
        if self._db is None:
            return
        key = self._cache_key(expr)
        props = self._check_properties(expr)
        is_exact, is_subnormal, midpoint_sign, overflows = props[:4]
        margin_lo, margin_hi, margin_tie = props[4], props[5], props[6]
        self._db.execute(
            "INSERT OR REPLACE INTO cache"
            " (key, expr, value, is_exact, is_subnormal, midpoint_sign, overflows,"
            "  margin_lo, margin_hi, margin_tie)"
            " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            (key, expr, value, is_exact, is_subnormal, midpoint_sign, overflows,
             margin_lo, margin_hi, margin_tie),
        )
        self._db.commit()

    def _get_properties(self, expr: str) -> tuple:
        """Get all cached properties for an expression.
        Returns (is_exact, is_subnormal, midpoint_sign, overflows,
                 margin_lo, margin_hi, margin_tie)."""
        if self._db is None:
            raise WolframError("No cache")
        key = self._cache_key(expr)
        row = self._db.execute(
            "SELECT is_exact, is_subnormal, midpoint_sign, overflows,"
            "       margin_lo, margin_hi, margin_tie"
            " FROM cache WHERE key = ?", (key,)
        ).fetchone()
        if row is None:
            raise WolframError(f"No cached properties for: {expr[:80]}")
        return row

    def _check_properties(self, expr: str) -> tuple[int, int, int, int, float, float, float]:
        """Ask Wolfram, in one call, where the value lies between the two
        decimal128 numbers around it.

        Wolfram scales the value so that its last digit, or the last digit a
        subnormal can have, sits just before the decimal point. The fraction
        behind the point, fp, is then what rounding has to cut off. The
        answers come back in this order:

        - is_exact: fp is 0, so the value needs no rounding.
        - is_subnormal: the value lies between 0 and 1E-6143.
        - midpoint_sign: -1, 0 or +1 as fp lies below, on or above 1/2.
        - overflows: the value lies above the largest decimal128 number.
        - margin_lo, margin_hi and margin_tie: how far fp lies from 0, from 1
          and from 1/2, so the distances to the two neighbours and to the tie.

        A margin below 1E-36 comes back as 1E-36, because a Python float
        cannot hold the tiny ones, such as 1E-5000.
        """
        max_finite = f"{_MAX_COEFF}*10^({_ETOP})"
        mf = _MARGIN_FLOOR
        combined = (
            f'Module[{{v = {expr}}},'
            f' If[v == 0, {{True, False, 0, False, 0.5, 0.5, 0.5}},'
            f'  With[{{n = Min[{_PRECISION - 1} - Floor[Log10[Abs[v]]], {-_ETINY}]}},'
            f'   With[{{fp = FractionalPart[Abs[v] * 10^n]}},'
            f'    {{fp == 0,'
            f'     0 < Abs[v] && Abs[v] < 10^({_EMIN}),'
            f'     Sign[fp - 1/2],'
            f'     Abs[v] > {max_finite},'
            f'     N[Max[fp, 10^-{mf}], 50],'
            f'     N[Max[1 - fp, 10^-{mf}], 50],'
            f'     N[Max[Abs[fp - 1/2], 10^-{mf}], 50]}}]]]]'
        )
        raw = self._evaluate_symbolic(combined)

        raw = raw.replace("\\ >", "").replace("\n", "")
        raw = raw.strip().strip("{}")
        parts = [p.strip() for p in raw.split(",")]
        if len(parts) != 7:
            raise WolframError(f"Unexpected response from properties check: {raw}")

        is_exact = 1 if parts[0] == "True" else 0
        is_subnormal = 1 if parts[1] == "True" else 0
        midpoint_sign = int(parts[2])
        overflows = 1 if parts[3] == "True" else 0
        margin_lo = _parse_wolfram_real(parts[4])
        margin_hi = _parse_wolfram_real(parts[5])
        margin_tie = _parse_wolfram_real(parts[6])
        return (is_exact, is_subnormal, midpoint_sign, overflows,
                margin_lo, margin_hi, margin_tie)


class WolframError(Exception):
    """Raised when wolframscript is unavailable or returns an error."""
    pass

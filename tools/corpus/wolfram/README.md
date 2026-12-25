# The Wolfram corpus generator

Generates the d128test corpus of denary, mostly for the transcendental
functions. Each case gets its result and signals from the Wolfram Engine,
or from the rules of IEEE 754-2019 where the standard fixes the answer.

## Usage

```bash
export WOLFRAMSCRIPT="/Applications/Wolfram Engine.app/Contents/MacOS/WolframKernel"
uv run python -m tools.corpus.wolfram > /some/scratch/new.d128test 2> /some/scratch/wolfram_stderr.txt
```

Generate into a scratch file, never straight over the corpus. Check that
the last line of stderr says `0 errors`, and that the old corpus is a
subsequence of the new one: every old line still there, in the same order.
Only then copy the new file over
`lib/src/commonTest/resources/corpora/d128test/dqTestgenCorpus.d128test`.
`-o <op>` limits a run to one operation.

It needs the [Wolfram Engine](https://www.wolfram.com/engine/), which is
free for developers. Answers are cached in `.wolfram_cache.db` (SQLite), so
a later run asks Wolfram only for expressions it has not seen.

## How a case is answered

1. `ieee754_engine.py` decides every case the standard fixes outright,
   without Wolfram: NaNs, infinities, signed zeros, domain errors, poles,
   exact results, the min and max family, quantize, trim and
   roundToIntegral.
2. Otherwise `wolfram_backend.py` asks a running Wolfram kernel for the
   expression that `op_map.py` builds. It gets the first 35 digits of the
   value, and the facts those digits cannot tell: whether the value is
   exact, subnormal or too large, and how far it lies from a tie or a
   representable number.
3. `oracle.py` rounds the digits toward and away from zero, which gives
   the two decimal128 numbers around the value, and picks one with those
   facts. Then it sets the sign of a zero, the exponent the standard
   prefers, and the signals, with underflow detected before rounding.

## Inputs

The inputs come from the sources in `sources.py`. `gather_sources()` in
`__main__.py` lists the ones the corpus uses, in the order that fixes the
case ids, and each source's docstring says what it tries. The hand-picked
inputs are in `data/*.d128in`.

## Output format

One case per line:

```
<id> <op> <rounding> <operand>... -> <result> [<signals>]  @ <annotations>
```

For example:

```
matrix_exp_000003 exp tiesToEven 1.234567890123456789012345678901234 -> 3.436893084346008004591424314762274 inexact rounded  @ oracle=wolfram exact=false margin=2.366933e-01
```

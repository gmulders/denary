# IBM FPgen IEEE 754 Test Suite

- **Authors**: Laurent Fournier, Sigal Asaf, IBM Research Division, Haifa
  Research Laboratory
- **Paper**: "FPgen — A Deep-Knowledge Test-Generator for Floating Point
  Verification" (IBM Research Report H-0140, October 2002). Not bundled; IBM
  hosts it at https://dominoweb.draco.res.ibm.com/reports/H-0140.pdf.
- **Copyright**: IBM Corporation, 2005, 2007
- **Original URL**: https://research.ibm.com/haifa/projects/verification/fpgen/
  (no longer available, IBM decommissioned the Haifa verification pages)
- **Downloaded from**: https://github.com/sergev/ieee754-test-suite (mirror)
- **Downloaded on**: 2026-04-28
- **License**: Copyright IBM Corp. 2005. No explicit open-source license was
  published with the original distribution. Each file carries an IBM copyright
  header.
- **Not in this repository**: without a licence there is no right to pass the
  files on, so git ignores them. `sh tools/fetch_fpgen.sh` downloads them from
  a fixed commit of the mirror and checks each against its SHA-256. Without
  them `FpTestCorpusTest` prints a note and runs nothing.

## Included Files

Only the `Decimal-*.fptest` files are included (9 files). The non-Decimal
files cover binary floating-point formats (IEEE 754 binary32/64/128) and are
not relevant to this project.

## Contents

~24,600 decimal128 test cases (`d128` lines) plus ~12,700 decimal64 cases
(`d64` lines). Covers only the four basic arithmetic operations (`+`, `-`,
`*`, `/`) but with deep edge-case coverage designed by IBM's formal
verification team:

| File                                               | Focus                                  |
|----------------------------------------------------|----------------------------------------|
| `Decimal-Basic-Types-Inputs.fptest`                | Input classification edge cases        |
| `Decimal-Basic-Types-Intermediate.fptest`          | Intermediate result edge cases         |
| `Decimal-Clamping.fptest`                          | Exponent clamping behavior             |
| `Decimal-Mul-Trailing-Zeros.fptest`                | Trailing zeros in multiplication       |
| `Decimal-Overflow.fptest`                          | Overflow boundary cases                |
| `Decimal-Rounding.fptest`                          | Rounding decision boundaries           |
| `Decimal-Trailing-And-Leading-Zeros-Input.fptest`  | Leading/trailing zeros in inputs       |
| `Decimal-Trailing-And-Leading-Zeros-Result.fptest` | Leading/trailing zeros in results      |
| `Decimal-Underflow.fptest`                         | Underflow and subnormal boundary cases |

## Format

See `syntax.txt` for the full format specification. Summary:

```
d128+ =0 +1.23e-4500 +4.56e-4500 -> +5.79e-4500
d128/ <  +1e0 +3e0 -> +3333333333333333333333333333333333e-34 x
```

- Column 1: format + op (`d128+`, `d128-`, `d128*`, `d128/`)
- Column 2: rounding mode (`=0` ties-even, `=^` ties-away, `0` toward-zero,
  `>` toward-positive, `<` toward-negative)
- Column 3 (optional): trapped exceptions (`[xuozi]+`)
- Then operands, `->`, result, optional exception flags
- Exception chars: `x` inexact, `u` underflow, `o` overflow, `z` div-by-zero,
  `i` invalid

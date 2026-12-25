# Intel Decimal Floating-Point Math Library Test Vectors

- **Author**: Intel Corporation
- **Library**: IntelRDFPMathLib, version 2.0 Update 4 (v2.4)
- **Date**: December 2, 2025
- **Standard**: IEEE 754-2019
- **Downloaded from**: https://netlib.org/misc/intel/IntelRDFPMathLib20U4.tar.gz
- **Downloaded on**: 2026-04-28
- **License**: BSD 3-Clause (see `eula.txt`)
- **Contact**: decimalfp@intel.com

## Included Files

- `readtest.in` — 127,138 test vector lines (~51,374 bid128 cases)
- `eula.txt` — BSD 3-Clause license text

## Contents

219 distinct `bid128_*` operations covering the full IEEE 754-2019 operation
set:

- Basic arithmetic: `bid128_add`, `bid128_sub`, `bid128_mul`, `bid128_div`
- `bid128_fma`, `bid128_rem`, `bid128_sqrt`
- Comparisons: `bid128_quiet_equal`, `bid128_quiet_greater`,
  `bid128_signaling_less`, `bid128_totalOrder`, etc.
- Classification: `bid128_class`, `bid128_isNaN`, `bid128_isInf`, etc.
- Conversions: `bid128_from_string`, `bid128_to_string`,
  `bid128_from_int32`, `bid128_to_binary64`, etc.
- Rounding: `bid128_round_integral_exact`,
  `bid128_round_integral_nearest_even`, etc.
- Quantum: `bid128_quantize`, `bid128_quantum`, `bid128_scalbn`, etc.
- Unary: `bid128_abs`, `bid128_negate`, `bid128_nextup`, `bid128_nextdown`,
  `bid128_logb`, etc.
- Transcendentals: `bid128_exp`, `bid128_log`, `bid128_pow`, etc.
- Integer conversions: `bid128_to_int32_rnint`, `bid128_to_uint64_xceil`, etc.

The file also contains bid32, bid64, and mixed-width lines — filter to
`bid128_*` operations only.

## Format

```
bid128_add 0 [0000000000000000,5dfecf59bad3acaa] [4014d000d4008a04,ffffffddfdfdfeff] [4014d000d4008a04ffffffddfdfdfeff] 20
bid128_sqrt 0 +10.00000E0 [2ffe9be98e340036baa9baf39995e44f] 20
bid128_class 0 -1.234567890123456E+383 3 00
```

- Column 1: operation name (`bid128_add`, `bid128_sqrt`, etc.)
- Column 2: rounding mode (0=ties-even, 1=toward-negative, 2=toward-positive,
  3=toward-zero, 4=ties-away)
- Operands: decimal strings, `[32-hex BID]`, or `[hi,lo BID]`
- Expected result: same formats, or integer for classification/boolean
- Status flags: hex bitmask (`0x01` invalid, `0x04` div-by-zero, `0x08`
  overflow, `0x10` underflow, `0x20` inexact)
- Optional trailing annotations: `ulp=...` for transcendentals

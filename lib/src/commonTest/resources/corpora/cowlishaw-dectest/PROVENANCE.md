# Cowlishaw / Speleotrove General Decimal Arithmetic Test Suite

- **Author**: Mike Cowlishaw, IBM Fellow
- **Version**: v2.62 (GDA specification v1.70)
- **Downloaded from**: https://speleotrove.com/decimal/dectest.zip
- **Downloaded on**: 2026-04-28
- **License**: ICU License, in `ICU-license.txt` beside this file. The
  author's site says of the testcases that they "are part of the decNumber
  package documentation, and are also covered by the ICU license"
  (https://speleotrove.com/decimal/, checked 2026-11-18). The copyright lines
  are in each file header: Mike Cowlishaw and IBM Corporation.
- **Specification**: http://speleotrove.com/decimal/decarith.html

These are the unmodified original files.

## Contents

144 `.decTest` files covering decimal32, decimal64, and decimal128 operations.
The test runner filters to decimal128 context (precision 34, Emax 6144,
Emin -6143, clamp 1).

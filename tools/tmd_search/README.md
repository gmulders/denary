# Worst-case search (Table Maker's Dilemma)

Finds arguments whose true result lies extremely close to a rounding
boundary, and writes the hardest of them out as witnesses for the Wolfram
corpus. Run it on a function before trusting a claim that it rounds
correctly, because the corpora do not find such cases on their own.

```bash
uv run python -m tools.tmd_search exp --domain 1 10 --points 1e15 --threshold 1e-47 \
    --append tools/corpus/wolfram/data/special_cases.d128in
uv run python -m tools.tmd_search pown --second 7 --domain 1 10 --points 1e15 --threshold 1e-47
uv run python -m tools.tmd_search --selftest       # checks the lattice walk against brute force
```

`--append` adds the witnesses to the end of the last section for the
operation, with a note that says how they were found. Then regenerate the
corpus, and the Wolfram oracle pins the correctly rounded result in all five
modes. Without `--append` the witnesses come at the end of the report, or go
to the file named by `--out`.

## Why it exists

To round correctly, a function has to know on which side of a boundary its
true value lies. For the nearest modes the boundaries are the ties halfway
between two decimal128 numbers, and for the directed modes they are the
numbers themselves. denary computes with 76 digits and rounds to 34, so it
can only go wrong when the true value lies within about 1E-74 of a boundary,
relative to the result. Random arguments never come that close: the closest
of a million lies about 1E-39 away. To get near, you have to look at far
more arguments than you could ever compute one by one.

## The idea

The method is Lefevre's (V. Lefevre and J.-M. Muller, "Worst cases for
correct rounding of the elementary functions in double precision",
ARITH-15, 2001). Over a short run of consecutive arguments the result
moves along an almost straight line. So the question which of these
arguments lands close to a boundary becomes the question which multiples
of one number have a fraction close to a given value. Euclid's algorithm
answers that in a few steps, without computing the function at each
argument. The docstrings of `lattice.py` and `search.py` give the details.

That shortcut only finds candidates. Each one is computed again with mpmath
at 120 digits, and kept if it really lies that close. The shortcut's own
errors are counted in its threshold, so it cannot miss a case. And if
mpmath and the shortcut disagree by more than that, the run stops, because
then a derivative or a constant is wrong.

## Reading the output

```
exp on [1, 10): 1.000E+16 arguments in 53340394 intervals, 1650 s
threshold 1E-48: 431 cases, 221 at a tie, 210 at a representable
hardest: 2.538117616806172009849854630569386  true value 9.5E-51 above a tie
```

The number of cases tells you whether the search works. For M arguments and
a threshold T it should come out near 4 * M * T * 10^34. That is because the
search keeps a case within T * 10^34 units in the last place of a boundary,
which is T relative to the largest results of a decade, and up to ten times
more for the smallest. Far fewer cases means the search is dropping some.

There is one honest exception. Where the result is a decimal128 number plus
a small smooth correction, nothing comes close, and zero is the right count.
exp of a tiny x is like that, because it is 1 + x + x^2/2. Such regions need
inputs built for them, as in `tools/corpus/hard_to_round.py`.

## Limits

A run must be short enough that the result is still almost a straight line
over it, to well within the threshold. So the runs get shorter where the
curve bends more between two neighbouring arguments: for exp as x grows, and
for sin at large arguments. Lower `--points` there, or the search takes
hours. Where the curve bends too much over just a couple of steps, no run
fits, and the tool stops with a message saying so.

The runs sit at random places in the domain, drawn from `--seed`, so a search
can be repeated, and two seeds cover different ground. A whole decade is far
too large to search completely. What you get is a measured bound for part of
it.

## Functions

exp, expm1, exp2m1, exp10m1, exp2, exp10, ln, log10, log2, logp1, log2p1,
log10p1, sin, cos, tan, asin, acos, atan, sinh, cosh, tanh, asinh, acosh,
atanh, sinPi, cosPi, tanPi, asinPi, acosPi, atanPi. The domain may be
negative, but must not contain zero.

pown, rootn, compound, pow, atan2 and atan2Pi take a second argument, which
stays fixed for a run (`--second`). A negative one is written `--second=-3`,
because argparse reads a bare `-3` as an option. The witnesses carry both,
separated by a tab. Arguments
with an exact result, such as 1.5^2 = 2.25, are left out and only counted,
because denary finds an exact result exactly.

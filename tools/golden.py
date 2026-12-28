#!/usr/bin/env python3
"""
Makes answers to check the calculator against, worked out by another program.

    pip install mpmath
    python3 tools/golden.py

Writes engine/src/test/resources/golden.tsv. Each line is the keys to press, a tab, and the right answer
from mpmath, a maths library that has nothing to do with Slipstick. The test matchesIndependentAnswers in
CalculatorTest.kt presses the keys and compares.

The numbers are random but always the same, because the seed is fixed. To check a new function, add a line
to FUNCTIONS, or a few lines to one of the loops below, and run this again. How keys are written is
explained in Bench.kt, next to the test.
"""
import random
from pathlib import Path

import mpmath as m
from mpmath import mp, mpf

OUT = Path(__file__).resolve().parent.parent / "engine/src/test/resources/golden.tsv"

mp.dps = 40  # Work with 40 digits. The calculator shows 10.
random.seed(115)
lines = []


def number(low, high):
    """A random number with three decimals, as text."""
    return f"{random.uniform(low, high):.3f}"


def keys(text):
    """The keys that type a number: -1.5 becomes "neg 1 . 5"."""
    out = []
    if text.startswith("-"):
        out.append("neg")
        text = text[1:]
    whole, _, decimals = text.partition(".")
    out.append(whole)
    if decimals:
        out += [".", decimals]
    return " ".join(out)


def add(press, answer):
    """Adds one check. It starts with SHIFT MODE 8 2 (Norm 2), so that small answers are written out."""
    lines.append(f"S mode 8 2 {press}\t{m.nstr(answer, 18, min_fixed=-1, max_fixed=-1)}")


def degrees(x):
    return x * m.pi / 180


# Functions of one number: the keys with {} for the number, the same in mpmath, and the range to try.
FUNCTIONS = [
    ("sin {} ) =", lambda x: m.sin(degrees(x)), -700, 700),
    ("cos {} ) =", lambda x: m.cos(degrees(x)), -700, 700),
    ("tan {} ) =", lambda x: m.tan(degrees(x)), -700, 700),
    ("S mode 4 sin {} ) =", m.sin, -30, 30),  # radians
    ("S mode 5 cos {} ) =", lambda x: m.cos(x * m.pi / 200), -500, 500),  # gradians
    ("S sin {} ) =", lambda x: m.asin(x) * 180 / m.pi, -1, 1),
    ("S cos {} ) =", lambda x: m.acos(x) * 180 / m.pi, -1, 1),
    ("S tan {} ) =", lambda x: m.atan(x) * 180 / m.pi, -50, 50),
    ("ln {} ) =", m.log, 0.01, 900),
    ("log {} ) =", m.log10, 0.01, 900),
    ("S ln {} =", m.exp, -20, 20),
    ("S log {} =", lambda x: mpf(10) ** x, -20, 20),
    ("HYP 1 {} ) =", m.sinh, -5, 5),
    ("HYP 2 {} ) =", m.cosh, -5, 5),
    ("HYP 3 {} ) =", m.tanh, -3, 3),
    ("HYP 4 {} ) =", m.asinh, -50, 50),
    ("HYP 5 {} ) =", m.acosh, 1.01, 50),
    ("HYP 6 {} ) =", m.atanh, -.99, .99),
    ("sqrt {} =", m.sqrt, 0, 900),
    ("S sqrt {} =", m.cbrt, 0.1, 900),
]
for press, function, low, high in FUNCTIONS:
    for _ in range(12):
        x = number(low, high)
        if mpf(x) != 0:
            add(press.format(keys(x)) + " sd", function(mpf(x)))

# Arithmetic, powers and logs with a base.
for _ in range(40):
    a, b, c = number(0.1, 99), number(0.1, 99), number(0.1, 9)
    add(f"{keys(a)} / {keys(b)} + {keys(c)} x^ {keys(c)} = sd", mpf(a) / mpf(b) + mpf(c) ** mpf(c))
    add(f"{keys(a)} x^ neg {keys(c)} right * {keys(b)} = sd", mpf(a) ** -mpf(c) * mpf(b))
    base = b if mpf(b) != 1 else "2"
    add(f"logb {keys(base)} right {keys(a)} = sd", m.log(mpf(a)) / m.log(mpf(b)))

# Integrals and derivatives.
for _ in range(15):
    a, b, k = number(0, 3), number(3.1, 9), number(0.2, 3)
    add(f"S mode 4 int sin {keys(k)} A ) ) * S LN neg A ) right right {keys(a)} right {keys(b)} = sd",
        m.quad(lambda x: m.sin(mpf(k) * x) * m.exp(-x), [mpf(a), mpf(b)]))
    add(f"int 1 / ( 1 + {keys(k)} A ) x2 ) right {keys(a)} right {keys(b)} = sd",
        m.quad(lambda x: 1 / (1 + mpf(k) * x ** 2), [mpf(a), mpf(b)]))
    add(f"S int A ) x^ 3 right * ln A ) ) right {keys(b)} = sd", 3 * mpf(b) ** 2 * m.log(mpf(b)) + mpf(b) ** 2)
    add(f"S mode 4 S int sin A ) x2 ) right {keys(a)} = sd", 2 * mpf(a) * m.cos(mpf(a) ** 2))

OUT.write_text("\n".join(lines))
print(f"wrote {len(lines)} answers to {OUT}")

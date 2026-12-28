"""Writes engine/src/test/resources/golden.tsv: key presses and the right answer from mpmath."""
import random
from mpmath import mp, mpf, mpc
import mpmath as m
mp.dps = 40
random.seed(115)
out = []
def num(lo, hi, places=3):
    return f"{random.uniform(lo, hi):.{places}f}"
def key(s):
    out_ = []
    if s.startswith('-'):
        out_.append('neg'); s = s[1:]
    a, _, b = s.partition('.')
    out_.append(a)
    if b: out_ += ['.', b]
    return ' '.join(out_)
D = "S mode 8 2 "   # Norm 2, so small answers stay in plain form
def add(keys, v): out.append(f"{D}{keys}\t{m.nstr(v, 18, min_fixed=-1, max_fixed=-1)}")
def deg(x): return x * m.pi / 180
fs = [
 ("sin {} ) =", lambda x: m.sin(deg(x)), -700, 700), ("cos {} ) =", lambda x: m.cos(deg(x)), -700, 700),
 ("tan {} ) =", lambda x: m.tan(deg(x)), -700, 700), ("S mode 4 sin {} ) =", m.sin, -30, 30),
 ("S mode 5 cos {} ) =", lambda x: m.cos(x * m.pi / 200), -500, 500),
 ("S sin {} ) =", lambda x: m.asin(x) * 180 / m.pi, -1, 1), ("S cos {} ) =", lambda x: m.acos(x) * 180 / m.pi, -1, 1),
 ("S tan {} ) =", lambda x: m.atan(x) * 180 / m.pi, -50, 50),
 ("ln {} ) =", m.log, 0.01, 900), ("log {} ) =", m.log10, 0.01, 900), ("S ln {} =", m.exp, -20, 20), ("S log {} =", lambda x: mpf(10) ** x, -20, 20),
 ("HYP 1 {} ) =", m.sinh, -5, 5), ("HYP 2 {} ) =", m.cosh, -5, 5), ("HYP 3 {} ) =", m.tanh, -3, 3),
 ("HYP 4 {} ) =", m.asinh, -50, 50), ("HYP 5 {} ) =", m.acosh, 1.01, 50), ("HYP 6 {} ) =", m.atanh, -.99, .99),
 ("sqrt {} =", m.sqrt, 0, 900), ("S sqrt {} =", lambda x: m.cbrt(x), 0.1, 900),
]
for k, f, lo, hi in fs:
    for _ in range(12):
        s = num(lo, hi)
        if mpf(s) == 0: continue
        add(k.format(key(s)) + " sd", f(mpf(s)))
for _ in range(40):
    a, b, c = num(0.1, 99), num(0.1, 99), num(0.1, 9)
    add(f"{key(a)} / {key(b)} + {key(c)} x^ {key(c)} = sd", mpf(a) / mpf(b) + mpf(c) ** mpf(c))
    add(f"{key(a)} x^ neg {key(c)} right * {key(b)} = sd", mpf(a) ** -mpf(c) * mpf(b))
    add(f"logb {key(b if mpf(b) != 1 else '2')} right {key(a)} = sd", m.log(mpf(a)) / m.log(mpf(b)))
for _ in range(15):
    a, b, k = num(0, 3), num(3.1, 9), num(0.2, 3)
    add(f"S mode 4 int sin {key(k)} A ) ) * S LN neg A ) right right {key(a)} right {key(b)} = sd", m.quad(lambda x: m.sin(mpf(k) * x) * m.exp(-x), [mpf(a), mpf(b)]))
    add(f"int 1 / ( 1 + {key(k)} A ) x2 right right {key(a)} right {key(b)} = sd".replace("x2 right", "x2 )"), m.quad(lambda x: 1 / (1 + mpf(k) * x ** 2), [mpf(a), mpf(b)]))
    add(f"S int A ) x^ 3 right * ln A ) ) right {key(b)} = sd", 3 * mpf(b) ** 2 * m.log(mpf(b)) + mpf(b) ** 2)
    add(f"S mode 4 S int sin A ) x2 ) right {key(a)} = sd", 2 * mpf(a) * m.cos(mpf(a) ** 2))
open('engine/src/test/resources/golden.tsv', 'w').write('\n'.join(out))
print(len(out))

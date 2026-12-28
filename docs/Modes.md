# Modes

Press MODE and a number. Numbers in the letters, matrices and so on stay when you change mode.

| | Mode | For |
|---|---|---|
| 1 | COMP | Normal calculations |
| 2 | CMPLX | Complex numbers |
| 3 | STAT | Statistics and regression |
| 4 | BASE-N | Binary, octal, decimal and hex |
| 5 | EQN | Equations |
| 6 | MATRIX | Matrices up to 3×3 |
| 7 | TABLE | A table of values for a function |
| 8 | VECTOR | Vectors with 2 or 3 parts |

STAT, EQN, MATRIX, TABLE and VECTOR use a grid of numbers. Type a number and press = to put it in the
selected place and go on to the next. The direction pad or a tap selects another one.

## CMPLX

ALPHA ENG types i. SHIFT (−) types ∠ for an angle, as in 2∠60.

**Example:** (1+2i)×(3−i) gives 5+5i.

SHIFT 2 has the rest: arg for the angle, Conjg for the conjugate, and ▸r∠θ and ▸a+bi to choose how the
answer is shown. 1+i▸r∠θ gives √2∠45. To always show answers that way, use CMPLX in the
[setup](Using-Slipstick.md#setup).

## STAT

First choose a type. 1-VAR is for one list of numbers. The others are for pairs of X and Y and fit a curve:

| Type | Curve |
|---|---|
| A+BX | A straight line |
| _+CX² | A + BX + CX² |
| ln X | A + B ln X |
| e^X | A e^(BX) |
| A•B^X | A B^X |
| A•X^B | A X^B |
| 1/X | A + B/X |

**Example:** the average of 2, 4, 4 and 6.

1. Press MODE 3 1.
2. Press 2 = 4 = 4 = 6 =, then AC to leave the list.
3. Press SHIFT 1 5 2 =. That's Var, then x̄. The answer is 4.

SHIFT 1 opens this menu:

| Entry | What's in it |
|---|---|
| Type | Choose another type. Going between one and two columns clears the list |
| Data | Back to the list |
| Edit | Insert a row, or delete everything |
| Sum | Σx, Σx² and so on |
| Var | The count n, the mean x̄, the deviation xσn and the sample deviation xσn−1 |
| MinMax | Smallest and largest |
| Distr | With 1-VAR: areas under the normal curve |
| Reg | With pairs: A, B and C of the curve, r, and x̂ and ŷ to read a value off it |

For x̂ and ŷ, type the number first. DEL on a row removes it. There's room for 80 values, 40 pairs, or 26
rows with all three columns.

## BASE-N

DEC, HEX, BIN and OCT are the x², x▫, log and ln keys, without SHIFT. They also switch an answer. A to F are
the keys from (−) to tan, without ALPHA.

**Example:** press 255 = and then HEX. It shows 000000FF.

SHIFT 3 has and, or, xor, xnor, Not and Neg. Its second page has d, h, b and o, to type a number in another
base: b1010+1 gives 11 in DEC.

Numbers are 32 bits with a sign, from −2147483648 to 2147483647. Division drops the remainder.

## EQN

| | Type |
|---|---|
| 1 | Two equations with X and Y |
| 2 | Three equations with X, Y and Z |
| 3 | aX²+bX+c=0 |
| 4 | aX³+bX²+cX+d=0 |

Fill in the numbers, then press = once more to solve. = or ▼ goes to the next answer and AC back to the
numbers.

**Example:** X²−5X+6=0. Press MODE 5 3, then 1 = (−) 5 = 6 = =. The answers are X₁=3 and X₂=2.

A quadratic or cubic can also have complex answers. For equations of any other kind, use
[SOLVE](CALC-and-SOLVE.md#solve).

## MATRIX

Choose MatA, MatB or MatC and its size, fill it in and press AC. Then use it in a calculation with SHIFT 4.

**Example:** the inverse of a 2×2 matrix.

1. Press MODE 6 1 5 for MatA with 2×2.
2. Press 1 = 2 = 3 = 4 =, then AC.
3. Press SHIFT 4 3 for MatA, then x⁻¹ =. The answer is −2, 1, 1.5, −0.5.

SHIFT 4 also has Dim to choose another size, Data to change the numbers, det for the determinant and Trn
to swap rows and columns. MatAns is the last matrix answer.

## TABLE

Type a function of X and press =. Then type where to start, where to end and the step.

**Example:** press MODE 7, ALPHA ) x² =, then 1 = 3 = 1 =. The table has 1, 4 and 9.

It can have 30 rows. A row where the function has no value shows ERROR. AC goes back to the function.

## VECTOR

Works like MATRIX, with SHIFT 5. × is the cross product, Dot in the menu is the dot product, and SHIFT hyp
(Abs) gives the length.

**Example:** with VctA (1, 2, 3) and VctB (4, 5, 6), VctA•VctB is 32 and VctA×VctB is (−3, 6, −3).

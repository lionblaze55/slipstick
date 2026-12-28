# CALC, SOLVE and integrals

## CALC

CALC works out a formula for different values. Type it with letters in it, for example 3A+B:

1. Press 3 ALPHA (−) + ALPHA ° ′ ″. The display shows 3A+B.
2. Press CALC. It asks A? and shows what's in A now.
3. Type 5 and press =. It asks B?
4. Type 10 and press =. The answer is 25.

Press = again to go through it with other values. If you press = without typing, it keeps the value that's
there. The values stay in the letters afterwards.

## SOLVE

SOLVE finds the X that makes an equation true. For X+67=69:

1. Press ALPHA ) for X, then + 67.
2. Press ALPHA CALC for the = sign, then 69. The display shows X+67=69.
3. Press SHIFT CALC (SOLVE). It says "Solve for X" with a number below. **That number isn't the answer.**
   It's the starting guess, which is whatever is in X now.
4. Press =. The answer is X=2.

Below it, L−R is the left side minus the right side. It should be 0, or very close to it.

- **More than one solution:** you get one of them, usually the one closest to the starting guess. X²=9
  gives 3 from most guesses. Type −5 as the guess and it gives −3.
- **Other letters:** it asks for them first. Y=2X+1 asks for Y, then for the guess for X.
- **Solving for another letter:** put it at the end after a comma, SHIFT ). 2A=10,A finds A.
- **No = sign:** the line is taken to be equal to 0.
- **Plain =:** gives a Syntax ERROR on an equation. Use SHIFT CALC.
- **Can't Solve:** try a guess that's closer to where you expect the answer.

SOLVE only works in COMP mode. For two or three unknowns at once, or for all solutions of a quadratic or
cubic, use [EQN mode](Modes.md#eqn).

## Integrals

An integral needs a function, a start and an end. For x² from 0 to 1:

1. Press ∫, then ALPHA ) x² for the function.
2. Press ▶ and type 0, the lower limit.
3. Press ▶ and type 1, the upper limit.
4. Press =. The answer is 1/3.

With a limit left empty it's a Syntax ERROR. The calculator finds a number, not a formula, so it can't tell
you that the integral of x is x²/2.

Use radians (SHIFT MODE 4) if there's a sin, cos or tan in it. An integral that's hard to work out can
take a few seconds. AC stops it.

## Derivatives

SHIFT ∫ gives the slope of a function at one place. For x³ at 2, press SHIFT ∫, ALPHA ) x▫ 3 for the
function, ▶ ▶ to get to the small box, 2 and =. The answer is 12.

## Sums

SHIFT log▫▫ adds up a function for whole numbers. For X from 1 to 10, press SHIFT log▫▫, ALPHA ), ▶ 1,
▶ 10 and =. The answer is 55.

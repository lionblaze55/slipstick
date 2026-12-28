# Errors and problems

## Error messages

Press ◀ or ▶ on an error to go to the place in the line that caused it, or AC to clear.

| Message | What it means |
|---|---|
| Math ERROR | Dividing by zero, the square root of a negative number, or a result of 10¹⁰⁰ or more |
| Syntax ERROR | Something is missing or in the wrong place, such as an empty box |
| Dimension ERROR | The matrices or vectors don't fit together, or one hasn't been filled in |
| Variable ERROR | SOLVE on a line without the letter to solve for |
| Can't Solve | SOLVE found nothing. Try another starting guess |
| Time Out | An integral or sum that would take too long |
| Insufficient MEM | A table with more than 30 rows. Use a bigger step |

## SOLVE shows 0

That's the starting guess, not the answer. Press = once more. See [SOLVE](CALC-and-SOLVE.md#solve).

## An equation or integral gives a Syntax ERROR

For an equation, press SHIFT CALC and not =. An integral needs both limits. See
[CALC, SOLVE and integrals](CALC-and-SOLVE.md).

## RCL cleared my line

RCL shows a letter on a line of its own. To use a letter in the line you're typing, press ALPHA and the key.
Press ▲ to get back to earlier calculations. A line that wasn't finished is gone.

## sin 30 isn't 0.5

Look at the top of the display. D is degrees, R radians and G gradians. SHIFT MODE 3 switches to degrees.

## 6÷2(1+2) is 9

That's how the fx-115ES does it: a × that's left out counts the same as ×, and the line goes from left to
right. Newer Casio calculators say 1. To be sure, use brackets.

## The answer is a fraction and I want a decimal

Press S⇔D. To get decimals all the time, use LineIO in the [setup](Using-Slipstick.md#setup).

## Everything looks different or half the keys do nothing

You're probably in another mode. Press MODE 1. If that doesn't help, SHIFT 9 3 = puts everything back to how
it came, and clears the memories.

## The app won't install

- **"App not installed":** there's already a newer version, or one that didn't come from the releases page.
  Uninstall it first.
- **"There was a problem parsing the package":** the phone has an Android older than 8.0, or the download
  was cut off. Download it again.

## Something else

Open an [issue](https://github.com/lionblaze55/slipstick/issues) with the keys you pressed, what you got and
what you expected. If you have a real fx-115ES, say what that one shows.

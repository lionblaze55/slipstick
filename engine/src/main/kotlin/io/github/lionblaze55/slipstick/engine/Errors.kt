package io.github.lionblaze55.slipstick.engine

/**
 * The error messages the calculator can show.
 *
 * A new one needs a line here and a row in the table on the wiki page "Errors and problems".
 */
enum class ErrorKind(val label: String) {
    MATH("Math ERROR"),
    SYNTAX("Syntax ERROR"),
    ARGUMENT("Argument ERROR"),
    DIMENSION("Dimension ERROR"),
    VARIABLE("Variable ERROR"),
    CANT_SOLVE("Can't Solve"),
    TIME_OUT("Time Out"),
    MEMORY("Insufficient MEM"),
}

/**
 * Thrown anywhere in the engine when a calculation cannot finish.
 * [row] and [index] say where the cursor should go when the user presses left or right on the error screen.
 */
class CalcError(val kind: ErrorKind, val row: Row? = null, val index: Int = -1) : RuntimeException(kind.label) {
    // Errors are normal control flow here, so skip the cost of building a stack trace.
    override fun fillInStackTrace(): Throwable = this
}

fun mathError(): Nothing = throw CalcError(ErrorKind.MATH)
fun syntaxError(row: Row? = null, index: Int = -1): Nothing = throw CalcError(ErrorKind.SYNTAX, row, index)
fun dimensionError(): Nothing = throw CalcError(ErrorKind.DIMENSION)

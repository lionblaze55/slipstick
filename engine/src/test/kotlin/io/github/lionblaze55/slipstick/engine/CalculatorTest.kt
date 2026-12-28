package io.github.lionblaze55.slipstick.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Whole-calculator tests, written as key presses and the answer that should appear. [Bench] explains how
 * keys and answers are written. When you fix a bug, add its keys to the test it fits in.
 */
class CalculatorTest {
    private fun check(keys: String, expected: String) = assertEquals(expected, press(keys), "keys: $keys")

    @Test fun arithmetic() {
        check("1 + 2 * 3 =", "7")
        check("7 / 2 =", "[7/2]")
        check("7 / 2 = sd", "3.5")
        check("7 / 2 = S sd", "3[1/2]")
        check(". 1 + . 2 - . 3 =", "0")
        check("2 x2 =", "4")
        check("neg 2 x2 =", "−4")
        check("( neg 2 ) x2 =", "4")
        check("5 / 0 =", "Math ERROR")
        check("5 + * =", "Syntax ERROR")
        check("1 / 3 * 3 =", "1")
        check("1 exp 10 =", "1×1010")
        check("9999999999 + 1 =", "1×1010")
        check("1 / 200 = sd", "5×10−3")
        check("150 * 20 S ( =", "30")
        check("4 * sin 30 ) * ( 30 + 10 * 3 =", "120")
    }

    /** The original fx-115ES gives a hidden × the same rank as ÷, working left to right. */
    @Test fun hiddenMultiplication() {
        check("6 / 2 ( 1 + 2 ) =", "9")
        check("1 / 2 S exp =", "[1/2]π")
        check("2 S exp = sd", "6.283185307")
        check("5 A ) =", "0")
    }

    @Test fun precedence() {
        check("2 * 4 S / 2 =", "12") // 2 × 4C2
        check("neg 3 S x-1 =", "−6")
        check("2 x^ 3 right x2 =", "64")
        check("5 S * 2 =", "20")
        check("10 S / 3 =", "120")
    }

    @Test fun exactForms() {
        check("sqrt 8 =", "2√(2)")
        check("sqrt 2 right + sqrt 3 =", "√(3)+√(2)")
        check("( sqrt 2 right + 2 ) * sqrt 3 =", "√(6)+2√(3)")
        check("sin 15 =", "[√(6)−√(2)/4]")
        check("cos 45 =", "[√(2)/2]")
        check("tan 15 =", "2−√(3)")
        check("tan 90 =", "Math ERROR")
        check("1 frac sqrt 2 =", "[√(2)/2]")
        check("frac 1 down 2 right + frac 2 down 3 =", "[7/6]")
        check("frac 1 down 2 right + frac 2 down 3 = S sd", "1[1/6]")
        check("S sin 1 frac 2 =", "30")
        check("S x-1 =", "Syntax ERROR")
        check("sqrt 0 . 25 =", "[1/2]")
        check("1 / 7 =", "[1/7]")
        check("123456 / 789013 =", "0.1564689048")
    }

    @Test fun radians() {
        check("S mode 4 sin frac S exp down 6 =", "[1/2]")
        check("S mode 4 S cos neg 1 =", "π")
        check("S mode 4 S tan 1 =", "[1/4]π")
        check("90 S ans 1 =", "90")
        check("S mode 4 90 S ans 1 =", "[1/2]π")
    }

    @Test fun functions() {
        check("log 1000 =", "3")
        check("ln A exp =", "1")
        check("logb 2 right 16 =", "4")
        check("S log 3 =", "1000")
        check("S sqrt 27 =", "3")
        check("S x^ 5 right 32 =", "2")
        check("5 S x-1 =", "120")
        check("70 S x-1 =", "Math ERROR")
        check("S HYP neg 7 =", "7")
        check("HYP 1 1 =", "1.175201194")
        check("HYP 4 1 =", "0.881373587")
        check("neg 8 =", "−8")
        check("( neg 8 ) x^ frac 1 down 3 =", "−2")
        check("2 x^ . 5 =", "√(2)")
        check("1 + 2 = + 3 =", "6")
        check("3 x-1 =", "[1/3]")
        check("S + 1 S ) 1 =", "r=√(2) | θ=45")
        check("S - 2 S ) 60 =", "X=1 | Y=√(3)")
    }

    @Test fun calculus() {
        check("int A ) x2 right 0 right 1 =", "[1/3]")
        check("int ln A ) ) right 1 right A exp =", "1")
        check("int 1 frac 1 + A ) x2 right right 0 right 1 =", "[1/4]π")
        check("S int A ) x^ 3 right right 2 =", "12")
        check("S mode 4 S int sin A ) ) right 0 =", "1")
        check("S logb A ) x2 right 1 right 10 =", "385")
        check("int 1 / A ) right 0 right 1 =", "Math ERROR")
        // sqrt has an endpoint singularity in its slope
        check("int sqrt A ) right right 0 right 1 =", "[2/3]")
    }

    @Test fun sexagesimal() {
        check("2 dms 20 dms 30 dms + 39 dms 30 dms =", "41°50′30″")
        check("2 . 255 = dms", "2°15′18″")
        check("2 . 255 = dms dms", "2.255")
        check("2 dms 30 dms * 2 =", "5°0′0″")
    }

    @Test fun engineering() {
        check("1234 = ENG", "1.234×103")
        check("1234 = ENG ENG", "1234×100")
        check("123 = S ENG", "0.123×103")
    }

    @Test fun memory() {
        check("5 S RCL neg 3 + A neg =", "8")
        check("3 m+ 4 m+ RCL m+", "7")
        check("3 m+ 4 S m+ RCL m+", "−1")
        check("7 S RCL ) A ) x2 =", "49")
        check("8 = 2 = ANS + 1 =", "3")
    }

    @Test fun statementsAndHistory() {
        val b = Bench().keys("1 + 1 A int 5 * 5 =")
        assertEquals("2", b.answer)
        assertTrue(b.calc.display().status.more)
        assertEquals("25", b.keys("=").answer)
        check("1 + 1 = 2 + 2 = up", "2")
        check("1 + 1 = 2 + 2 = up left DEL 3 =", "4")
    }

    @Test fun calcAndSolve() {
        // Y = A X² + B, asked for A, X, B in order of appearance
        assertEquals("A? 0", press("A sd A calc A neg A ) x2 + A dms CALC"))
        assertEquals("13", press("A sd A calc A neg A ) x2 + A dms CALC 3 = 2 = 1 ="))
        assertEquals("X=2 | L−R=0", press("A ) x^ 3 right A calc 8 S CALC 1 ="))
        assertEquals("X=1.414213562", press("A ) x2 - 2 S CALC 1 =").substringBefore(" |"))
        assertEquals("Can't Solve", press("A ) x2 + 1 S CALC 1 ="))
        assertEquals("Variable ERROR", press("2 + 1 S CALC"))
        assertEquals("X=0.5671432904", press("S LN neg A ) right A CALC A ) S CALC 1 =").substringBefore(" |"))
    }

    @Test fun complexNumbers() {
        check("mode 2 ( 1 + 3 A ENG ) / ( 2 A ENG ) =", "[3/2] | −[1/2]i")
        check("mode 2 2 S neg 60 =", "1 | +√(3)i")
        check("mode 2 1 + A ENG S 2 3 =", "√(2) | ∠45")
        check("mode 2 ( 1 + A ENG ) x2 =", "2i")
        check("mode 2 S HYP 3 + 4 A ENG =", "5")
        check("mode 2 S 2 1 1 + A ENG ) =", "45")
        check("mode 2 S 2 2 1 + A ENG ) =", "1 | −i")
    }

    @Test fun baseN() {
        check("mode 4 LOG 11 + 1 =", "0".repeat(29) + "100")
        check("mode 4 x^ 1 TAN + 1 =", "00000020")
        check("mode 4 30 = x^", "0000001E")
        check("mode 4 x^ TAN TAN TAN TAN TAN TAN TAN TAN = x2", "−1")
        check("mode 4 LOG 1010 S 3 1 1100 =", "0".repeat(28) + "1000")
        check("mode 4 LOG 2 =", "Syntax ERROR")
        check("mode 4 7 / 2 =", "3")
        check("mode 4 2147483647 + 1 =", "Math ERROR")
        check("mode 4 S 3 down 2 SIN =", "13") // h-prefix D
    }

    @Test fun statistics() {
        val one = "mode 3 1 1 = 2 = 3 = 4 = 5 = AC "
        check(one + "S 1 5 2 =", "3")
        check(one + "S 1 5 3 =", "√(2)")
        check(one + "S 1 5 4 =", "[√(10)/2]")
        check(one + "S 1 4 1 =", "55")
        check(one + "S 1 6 2 =", "5")
        check("mode 3 1 AC S 1 7 1 1 . 96 ) =", "0.9750021049")
        // y = 1 + 2x through (1,3) (2,5) (3,7)
        val two = "mode 3 2 1 = 2 = 3 = right up up up 3 = 5 = 7 = AC "
        check(two + "S 1 7 1 =", "1")
        check(two + "S 1 7 2 =", "2")
        check(two + "S 1 7 3 =", "1")
        check(two + "10 S 1 7 5 =", "21")
        check(two + "9 S 1 7 4 =", "4")
    }

    @Test fun frequencies() {
        check("S mode down 4 1 mode 3 1 1 = 2 = right up up 3 = 1 = AC S 1 5 1 =", "4")
    }

    @Test fun equations() {
        check("mode 5 1 1 = 2 = 3 = 2 = 3 = 4 = =", "X=−1")
        check("mode 5 1 1 = 2 = 3 = 2 = 3 = 4 = = =", "Y=2")
        check("mode 5 3 1 = 2 = neg 2 = =", "X₁=−1+√(3)")
        check("mode 5 3 1 = 2 = neg 2 = = =", "X₂=−1−√(3)")
        check("mode 5 3 1 = neg 2 = 1 = =", "X=1")
        check("mode 5 3 1 = 0 = 4 = =", "X₁=2i")
        check("mode 5 4 2 = neg 3 = neg 3 = 2 = =", "X₁=2")
        check("mode 5 4 2 = neg 3 = neg 3 = 2 = = =", "X₂=[1/2]")
        check("mode 5 4 1 = 0 = 0 = neg 8 = = =", "X₂=−1 +√(3)i")
        check("mode 5 1 1 = 1 = 1 = 2 = 2 = 5 = =", "Math ERROR")
        check("mode 5 2 1 = neg 1 = 1 = 2 = 1 = 1 = neg 1 = 0 = neg 1 = 1 = 1 = 4 = =", "X=1")
    }

    @Test fun matrices() {
        val setUp = "mode 6 1 5 2 = 1 = 1 = 1 = S 4 2 2 5 2 = neg 1 = neg 1 = 2 = AC "
        check(setUp + "S 4 3 * S 4 4 =", "3 0 ; 1 1")
        check(setUp + "S 4 7 S 4 3 ) =", "1")
        check(setUp + "S 4 3 x-1 =", "1 −1 ; −1 2")
        check(setUp + "S 4 3 x2 =", "5 3 ; 3 2")
        check(setUp + "S 4 3 + S 4 4 = * 2 =", "8 0 ; 0 6")
        check(setUp + "S 4 5 =", "Dimension ERROR")
    }

    @Test fun vectors() {
        val setUp = "mode 8 1 2 1 = 2 = S 5 2 2 2 3 = 4 = AC "
        check(setUp + "S 5 3 S 5 7 S 5 4 =", "11")
        check(setUp + "S 5 3 * S 5 4 =", "0 0 −2")
        check(setUp + "S HYP S 5 4 =", "5")
    }

    @Test fun table() {
        check("mode 7 A ) x2 + frac 1 down 2 = neg 1 = 1 = . 5 =", "−1 1.5 ; −0.5 0.75 ; 0 0.5 ; 0.5 0.75 ; 1 1.5")
        check("mode 7 1 / A ) = 0 = 1 = 1 =", "0 ERROR ; 1 1")
        check("mode 7 A ) = 1 = 99 = 1 =", "Insufficient MEM")
    }

    @Test fun constantsAndConversions() {
        check("S 7 28 =", "299792458")
        check("5 S 8 01 =", "[127/10]")
        check("100 S 8 38 =", "212")
        check("neg 40 S 8 37 =", "−40")
        check("S 7 35 = sd", "9.80665")
    }

    @Test fun setupFormats() {
        check("S mode 6 3 1 / 3 = sd", "0.333")
        check("S mode 7 3 1 / 3 = sd", "3.33×10−1")
        check("S mode 6 2 7 =", "7.00")
        check("S mode 8 2 1 / 200 = sd", "0.005")
        check("S mode 2 1 frac 2 + 1 =", "3⌟2")
        check("S mode 2 1 / 4 =", "0.25")
        check("S mode down 5 2 1 . 5 = sd", "1,5")
        check("S mode 6 3 200 / 7 = S 0 ANS ) * 14 = sd", "399.994")
    }

    @Test fun lineFormat() {
        check("S mode 2 sqrt 9 ) + 1 =", "4")
        check("S mode 2 2 x^ 10 ) =", "1024")
        check("S mode 2 int A ) x2 S ) 0 S ) 3 ) =", "9")
        check("S mode 2 logb 2 S ) 8 ) =", "3")
    }

    @Test fun editing() {
        val b = Bench().keys("frac 1 down 2 right + 3")
        assertEquals("[1/2]+3", b.input)
        assertEquals("[1/2]", b.keys("DEL DEL").input)
        // INS lets the next template swallow what follows
        assertEquals("√(9)", Bench().keys("9 left S DEL sqrt").input)
        assertEquals("12", Bench().keys("frac 12 down DEL").input)
        assertEquals("[12/]", Bench().keys("12 frac").input)
    }

    @Test fun errorsPointAtTheProblem() {
        val b = Bench().keys("5 + * 3 =")
        assertEquals("Syntax ERROR", b.answer)
        b.keys("left")
        assertEquals(2, (b.screen as Content.Entry).line.index)
        assertEquals("8", b.keys("right DEL =").answer)
    }

    @Test fun savesAndRestores() {
        val a = Bench().keys("sqrt 8 = S RCL neg 5 m+ mode 6 1 5 1 = 2 = 3 = 4 = AC")
        val b = Bench(Calculator().also { it.restore(a.calc.save()) })
        assertEquals("2√(2)", b.keys("A neg =").answer)
        assertEquals("1 2 ; 3 4", b.keys("S 4 3 =").answer)
        assertEquals("5", b.keys("RCL m+").answer)
    }

    /**
     * What version 1.0.0 saved for a bit of everything. People update, so this has to open forever.
     * If it fails, change Saving.kt and not this test. When you save something new, add another test with a
     * save from that version. Calculator.save() shows what it looks like.
     */
    @Test fun opensWhatAnOlderVersionSaved() {
        val b = Bench(Calculator().also {
            it.restore(
                mapOf(
                    "setup" to "true,DEG,NORM,1,false,false,true,false,7",
                    "mode" to "CMPLX",
                    "stat" to "LINEAR",
                    "ans" to "1.0;0;1:1/1&2.0;0;1:2/1",
                    "vars" to "A=2.82842712474619;0;2:2/1|M=5.0;0;1:5/1|B=1.0;0;1:1/1&2.0;0;1:2/1",
                    "mats" to "MATA=2x2=1.0;0;1:1/1 2.0;0;1:2/1 3.0;0;1:3/1 4.0;0;1:4/1",
                    "vcts" to "VCTA=5.0;0;1:5/1 6.0;0;1:6/1",
                    "data" to "1.0;0;1:1/1 0.0;0; 1.0;0;1:1/1|2.0;0;1:2/1 0.0;0; 1.0;0;1:1/1",
                    "function" to "X SQ ADD D1 ",
                    "history" to "{ SQRT [ D8 ] } \t2.82842712474619;0;2:2/1\tSTANDARD\nD1 ADD D2 I \t1.0;0;1:1/1&2.0;0;1:2/1\tSTANDARD",
                    "line" to "D7 ADD { FRAC [ D1 ] [ D2 ] } ",
                ),
            )
        })
        assertEquals(Mode.CMPLX, b.calc.mode)
        assertTrue(b.calc.setup.frequency)
        assertEquals("7+[1/2]", b.input)
        assertEquals("[15/2]", b.keys("=").answer)
        assertEquals("1 | +2i", b.keys("up").answer)
        assertEquals("2√(2)", b.keys("up").answer)
        assertEquals("2√(2)", b.keys("RCL neg").answer)
        assertEquals("1 | +2i", b.keys("RCL dms").answer)
        assertEquals("5", b.keys("RCL m+").answer)
        assertEquals("1 2 ; 3 4", b.keys("mode 6 AC S 4 3 =").answer)
        assertEquals("5 6", b.keys("mode 8 AC S 5 3 =").answer)
        assertEquals("X²+1", (b.keys("mode 7").screen as Content.Entry).let { Bench.text(it.line.row) })
        assertEquals("1 0 1 ; 2 0 1 ; _ _ _", b.keys("mode 3 2").answer)
    }

    /** The wiki lists every constant and conversion. This fails when a page and Tables.kt don't agree. */
    @Test fun wikiListsTheSameTables() {
        val page = java.io.File("../docs/Constants-and-conversions.md").readLines()
        fun rows(columns: Int) = page.filter { it.startsWith("| ") }.map { it.trim('|', ' ').split(" | ") }.filter { it.size == columns }.drop(1)
        assertEquals(CONSTANTS.mapIndexed { i, c -> listOf("%02d".format(i + 1), c.symbol, c.name, c.value.toString().replace("E", "×10^")) }, rows(4))
        assertEquals(CONVERSIONS.mapIndexed { i, c -> listOf("%02d".format(i + 1), c.from, c.to) }, rows(3))
    }

    /** Answers worked out separately with mpmath at 40 digits; see tools/golden.py. */
    @Test fun matchesIndependentAnswers() {
        val bad = javaClass.getResourceAsStream("/golden.tsv")!!.bufferedReader().readLines().mapNotNull { l ->
            val (keys, expected) = l.split('\t')
            val b = Bench().keys(keys)
            val o = (b.screen as? Content.Entry)?.answer?.firstOrNull()
            val got = o?.let { Bench.text(it) }?.replace('−', '-')?.replace("×10", "E")?.toDoubleOrNull()
            val want = expected.toDouble()
            if (got != null && Math.abs(got - want) <= 6e-10 * Math.abs(want) + 1e-99) null else "$keys -> $got, expected $want"
        }
        assertTrue(bad.isEmpty(), bad.take(20).joinToString("\n") + "\n${bad.size} wrong")
    }

    @Test fun clearing() {
        check("5 S RCL neg S 9 2 = AC A neg =", "0")
        check("S mode 4 S 9 1 = AC sin 30 =", "[1/2]")
    }

    @Test fun touchExtras() {
        val b = Bench().keys("frac 12 down 3 right + 5")
        val line = (b.screen as Content.Entry).line
        b.calc.placeCursor(Line.pathTo((line.row.items[0] as Template).slots[0]), 0)
        assertEquals("[912/3]+5", b.keys("9").input)
        assertEquals("309", b.keys("=").answer)
        assertEquals("7/2", Bench().keys("7 / 2 =").calc.answerText(decimal = false))
        assertEquals("3.5", Bench().keys("7 / 2 =").calc.answerText(decimal = true))
        val p = Bench()
        assertTrue(p.calc.paste(" 1.5e3 + 2 "))
        assertEquals("1502", p.keys("=").answer)
        assertTrue(!p.calc.paste("hello"))
        val m = Bench().keys("mode")
        m.calc.choose(1)
        assertEquals("i", m.keys("A eng").input)
    }

    @Test fun offAndOn() {
        val b = Bench().keys("5 S AC")
        assertTrue(b.calc.display().off)
        b.keys("5 +")
        assertTrue(b.calc.display().off)
        assertEquals("3", b.keys("ON 1 + 2 =").answer)
    }

    /** Hammer on random keys: nothing should ever crash, hang or fail to draw. */
    @Test fun randomKeys() {
        val rng = java.util.Random(115)
        repeat(300) {
            val c = Calculator()
            val log = StringBuilder()
            repeat(120) {
                val k = Key.entries[rng.nextInt(Key.entries.size)]
                if (k != Key.AC || rng.nextInt(4) == 0) {
                    log.append(k).append(' ')
                    try { c.press(k); c.display() } catch (e: Throwable) { throw AssertionError("after: $log", e) }
                }
            }
            val again = Calculator()
            again.restore(c.save())
            again.display()
        }
    }
}

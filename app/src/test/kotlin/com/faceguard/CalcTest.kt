package com.faceguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcTest {
    /** Presses the keys like a person would and returns the final state. "=" evaluates. */
    private fun run(vararg keys: String): CalcState =
        keys.fold(CalcState()) { s, k -> if (k == "=") Calc.equals(s) else Calc.press(s, k) }

    private fun typed(text: String): Array<String> = text.map { it.toString() }.toTypedArray()

    private fun eval(text: String) = Calc.evaluate(text)

    // --- arithmetic ---
    @Test fun addition() = assertEquals("5", run(*typed("2+3"), "=").expr)
    @Test fun multiplicationBeforeAddition() = assertEquals("14", eval("2+3×4"))
    @Test fun parentheses() = assertEquals("20", eval("(2+3)×4"))
    @Test fun nestedParentheses() = assertEquals("21", eval("((1+2)×(3+4))"))
    @Test fun subtractionAndDivision() = assertEquals("7.5", eval("10−5÷2×1"))
    @Test fun floatNoise() = assertEquals("0.3", eval("0.1+0.2"))
    @Test fun repeatingDecimalIsRounded() = assertEquals("0.333333333333", eval("1÷3"))
    @Test fun unaryMinus() = assertEquals("−15", eval("5×−3"))
    @Test fun leadingMinus() = assertEquals("−2", eval("−5+3"))
    @Test fun implicitMultiply() = assertEquals("10", eval("2(3+2)"))
    @Test fun divideByZeroIsNull() = assertNull(eval("7÷0"))
    @Test fun overflowIsNull() = assertNull(eval("99999999999999×99999999999999×99999999999999"))
    @Test fun incompleteTailIsTolerated() { assertEquals("5", eval("5+")); assertEquals("5", eval("(2+3")); assertEquals("10", eval("5×(2×")) }
    @Test fun garbageIsNull() { assertNull(eval("")); assertNull(eval("−")); assertNull(eval("2+3)")) }

    // --- percent ---
    @Test fun percentAlone() = assertEquals("0.1", eval("10%"))
    @Test fun percentOfLeftOperandWhenAdding() = assertEquals("55", eval("50+10%"))
    @Test fun percentOfLeftOperandWhenSubtracting() = assertEquals("45", eval("50−10%"))
    @Test fun percentInProduct() = assertEquals("20", eval("200×10%"))

    // --- typing rules ---
    @Test fun leadingZeroIsReplaced() = assertEquals("5", run(*typed("005")).expr)
    @Test fun zeroPointFive() = assertEquals("0.5", run(*typed("0.5")).expr)
    @Test fun secondDecimalPointIgnored() = assertEquals("1.5", run(*typed("1..5")).expr)
    @Test fun pointAfterOperatorGetsZero() = assertEquals("5+0.", run(*typed("5+.")).expr)
    @Test fun secondOperatorReplacesFirst() = assertEquals("5×", run("5", "+", "×").expr)
    @Test fun minusAfterTimesIsUnary() = assertEquals("5×−", run("5", "×", "−").expr)
    @Test fun operatorOnEmptyIsIgnoredExceptMinus() { assertEquals("", run("+").expr); assertEquals("−", run("−").expr) }
    @Test fun digitLimit() = assertEquals(15, run(*typed("1".repeat(20))).expr.length)
    @Test fun smartParentheses() {
        assertEquals("(2+3)", run("()", "2", "+", "3", "()").expr)
        assertEquals("2×(", run("2", "()").expr)
        assertEquals("5+(", run("5", "+", "()").expr)
    }
    @Test fun percentNeedsANumber() { assertEquals("", run("%").expr); assertEquals("5%", run("5", "%").expr) }
    @Test fun digitAfterPercentMultiplies() = assertEquals("5%×3", run("5", "%", "3").expr)

    // --- sign change ---
    @Test fun signToggleOnNumber() { assertEquals("−5", run("5", "±").expr); assertEquals("5", run("5", "±", "±").expr) }
    @Test fun signToggleFlipsBinaryOperator() { assertEquals("5−3", run("5", "+", "3", "±").expr); assertEquals("5+3", run("5", "−", "3", "±").expr) }
    @Test fun signToggleAfterTimes() { assertEquals("5×−3", run("5", "×", "3", "±").expr); assertEquals("5×3", run("5", "×", "3", "±", "±").expr) }
    @Test fun signToggleWithNothingTyped() = assertEquals("", run("±").expr)

    // --- equals, results, errors ---
    @Test fun resultIsFreshAndDigitStartsOver() {
        val r = run(*typed("2+3"), "=")
        assertTrue(r.fresh)
        assertEquals("7", Calc.press(r, "7").expr)
    }
    @Test fun operatorContinuesFromResult() = assertEquals("10", run(*typed("2+3"), "=", "×", "2", "=").expr)
    @Test fun errorKeepsExpressionAndRecovers() {
        val e = run(*typed("7÷0"), "=")
        assertTrue(e.error)
        assertEquals("7÷0", e.expr)
        val fixed = Calc.press(Calc.backspace(e), "2")
        assertFalse(fixed.error)
        assertEquals("7÷2", fixed.expr)
    }
    @Test fun negativeResultCanBeContinued() = assertEquals("−1", run(*typed("2−3"), "=", "+", "0", "=").expr)
    @Test fun backspace() { assertEquals("1", Calc.backspace(run(*typed("12"))).expr); assertEquals("", Calc.backspace(CalcState()).expr) }

    // --- preview and display ---
    @Test fun previewHiddenForPlainNumber() { assertNull(Calc.preview("123")); assertNull(Calc.preview("−4.5")) }
    @Test fun previewShownForExpression() = assertEquals("5", Calc.preview("2+3"))
    @Test fun prettyWesternGrouping() = assertEquals("1,234,567.89+1,000", Calc.pretty("1234567.89+1000", false))
    @Test fun prettyIndianGrouping() = assertEquals("12,34,567.5", Calc.pretty("1234567.5", true))
    @Test fun prettyLeavesSmallNumbersAlone() = assertEquals("999×12", Calc.pretty("999×12", false))
}

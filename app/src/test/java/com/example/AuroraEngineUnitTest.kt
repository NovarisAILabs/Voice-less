package com.example

import com.example.data.engines.SafeArithmetic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigDecimal

class AuroraEngineUnitTest {
    @Test
    fun calculatorHonoursOperatorPrecedenceAndParentheses() {
        assertEquals(BigDecimal("14"), SafeArithmetic.evaluate("2 + 3 * 4"))
        assertEquals(BigDecimal("20"), SafeArithmetic.evaluate("(2 + 3) * 4"))
        assertEquals(BigDecimal("-7"), SafeArithmetic.evaluate("-(2 + 5)"))
    }

    @Test
    fun calculatorSupportsDecimalAndUnicodeOperators() {
        assertEquals(BigDecimal("3.75"), SafeArithmetic.evaluate("1.5 × 2.5"))
        assertEquals(BigDecimal("2.5"), SafeArithmetic.evaluate("5 ÷ 2"))
    }

    @Test
    fun calculatorRejectsDivisionByZeroAndTrailingInput() {
        assertThrows(IllegalArgumentException::class.java) {
            SafeArithmetic.evaluate("10 / (3 - 3)")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SafeArithmetic.evaluate("2 + 3; delete")
        }
    }

    @Test
    fun calculatorEnforcesInputBoundsAndParenthesisValidation() {
        assertThrows(IllegalArgumentException::class.java) {
            SafeArithmetic.evaluate("1".repeat(257))
        }
        assertThrows(IllegalArgumentException::class.java) {
            SafeArithmetic.evaluate("(2 + 3")
        }
    }
}

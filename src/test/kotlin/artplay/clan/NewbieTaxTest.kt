package artplay.clan

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewbieTaxTest {

    @Test
    fun `member surcharge grows with clan size`() {
        assertEquals(2L, NewbieTax.surchargeForMembers(1))
        assertEquals(6L, NewbieTax.surchargeForMembers(2))
        assertEquals(9L, NewbieTax.surchargeForMembers(3))
    }

    @Test
    fun `recomputed upgrade cost includes member surcharge`() {
        assertEquals(106.0, NewbieTax.recomputeCost(100, 2))
    }

    @Test
    fun `empty clan has no member surcharge`() {
        assertEquals(0L, NewbieTax.surchargeForMembers(0))
        assertEquals(0L, NewbieTax.surchargeForMembers(-5))
    }

    @Test
    fun `member surcharge does not overflow`() {
        assertTrue(NewbieTax.surchargeForMembers(Int.MAX_VALUE) >= 0L)
    }
}

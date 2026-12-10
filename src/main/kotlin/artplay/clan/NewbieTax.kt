package artplay.clan

object NewbieTax {

    private const val BASE = 2.0
    private const val GROWTH = 1.3

    fun priceForMembers(n: Int): Long {
        if (n <= 1) return BASE.toLong()
        val value = BASE * Math.pow(GROWTH, (n - 1).toDouble())
        return if (!value.isFinite() || value >= Long.MAX_VALUE.toDouble()) {
            Long.MAX_VALUE
        } else {
            Math.round(value)
        }
    }

    /** Накопленная надбавка за уже существующих участников. */
    fun surchargeForMembers(memberCount: Int): Long {
        if (memberCount <= 0) return 0L
        val price = priceForMembers(memberCount)
        return if (price > Long.MAX_VALUE / memberCount) Long.MAX_VALUE
        else price * memberCount.toLong()
    }

    /** Полная стоимость улучшения с учётом количества участников. */
    fun recomputeCost(base: Int, members: Int): Double =
        base.toDouble() + surchargeForMembers(members).toDouble()
}

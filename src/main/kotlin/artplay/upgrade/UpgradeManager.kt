package artplay.upgrade

import artplay.clan.NewbieTax
import artplay.database.DatabaseManager
import java.util.concurrent.ConcurrentHashMap

data class UpgradeState(
    val type: UpgradeType,
    val purchased: Boolean,
    val active: Boolean,
    val paidBase: Long,
    val currentCost: Long
)

class UpgradeManager(private val database: DatabaseManager) {

    private val purchased = ConcurrentHashMap<Long, MutableSet<UpgradeType>>()
    private val active = ConcurrentHashMap<Long, MutableSet<UpgradeType>>()

    fun loadAll() {
        purchased.clear()
        active.clear()
        for (clan in database.getAllClans()) {
            val rows = database.getUpgrades(clan.id)
            val restored = rows.mapNotNull { UpgradeType.byKey(it.key) }.toMutableSet()
            val enabled = rows.filter { it.active }.mapNotNull { UpgradeType.byKey(it.key) }.toMutableSet()
            if (restored.isNotEmpty()) purchased[clan.id] = restored
            if (enabled.isNotEmpty()) active[clan.id] = enabled
        }
    }

    fun isPurchased(clanId: Long, type: UpgradeType): Boolean =
        purchased[clanId]?.contains(type) ?: false

    fun purchasedOf(clanId: Long): Set<UpgradeType> =
        purchased[clanId]?.toSet() ?: emptySet()

    fun isActive(clanId: Long, type: UpgradeType): Boolean =
        active[clanId]?.contains(type) ?: false

    fun setActive(clanId: Long, type: UpgradeType, enabled: Boolean) {
        if (!isPurchased(clanId, type)) {
            throw IllegalArgumentException("Улучшение ещё не куплено")
        }
        if (enabled) {
            active.getOrPut(clanId) { mutableSetOf() }.add(type)
        } else {
            active[clanId]?.remove(type)
        }
    }

    fun purchase(clanId: Long, type: UpgradeType, balance: Long): Long {
        if (isPurchased(clanId, type)) {
            throw IllegalArgumentException("Улучшение уже куплено")
        }
        // baseDiamond уже содержит формулу 3 + tier * 3.
        val cost = type.baseDiamond.toLong()
        if (balance < cost) {
            throw IllegalArgumentException("Недостаточно средств: требуется $cost")
        }
        database.addUpgrade(clanId, type.key, 1, cost.toDouble())
        purchased.getOrPut(clanId) { mutableSetOf() }.add(type)
        active.getOrPut(clanId) { mutableSetOf() }.add(type)
        return cost
    }

    /**
     * Доплата при вступлении нового участника: разница между надбавкой
     * для нового и прежнего количества участников по каждому купленному улучшению.
     */
    fun memberChangeTax(clanId: Long, previousCount: Int, newCount: Int): Long {
        if (newCount <= previousCount) return 0L
        val rows = database.getUpgrades(clanId)
        val previousSurcharge = NewbieTax.surchargeForMembers(previousCount)
        val newSurcharge = NewbieTax.surchargeForMembers(newCount)
        val surchargeDelta = (newSurcharge - previousSurcharge).coerceAtLeast(0L)

        var total = 0L
        for (row in rows) {
            if (UpgradeType.byKey(row.key) == null) continue
            if (total > Long.MAX_VALUE - surchargeDelta) return Long.MAX_VALUE
            total += surchargeDelta
        }
        return total
    }
}

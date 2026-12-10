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

data class MemberTaxAssessment(
    val amount: Long,
    val assessedUpgradeCosts: Map<String, Double>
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

    fun purchase(clanId: Long, type: UpgradeType, balance: Long, memberCount: Int): Long {
        if (isPurchased(clanId, type)) {
            throw IllegalArgumentException("Улучшение уже куплено")
        }
        // baseDiamond уже содержит базовую формулу 3 + tier * 3.
        val baseCost = type.baseDiamond.toLong()
        val surcharge = NewbieTax.surchargeForMembers(memberCount)
        val cost = if (surcharge > Long.MAX_VALUE - baseCost) Long.MAX_VALUE
        else baseCost + surcharge
        if (balance < cost) {
            throw IllegalArgumentException("Недостаточно средств: требуется $cost")
        }
        database.addUpgrade(clanId, type.key, 1, cost.toDouble())
        purchased.getOrPut(clanId) { mutableSetOf() }.add(type)
        active.getOrPut(clanId) { mutableSetOf() }.add(type)
        return cost
    }

    /**
     * Вычисляет недостающую надбавку для нового количества участников.
     * paid_base хранит уже начисленную стоимость, включая ранее внесённую
     * надбавку. Старые записи без надбавки автоматически доплачивают разницу.
     */
    fun memberChangeTax(clanId: Long, newMemberCount: Int): MemberTaxAssessment {
        val surcharge = NewbieTax.surchargeForMembers(newMemberCount)
        val assessedCosts = linkedMapOf<String, Double>()
        var total = 0L

        for (row in database.getUpgrades(clanId)) {
            val type = UpgradeType.byKey(row.key) ?: continue
            val alreadyAssessed = maxOf(row.paidBase, type.baseDiamond.toDouble())
            val targetCost = maxOf(
                alreadyAssessed,
                type.baseDiamond.toDouble() + surcharge.toDouble()
            )
            val delta = (targetCost - alreadyAssessed).toLong().coerceAtLeast(0L)
            if (total > Long.MAX_VALUE - delta) {
                total = Long.MAX_VALUE
            } else {
                total += delta
            }
            assessedCosts[row.key] = targetCost
        }

        return MemberTaxAssessment(total, assessedCosts)
    }
}

package artplay.gui

import artplay.ProgressiveClansPlugin
import artplay.database.Clan
import artplay.clan.ClanManager
import artplay.clan.NewbieTax
import artplay.upgrade.UpgradeType
import org.bukkit.Bukkit
import org.bukkit.ChatColor
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.inventory.ItemStack

class UpgradeGui(
    private val plugin: ProgressiveClansPlugin,
    private val clanManager: ClanManager
) : Listener {

    companion object {
        const val TITLE = "Улучшения клана"
        const val SIZE = 54
        const val ITEMS_PER_PAGE = 45
        private const val PREVIOUS_SLOT = 45
        private const val PAGE_INFO_SLOT = 49
        private const val NEXT_SLOT = 53
    }

    fun open(player: Player, clan: Clan, requestedPage: Int = 0) {
        val all = UpgradeType.values()
        val pageCount = ((all.size + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE).coerceAtLeast(1)
        val page = requestedPage.coerceIn(0, pageCount - 1)
        val inv = Bukkit.createInventory(null, SIZE, "$TITLE (${page + 1}/$pageCount)")
        val start = page * ITEMS_PER_PAGE
        val end = minOf(start + ITEMS_PER_PAGE, all.size)
        val memberCount = clanManager.membersOf(clan).size

        for (index in start until end) {
            val type = all[index]
            val bought = clanManager.upgradeManager.isPurchased(clan.id, type)
            inv.setItem(index - start, createItem(type, bought, memberCount))
        }

        val filler = namedItem(Material.GRAY_STAINED_GLASS_PANE, " ")
        for (slot in ITEMS_PER_PAGE until SIZE) {
            inv.setItem(slot, filler)
        }

        if (page > 0) {
            inv.setItem(PREVIOUS_SLOT, namedItem(
                Material.ARROW,
                ChatColor.YELLOW.toString() + "Предыдущая страница"
            ))
        }
        inv.setItem(PAGE_INFO_SLOT, namedItem(
            Material.BOOK,
            ChatColor.AQUA.toString() + "Страница ${page + 1} из $pageCount"
        ))
        if (page < pageCount - 1) {
            inv.setItem(NEXT_SLOT, namedItem(
                Material.ARROW,
                ChatColor.YELLOW.toString() + "Следующая страница"
            ))
        }
        player.openInventory(inv)
    }

    private fun namedItem(material: Material, name: String): ItemStack {
        val item = ItemStack(material)
        val meta = item.itemMeta
        if (meta != null) {
            meta.setDisplayName(name)
            item.itemMeta = meta
        }
        return item
    }

    private fun createItem(type: UpgradeType, bought: Boolean, memberCount: Int): ItemStack {
        val item = ItemStack(if (bought) Material.EMERALD else Material.DIAMOND)
        val meta = item.itemMeta ?: return item
        val baseCost = type.baseDiamond.toLong()
        val surcharge = NewbieTax.surchargeForMembers(memberCount)
        val totalCost = if (surcharge > Long.MAX_VALUE - baseCost) Long.MAX_VALUE
        else baseCost + surcharge
        meta.setDisplayName(ChatColor.GREEN.toString() + type.displayName)
        meta.lore = listOf(
            ChatColor.GRAY.toString() + "Уровень: " + type.tier,
            ChatColor.GRAY.toString() + "Цена: " + totalCost + " монет",
            if (bought) ChatColor.GREEN.toString() + "Куплено"
            else ChatColor.YELLOW.toString() + "Нажмите, чтобы купить"
        )
        item.itemMeta = meta
        return item
    }

    @EventHandler
    fun onClick(e: InventoryClickEvent) {
        if (!e.view.title.startsWith("$TITLE ")) return
        e.isCancelled = true

        val player = e.whoClicked as? Player ?: return
        if (e.rawSlot < 0 || e.rawSlot >= e.view.topInventory.size) return

        val clan = clanManager.clanOf(player) ?: return
        val match = Regex("""\((\d+)/(\d+)\)$""").find(e.view.title) ?: return
        val page = (match.groupValues[1].toIntOrNull() ?: return) - 1
        val pageCount = match.groupValues[2].toIntOrNull() ?: return
        if (page !in 0 until pageCount) return

        when (e.rawSlot) {
            PREVIOUS_SLOT -> {
                if (page > 0) open(player, clan, page - 1)
                return
            }
            NEXT_SLOT -> {
                if (page < pageCount - 1) open(player, clan, page + 1)
                return
            }
            PAGE_INFO_SLOT -> return
        }

        if (e.rawSlot !in 0 until ITEMS_PER_PAGE) return
        val index = page * ITEMS_PER_PAGE + e.rawSlot
        val type = UpgradeType.values().getOrNull(index) ?: return

        if (clanManager.upgradeManager.isPurchased(clan.id, type)) {
            player.sendMessage(ChatColor.RED.toString() + "Уже куплено")
            return
        }

        try {
            val outcome = clanManager.purchaseUpgradeType(player, type.key)
            player.sendMessage(
                ChatColor.GREEN.toString() + "Куплено за " + outcome.cost + " монет!"
            )
            open(player, clan, page)
        } catch (exception: Exception) {
            player.sendMessage(ChatColor.RED.toString() + "Ошибка: " + exception.message)
        }
    }
}

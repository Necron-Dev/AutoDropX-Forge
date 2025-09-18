package ench.autodropx.forge.feature.config

import ench.autodropx.forge.Config.saveCurrentConfig
import net.minecraft.world.Container
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack

class ConfigContainerMenu(
    windowId: Int,
    playerInventory: Inventory,
) : AbstractContainerMenu(null, windowId) {
    private val configSlots = Array(54) { ConfigItem(ItemStack.EMPTY) }

    class ConfigItem(
        val item: ItemStack,
    ) {
        var matchMode: MatchMode = MatchMode.ID
        var leastAmount = 0
        var selectedTag: String? = null // 选中的特定标签
        var enabled = false

        enum class MatchMode {
            ID, // 只匹配物品ID
            ID_NBT, // 匹配物品ID和NBT
            ITEM_TAG, // 匹配物品标签（通用模式，使用第一个标签或selectedTag）
        }

        // 复制构造函数，用于保持现有的配置
        constructor(other: ConfigItem) : this(other.item.copy()) {
            this.matchMode = other.matchMode
            this.leastAmount = other.leastAmount
            this.selectedTag = other.selectedTag
            this.enabled = other.enabled
        }

        // 带参数的构造函数
        constructor(
            item: ItemStack,
            matchMode: MatchMode,
            leastAmount: Int,
            selectedTag: String? = null,
            enabled: Boolean = true,
        ) : this(item) {
            this.matchMode = matchMode
            this.leastAmount = leastAmount
            this.selectedTag = selectedTag
            this.enabled = enabled
        }

        // 获取所有可用的标签
        fun getAvailableTags(): List<String> =
            item.item
                .builtInRegistryHolder()
                .tags()
                .map { it.location().toString() }
                .toList()

        // 获取当前使用的标签
        fun getCurrentTag(): String? {
            val availableTags = getAvailableTags()
            return when {
                selectedTag != null && availableTags.contains(selectedTag) -> selectedTag
                availableTags.isNotEmpty() -> availableTags.first()
                else -> null
            }
        }
    }

    init {
        // 6 is container rows
        val k = (6 - 4) * 18
        for (row in 0 until 3) {
            for (col in 0 until 9) {
                addSlot(PlayerInventorySlot(playerInventory, col + row * 9 + 9, 8 + col * 18, 103 + row * 18 + k))
            }
        }

        for (col in 0 until 9) {
            addSlot(PlayerInventorySlot(playerInventory, col, 8 + col * 18, 161 + k))
        }
    }

    override fun quickMoveStack(
        player: Player,
        index: Int,
    ): ItemStack = ItemStack.EMPTY

    override fun stillValid(player: Player) = true

    fun setConfigItemEnabled(
        index: Int,
        enabled: Boolean,
    ) {
        if (index in 0 until configSlots.size && !configSlots[index].item.isEmpty) {
            val existingConfig = configSlots[index]
            configSlots[index] =
                ConfigItem(
                    existingConfig.item,
                    existingConfig.matchMode,
                    existingConfig.leastAmount,
                    existingConfig.selectedTag,
                    enabled, // 新增：设置启用状态
                )
        }
        saveCurrentConfig(this)
    }

    fun setConfigItem(
        index: Int,
        item: ItemStack,
    ) {
        if (index in 0 until configSlots.size) {
            val existingConfig = configSlots[index]
            // 如果是空槽位，创建新的配置项，否则保持原有配置
            if (existingConfig.item.isEmpty) {
                configSlots[index] = ConfigItem(item.copy().apply { count = 1 })
            } else {
                // 更新物品但保持现有配置
                configSlots[index] =
                    ConfigItem(
                        item.copy().apply { count = 1 },
                        existingConfig.matchMode,
                        existingConfig.leastAmount,
                    )
            }
        }
        saveCurrentConfig(this)
    }

    fun setConfigItemMode(
        index: Int,
        matchMode: ConfigItem.MatchMode,
    ) {
        if (index in 0 until configSlots.size && !configSlots[index].item.isEmpty) {
            val existingConfig = configSlots[index]
            configSlots[index] =
                ConfigItem(
                    existingConfig.item,
                    matchMode,
                    existingConfig.leastAmount,
                    existingConfig.selectedTag,
                )
        }
        saveCurrentConfig(this)
    }

    fun setConfigItemTag(
        index: Int,
        tag: String?,
    ) {
        if (index in 0 until configSlots.size && !configSlots[index].item.isEmpty) {
            val existingConfig = configSlots[index]
            configSlots[index] =
                ConfigItem(
                    existingConfig.item,
                    existingConfig.matchMode,
                    existingConfig.leastAmount,
                    tag,
                )
        }
        saveCurrentConfig(this)
    }

    fun setConfigItemAmount(
        index: Int,
        amount: Int,
    ) {
        if (index in 0 until configSlots.size && !configSlots[index].item.isEmpty) {
            val existingConfig = configSlots[index]
            configSlots[index] =
                ConfigItem(
                    existingConfig.item,
                    existingConfig.matchMode,
                    amount.coerceAtLeast(0),
                    existingConfig.selectedTag,
                )
        }
        saveCurrentConfig(this)
    }

    fun getConfigItem(index: Int): ConfigItem =
        if (index in 0 until configSlots.size) {
            configSlots[index]
        } else {
            ConfigItem(ItemStack.EMPTY)
        }

    fun getConfigItems(): List<ConfigItem> = configSlots.toList()

    fun setConfigItems(items: List<ConfigItem>) {
        configSlots.fill(ConfigItem(ItemStack.EMPTY))
        items.forEachIndexed { index, item ->
            if (index < configSlots.size) {
                configSlots[index] = ConfigItem(item)
            }
        }
    }

    fun clearConfigItem(index: Int) {
        if (index in 0 until configSlots.size) {
            configSlots[index] = ConfigItem(ItemStack.EMPTY)
        }
        saveCurrentConfig(this)
    }

    inner class PlayerInventorySlot(
        container: Container,
        slot: Int,
        x: Int,
        y: Int,
    ) : Slot(container, slot, x, y) {
        override fun mayPlace(stack: ItemStack) = false

        override fun mayPickup(player: Player) = false
    }
}

package ench.autodropx.forge.feature.config

import ench.autodropx.forge.AutoDropXForge
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.item.ItemStack

object ConfigManager {
    private var configuredItems = mutableListOf<ConfigContainerMenu.ConfigItem>()

    fun saveConfig(items: List<ConfigContainerMenu.ConfigItem>) {
        configuredItems.clear()
        configuredItems.addAll(
            items.filter { !it.item.isEmpty }.map {
                ConfigContainerMenu.ConfigItem(it)
            },
        )

        AutoDropXForge.logger.info("Config saved with ${configuredItems.size} items.")
    }

    fun loadConfig(): List<ConfigContainerMenu.ConfigItem> = configuredItems.toList()

    fun getConfiguredItems(): List<ConfigContainerMenu.ConfigItem> = configuredItems.toList()

    fun isItemConfigured(item: ItemStack): ConfigContainerMenu.ConfigItem? =
        configuredItems.find { configItem ->
            matchesItem(configItem, item)
        }

    fun shouldKeepItem(
        item: ItemStack,
        currentCount: Int,
    ): Boolean {
        val configItem = isItemConfigured(item) ?: return false
        return currentCount <= configItem.leastAmount
    }

    private fun matchesItem(
        configItem: ConfigContainerMenu.ConfigItem,
        item: ItemStack,
    ): Boolean =
        when (configItem.matchMode) {
            ConfigContainerMenu.ConfigItem.MatchMode.ID -> {
                // 只匹配物品ID
                configItem.item.item == item.item
            }
            ConfigContainerMenu.ConfigItem.MatchMode.ID_NBT -> {
                // 匹配物品ID和NBT
                ItemStack.isSameItemSameTags(configItem.item, item)
            }
            ConfigContainerMenu.ConfigItem.MatchMode.ITEM_TAG -> {
                // 匹配特定的物品标签
                matchesItemByTag(configItem, item)
            }
        }

    private fun matchesItemByTag(
        configItem: ConfigContainerMenu.ConfigItem,
        item: ItemStack,
    ): Boolean {
        val targetTag = configItem.getCurrentTag() ?: return false
        val itemTags =
            item.item
                .builtInRegistryHolder()
                .tags()
                .map { it.location().toString() }
                .toList()
        return itemTags.contains(targetTag)
    }

    // 序列化配置到NBT（用于保存到文件）
    fun serializeToNBT(): CompoundTag {
        val nbt = CompoundTag()
        val itemsNBT = CompoundTag()

        configuredItems.forEachIndexed { index, configItem ->
            val itemNBT = CompoundTag()
            itemNBT.put("item", configItem.item.save(CompoundTag()))
            itemNBT.putString("matchMode", configItem.matchMode.name)
            itemNBT.putInt("leastAmount", configItem.leastAmount)

            // 保存选中的标签
            configItem.selectedTag?.let { tag ->
                itemNBT.putString("selectedTag", tag)
            }

            itemsNBT.put(index.toString(), itemNBT)
        }

        nbt.put("items", itemsNBT)
        nbt.putInt("count", configuredItems.size)
        return nbt
    }

    // 从NBT反序列化配置（用于从文件加载）
    fun deserializeFromNBT(nbt: CompoundTag) {
        configuredItems.clear()

        if (!nbt.contains("items")) return

        val itemsNBT = nbt.getCompound("items")
        val count = nbt.getInt("count")

        for (i in 0 until count) {
            val itemNBT = itemsNBT.getCompound(i.toString())
            if (itemNBT.isEmpty) continue

            try {
                val itemStack = ItemStack.of(itemNBT.getCompound("item"))
                val matchMode =
                    try {
                        ConfigContainerMenu.ConfigItem.MatchMode.valueOf(
                            itemNBT.getString("matchMode"),
                        )
                    } catch (e: Exception) {
                        ConfigContainerMenu.ConfigItem.MatchMode.ID
                    }
                val leastAmount = itemNBT.getInt("leastAmount")
                val selectedTag =
                    if (itemNBT.contains("selectedTag")) {
                        itemNBT.getString("selectedTag")
                    } else {
                        null
                    }

                val configItem = ConfigContainerMenu.ConfigItem(itemStack, matchMode, leastAmount, selectedTag)
                configuredItems.add(configItem)
            } catch (e: Exception) {
                AutoDropXForge.logger.info("Failed to load config item at index $i: ${e.message}")
            }
        }

        AutoDropXForge.logger.info("Loaded ${configuredItems.size} config items from NBT.")
    }
}

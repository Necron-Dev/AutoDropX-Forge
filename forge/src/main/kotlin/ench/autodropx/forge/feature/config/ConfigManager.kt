package ench.autodropx.forge.feature.config

import ench.autodropx.forge.AutoDropXForge
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.TagParser
import net.minecraft.world.item.ItemStack
import net.minecraftforge.fml.loading.FMLPaths
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

object ConfigManager {
    var modEnabled: Boolean = false
    private var configuredItems = mutableListOf<ConfigContainerMenu.ConfigItem>()
    private val configFileName = "autodropx.snbt"

    private fun configPath(): Path = FMLPaths.CONFIGDIR.get().resolve(configFileName)

    private fun ensureConfigDir() {
        val dir = configPath().parent
        if (!Files.exists(dir)) {
            try {
                Files.createDirectories(dir)
            } catch (_: Exception) {
            }
        }
    }

    fun saveConfig(items: List<ConfigContainerMenu.ConfigItem>) {
        configuredItems.clear()
        configuredItems.addAll(
            items.filter { !it.item.isEmpty }.map {
                ConfigContainerMenu.ConfigItem(it)
            },
        )

        // 落盘保存
        try {
            saveToFile()
            AutoDropXForge.logger.info("Config saved with " + configuredItems.size + " items (written to file).")
        } catch (e: Exception) {
            AutoDropXForge.logger.info("Failed to save config to file: " + e.message)
        }
    }

    fun loadConfig(): List<ConfigContainerMenu.ConfigItem> = configuredItems.toList()

    fun getConfiguredItems(): List<ConfigContainerMenu.ConfigItem> = configuredItems.toList()

    fun isItemConfigured(item: ItemStack): ConfigContainerMenu.ConfigItem? =
        configuredItems
            .filter {
                it.enabled
            }.find { configItem ->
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
            itemNBT.putBoolean("enabled", configItem.enabled)

            // 保存选中的标签
            configItem.selectedTag?.let { tag ->
                itemNBT.putString("selectedTag", tag)
            }

            itemsNBT.put(index.toString(), itemNBT)
        }

        nbt.put("items", itemsNBT)
        nbt.putInt("count", configuredItems.size)
        nbt.putBoolean("modEnabled", modEnabled)
        return nbt
    }

    // 从NBT反序列化配置（用于从文件加载）
    fun deserializeFromNBT(nbt: CompoundTag) {
        configuredItems.clear()

        modEnabled =
            if (nbt.contains("modEnabled")) {
                nbt.getBoolean("modEnabled")
            } else {
                false // 默认禁用
            }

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
                val enabled =
                    if (itemNBT.contains("enabled")) {
                        itemNBT.getBoolean("enabled")
                    } else {
                        true
                    }

                val configItem = ConfigContainerMenu.ConfigItem(itemStack, matchMode, leastAmount, selectedTag, enabled)
                configuredItems.add(configItem)
            } catch (e: Exception) {
                AutoDropXForge.logger.info("Failed to load config item at index $i: ${e.message}")
            }
        }

        AutoDropXForge.logger.info("Loaded " + configuredItems.size + " config items from NBT.")
    }

    // 将配置写入文件（使用 SNBT 文本格式，便于查看与合并）
    @Throws(Exception::class)
    fun saveToFile() {
        ensureConfigDir()
        val snbt = serializeToNBT().toString()
        val path = configPath()
        val tmp = path.resolveSibling(path.fileName.toString() + ".tmp")
        // 先写入临时文件，再原子替换，降低损坏风险
        Files.writeString(
            tmp,
            snbt,
            StandardCharsets.UTF_8,
            StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE,
        )
        Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    // 从文件加载配置（如果存在）
    fun loadFromFile() {
        try {
            val path = configPath()
            if (!Files.exists(path)) {
                AutoDropXForge.logger.info("Config file not found, using defaults.")
                return
            }
            val snbt = Files.readString(path, StandardCharsets.UTF_8)
            val tag = TagParser.parseTag(snbt)
            if (tag is CompoundTag) {
                deserializeFromNBT(tag)
                AutoDropXForge.logger.info("Config loaded from file: " + path.fileName)
            } else {
                AutoDropXForge.logger.info("Config file root is not a CompoundTag, ignoring.")
            }
        } catch (e: Exception) {
            AutoDropXForge.logger.info("Failed to load config from file: " + e.message)
        }
    }
}

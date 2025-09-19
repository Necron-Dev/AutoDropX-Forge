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

    // Legacy single-file config
    private const val legacyConfigFileName = "autodropx.snbt"

    // Multi-page layout (1..9)
    private const val baseDirName = "autodropx"
    private const val profilesDirName = "profiles"
    private const val activeProfileFileName = "active_profile.txt"

    private const val TOTAL_PAGES = 9
    private var currentPage: Int = 1

    private fun baseDir(): Path = FMLPaths.CONFIGDIR.get().resolve(baseDirName)
    private fun profilesDir(): Path = baseDir().resolve(profilesDirName)
    private fun activeProfilePath(): Path = baseDir().resolve(activeProfileFileName)
    private fun legacyConfigPath(): Path = FMLPaths.CONFIGDIR.get().resolve(legacyConfigFileName)

    private fun configPath(): Path = profilesDir().resolve("page$currentPage.snbt")

    private fun ensureDirs() {
        val dir = baseDir()
        if (!Files.exists(dir)) {
            try { Files.createDirectories(dir) } catch (_: Exception) {}
        }
        val pdir = profilesDir()
        if (!Files.exists(pdir)) {
            try { Files.createDirectories(pdir) } catch (_: Exception) {}
        }
    }

    fun getCurrentPage(): Int = currentPage
    fun getTotalPages(): Int = TOTAL_PAGES

    private fun readActivePageIfAny(): Int? =
        try {
            val path = activeProfilePath()
            if (Files.exists(path)) {
                Files.readString(path, StandardCharsets.UTF_8).trim().toIntOrNull()?.takeIf { it in 1..TOTAL_PAGES }
            } else null
        } catch (_: Exception) { null }

    private fun writeActivePage() {
        ensureDirs()
        try {
            Files.writeString(
                activeProfilePath(),
                currentPage.toString(),
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE,
            )
        } catch (e: Exception) {
            AutoDropXForge.logger.info("Failed to write active page: ${e.message}")
        }
    }

    fun switchToPage(page: Int): Boolean {
        val newPage = page.coerceIn(1, TOTAL_PAGES)
        if (newPage == currentPage) return true
        currentPage = newPage
        writeActivePage()
        loadCurrentPageFromDisk()
        return true
    }

    // For compatibility with existing calls in UI
    fun switchToNextProfile(): Boolean = switchToPage(currentPage % TOTAL_PAGES + 1)
    fun switchToPrevProfile(): Boolean = switchToPage((currentPage - 2 + TOTAL_PAGES) % TOTAL_PAGES + 1)

    fun saveConfig(items: List<ConfigContainerMenu.ConfigItem>) {
        configuredItems.clear()
        configuredItems.addAll(items.filter { !it.item.isEmpty }.map { ConfigContainerMenu.ConfigItem(it) })

        try {
            saveToFile()
            AutoDropXForge.logger.info("Config saved for page #$currentPage with ${configuredItems.size} items.")
        } catch (e: Exception) {
            AutoDropXForge.logger.info("Failed to save config to file: ${e.message}")
        }
    }

    fun loadConfig(): List<ConfigContainerMenu.ConfigItem> = configuredItems.toList()
    fun getConfiguredItems(): List<ConfigContainerMenu.ConfigItem> = configuredItems.toList()

    fun isItemConfigured(item: ItemStack): ConfigContainerMenu.ConfigItem? =
        configuredItems.filter { it.enabled }.find { configItem -> matchesItem(configItem, item) }

    fun shouldKeepItem(item: ItemStack, currentCount: Int): Boolean {
        val configItem = isItemConfigured(item) ?: return false
        return currentCount <= configItem.leastAmount
    }

    private fun matchesItem(configItem: ConfigContainerMenu.ConfigItem, item: ItemStack): Boolean = when (configItem.matchMode) {
        ConfigContainerMenu.ConfigItem.MatchMode.ID -> configItem.item.item == item.item
        ConfigContainerMenu.ConfigItem.MatchMode.ID_NBT -> ItemStack.isSameItemSameTags(configItem.item, item)
        ConfigContainerMenu.ConfigItem.MatchMode.ITEM_TAG -> matchesItemByTag(configItem, item)
    }

    private fun matchesItemByTag(configItem: ConfigContainerMenu.ConfigItem, item: ItemStack): Boolean {
        val targetTag = configItem.getCurrentTag() ?: return false
        val itemTags = item.item.builtInRegistryHolder().tags().map { it.location().toString() }.toList()
        return itemTags.contains(targetTag)
    }

    // NBT I/O
    fun serializeToNBT(): CompoundTag {
        val nbt = CompoundTag()
        val itemsNBT = CompoundTag()

        configuredItems.forEachIndexed { index, configItem ->
            val itemNBT = CompoundTag()
            itemNBT.put("item", configItem.item.save(CompoundTag()))
            itemNBT.putString("matchMode", configItem.matchMode.name)
            itemNBT.putInt("leastAmount", configItem.leastAmount)
            itemNBT.putBoolean("enabled", configItem.enabled)
            configItem.selectedTag?.let { tag -> itemNBT.putString("selectedTag", tag) }
            itemsNBT.put(index.toString(), itemNBT)
        }

        nbt.put("items", itemsNBT)
        nbt.putInt("count", configuredItems.size)
        nbt.putBoolean("modEnabled", modEnabled)
        return nbt
    }

    fun deserializeFromNBT(nbt: CompoundTag) {
        configuredItems.clear()
        modEnabled = if (nbt.contains("modEnabled")) nbt.getBoolean("modEnabled") else false
        if (!nbt.contains("items")) return

        val itemsNBT = nbt.getCompound("items")
        val count = nbt.getInt("count")
        for (i in 0 until count) {
            val itemNBT = itemsNBT.getCompound(i.toString())
            if (itemNBT.isEmpty) continue
            try {
                val itemStack = ItemStack.of(itemNBT.getCompound("item"))
                val matchMode = try {
                    ConfigContainerMenu.ConfigItem.MatchMode.valueOf(itemNBT.getString("matchMode"))
                } catch (e: Exception) {
                    ConfigContainerMenu.ConfigItem.MatchMode.ID
                }
                val leastAmount = itemNBT.getInt("leastAmount")
                val selectedTag = if (itemNBT.contains("selectedTag")) itemNBT.getString("selectedTag") else null
                val enabled = if (itemNBT.contains("enabled")) itemNBT.getBoolean("enabled") else true
                val configItem = ConfigContainerMenu.ConfigItem(itemStack, matchMode, leastAmount, selectedTag, enabled)
                configuredItems.add(configItem)
            } catch (e: Exception) {
                AutoDropXForge.logger.info("Failed to load config item at index $i: ${e.message}")
            }
        }
        AutoDropXForge.logger.info("Loaded ${configuredItems.size} config items from NBT.")
    }

    @Throws(Exception::class)
    fun saveToFile() {
        ensureDirs()
        val snbt = serializeToNBT().toString()
        val path = configPath()
        val tmp = path.resolveSibling(path.fileName.toString() + ".tmp")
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

    private fun loadCurrentPageFromDisk() {
        try {
            ensureDirs()

            val path = configPath()
            if (!Files.exists(path)) {
                // Try migrate legacy single file to page1
                val legacy = legacyConfigPath()
                if (currentPage == 1 && Files.exists(legacy)) {
                    try {
                        val snbtLegacy = Files.readString(legacy, StandardCharsets.UTF_8)
                        val tagLegacy = TagParser.parseTag(snbtLegacy)
                        if (tagLegacy is CompoundTag) {
                            deserializeFromNBT(tagLegacy)
                            saveToFile()
                            AutoDropXForge.logger.info("Migrated legacy config to page #$currentPage.")
                            return
                        }
                    } catch (_: Exception) {}
                }
            }

            if (!Files.exists(path)) {
                AutoDropXForge.logger.info("Config file not found for page #$currentPage, using defaults.")
                configuredItems.clear()
                modEnabled = false
                return
            }

            val snbt = Files.readString(path, StandardCharsets.UTF_8)
            val tag = TagParser.parseTag(snbt)
            if (tag is CompoundTag) {
                deserializeFromNBT(tag)
                AutoDropXForge.logger.info("Config loaded from file: $baseDirName/$profilesDirName/${path.fileName}")
            } else {
                AutoDropXForge.logger.info("Config file root is not a CompoundTag, ignoring.")
            }
        } catch (e: Exception) {
            AutoDropXForge.logger.info("Failed to load config from file: ${e.message}")
        }
    }

    // Called once during mod init
    fun initialize() {
        try {
            ensureDirs()
            readActivePageIfAny()?.let { currentPage = it }
        } catch (_: Exception) {}
        loadCurrentPageFromDisk()
    }
}

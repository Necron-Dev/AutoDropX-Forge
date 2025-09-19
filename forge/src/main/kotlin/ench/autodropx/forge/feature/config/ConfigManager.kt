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

    // New multi-profile layout
    private const val baseDirName = "autodropx"
    private const val profilesDirName = "profiles"
    private const val activeProfileFileName = "active_profile.txt"

    private var currentProfile: String = "default"

    private fun baseDir(): Path = FMLPaths.CONFIGDIR.get().resolve(baseDirName)
    private fun profilesDir(): Path = baseDir().resolve(profilesDirName)
    private fun activeProfilePath(): Path = baseDir().resolve(activeProfileFileName)
    private fun legacyConfigPath(): Path = FMLPaths.CONFIGDIR.get().resolve(legacyConfigFileName)

    private fun configPath(): Path = profilesDir().resolve("$currentProfile.snbt")

    private fun ensureDirs() {
        val dir = baseDir()
        if (!Files.exists(dir)) {
            try {
                Files.createDirectories(dir)
            } catch (_: Exception) {
            }
        }
        val pdir = profilesDir()
        if (!Files.exists(pdir)) {
            try {
                Files.createDirectories(pdir)
            } catch (_: Exception) {
            }
        }
    }

    fun getCurrentProfileName(): String = currentProfile

    fun listProfiles(): List<String> {
        ensureDirs()
        val names = mutableListOf<String>()
        try {
            Files.newDirectoryStream(profilesDir(), "*.snbt").use { ds ->
                for (p in ds) {
                    val fn = p.fileName.toString()
                    if (fn.endsWith(".snbt")) names.add(fn.removeSuffix(".snbt"))
                }
            }
        } catch (_: Exception) {
        }
        return names.sorted()
    }

    private fun readActiveProfileIfAny(): String? =
        try {
            val path = activeProfilePath()
            if (Files.exists(path)) {
                Files.readString(path, StandardCharsets.UTF_8).trim().ifEmpty { null }
            } else null
        } catch (_: Exception) {
            null
        }

    private fun writeActiveProfile() {
        ensureDirs()
        try {
            Files.writeString(
                activeProfilePath(),
                currentProfile,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE,
            )
        } catch (e: Exception) {
            AutoDropXForge.logger.info("Failed to write active profile: ${e.message}")
        }
    }

    private fun ensureProfileExists(name: String): Boolean {
        ensureDirs()
        val path = profilesDir().resolve("$name.snbt")
        return Files.exists(path)
    }

    private fun generateUniqueProfileName(prefix: String = "profile"): String {
        val existing = listProfiles().toSet()
        if ("default" !in existing) return "default"
        var i = 1
        while (true) {
            val name = "$prefix$i"
            if (name !in existing) return name
            i++
        }
    }

    fun switchToProfile(name: String): Boolean {
        if (name == currentProfile) return true
        if (!ensureProfileExists(name)) return false
        currentProfile = name
        writeActiveProfile()
        // reload items from this profile file
        loadFromFile()
        return true
    }

    fun switchToNextProfile(): Boolean {
        val all = listProfiles()
        if (all.isEmpty()) return false
        val idx = all.indexOf(currentProfile).coerceAtLeast(0)
        val next = all[(idx + 1) % all.size]
        return switchToProfile(next)
    }

    fun switchToPrevProfile(): Boolean {
        val all = listProfiles()
        if (all.isEmpty()) return false
        val idx = all.indexOf(currentProfile).coerceAtLeast(0)
        val prev = all[(idx - 1 + all.size) % all.size]
        return switchToProfile(prev)
    }

    private fun sanitizeProfileName(name: String): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return ""
        // allow only letters, digits, dash and underscore
        val sanitized = trimmed.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return sanitized.trim('_', '-').take(64)
    }

    fun renameCurrentProfile(newNameRaw: String): Boolean {
        ensureDirs()
        val newName = sanitizeProfileName(newNameRaw)
        if (newName.isEmpty()) return false
        if (newName == currentProfile) return true
        val toPath = profilesDir().resolve("$newName.snbt")
        if (Files.exists(toPath)) return false

        // Ensure source exists on disk
        val fromPath = configPath()
        if (!Files.exists(fromPath)) {
            try {
                saveToFile()
            } catch (_: Exception) {
            }
        }

        return try {
            if (Files.exists(fromPath)) {
                try {
                    Files.move(fromPath, toPath, StandardCopyOption.REPLACE_EXISTING)
                } catch (e: Exception) {
                    // Fallback: write to new file if move fails
                    val snbt = serializeToNBT().toString()
                    Files.writeString(
                        toPath,
                        snbt,
                        StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.TRUNCATE_EXISTING,
                        StandardOpenOption.WRITE,
                    )
                    Files.deleteIfExists(fromPath)
                }
            } else {
                // No existing file: just write to target
                saveToFile()
            }
            currentProfile = newName
            writeActiveProfile()
            true
        } catch (e: Exception) {
            AutoDropXForge.logger.info("Failed to rename profile: ${e.message}")
            false
        }
    }

    fun createProfile(copyCurrent: Boolean = true): String {
        ensureDirs()
        val name = generateUniqueProfileName()
        val oldItems = configuredItems.toList()
        currentProfile = name
        configuredItems.clear()
        if (copyCurrent) configuredItems.addAll(oldItems.map { ConfigContainerMenu.ConfigItem(it) })
        // keep modEnabled per-profile
        try {
            saveToFile()
            writeActiveProfile()
            AutoDropXForge.logger.info("Created new profile '$name'")
        } catch (e: Exception) {
            AutoDropXForge.logger.info("Failed to create profile '$name': ${e.message}")
        }
        return name
    }

    fun deleteCurrentProfile(): Boolean {
        val all = listProfiles()
        if (all.size <= 1) return false // keep at least one profile
        val cur = currentProfile
        val idx = all.indexOf(cur).coerceAtLeast(0)
        val next = all.getOrNull((idx + 1) % all.size) ?: all.first()
        return try {
            Files.deleteIfExists(configPath())
            AutoDropXForge.logger.info("Deleted profile '$cur'")
            currentProfile = next
            writeActiveProfile()
            loadFromFile()
            true
        } catch (e: Exception) {
            AutoDropXForge.logger.info("Failed to delete profile '$cur': ${e.message}")
            false
        }
    }

    fun saveConfig(items: List<ConfigContainerMenu.ConfigItem>) {
        configuredItems.clear()
        configuredItems.addAll(
            items.filter { !it.item.isEmpty }.map { ConfigContainerMenu.ConfigItem(it) },
        )

        // 落盘保存
        try {
            saveToFile()
            AutoDropXForge.logger.info(
                "Config saved for profile '" + currentProfile + "' with " + configuredItems.size + " items.",
            )
        } catch (e: Exception) {
            AutoDropXForge.logger.info("Failed to save config to file: " + e.message)
        }
    }

    fun loadConfig(): List<ConfigContainerMenu.ConfigItem> = configuredItems.toList()

    fun getConfiguredItems(): List<ConfigContainerMenu.ConfigItem> = configuredItems.toList()

    fun isItemConfigured(item: ItemStack): ConfigContainerMenu.ConfigItem? =
        configuredItems
            .filter { it.enabled }
            .find { configItem -> matchesItem(configItem, item) }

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

        modEnabled = if (nbt.contains("modEnabled")) {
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
        ensureDirs()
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
            ensureDirs()

            // 1) 读取激活的profile名
            readActiveProfileIfAny()?.let { currentProfile = it }

            val profiles = listProfiles()

            // 2) 如果当前profile文件存在，直接读取
            var path = configPath()
            if (!Files.exists(path)) {
                // 3) 如果没有profile文件但存在旧版单文件配置，迁移为默认profile
                val legacy = legacyConfigPath()
                if (Files.exists(legacy)) {
                    try {
                        currentProfile = if (profiles.contains("default")) generateUniqueProfileName() else "default"
                        writeActiveProfile()
                        val snbtLegacy = Files.readString(legacy, StandardCharsets.UTF_8)
                        val tagLegacy = TagParser.parseTag(snbtLegacy)
                        if (tagLegacy is CompoundTag) {
                            deserializeFromNBT(tagLegacy)
                            saveToFile() // 保存到新的profile文件
                            AutoDropXForge.logger.info("Migrated legacy config to profile '" + currentProfile + "'.")
                            return
                        }
                    } catch (_: Exception) {
                    }
                }

                // 4) 没有旧文件：若已有其它profiles，就切换到第一个
                if (profiles.isNotEmpty()) {
                    currentProfile = profiles.first()
                    writeActiveProfile()
                    path = configPath()
                }
            }

            if (!Files.exists(path)) {
                AutoDropXForge.logger.info("Config file not found for profile '" + currentProfile + "', using defaults.")
                configuredItems.clear()
                modEnabled = false
                return
            }

            val snbt = Files.readString(path, StandardCharsets.UTF_8)
            val tag = TagParser.parseTag(snbt)
            if (tag is CompoundTag) {
                deserializeFromNBT(tag)
                AutoDropXForge.logger.info(
                    "Config loaded from file: " + baseDirName + "/" + profilesDirName + "/" + path.fileName,
                )
            } else {
                AutoDropXForge.logger.info("Config file root is not a CompoundTag, ignoring.")
            }
        } catch (e: Exception) {
            AutoDropXForge.logger.info("Failed to load config from file: " + e.message)
        }
    }
}

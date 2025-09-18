package ench.autodropx.forge

import ench.autodropx.forge.AutoDropXForge.MC
import ench.autodropx.forge.feature.config.ConfigContainerMenu
import ench.autodropx.forge.feature.config.ConfigContainerScreen
import ench.autodropx.forge.feature.config.ConfigManager
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

object Config {
    var enabled: Boolean
        get() = ConfigManager.modEnabled
        set(value) {
            ConfigManager.modEnabled = value
            // 保存配置到文件
            ConfigManager.saveToFile()
        }

    fun openConfigScreen() {
        val player = MC.player ?: return

        val menu = ConfigContainerMenu(0, player.inventory)
        val screen = ConfigContainerScreen(menu, player.inventory, Component.translatable("screen.autodropx.config"))

        // 加载已保存的配置
        val savedConfig = ConfigManager.loadConfig()
        menu.setConfigItems(savedConfig)

        MC.setScreen(screen)
    }

    fun saveCurrentConfig(container: ConfigContainerMenu) {
        val items = container.getConfigItems()
        ConfigManager.saveConfig(items)
    }

    fun isItemEnabled(item: ItemStack): Boolean = ConfigManager.isItemConfigured(item) != null

    fun shouldKeepItem(
        item: ItemStack,
        currentCount: Int,
    ): Boolean = ConfigManager.shouldKeepItem(item, currentCount)

    fun getItemConfig(item: ItemStack): ConfigContainerMenu.ConfigItem? = ConfigManager.isItemConfigured(item)

    fun getConfiguredItems(): List<ConfigContainerMenu.ConfigItem> = ConfigManager.getConfiguredItems()
}

package ench.autodropx.forge

import ench.autodropx.AutoDropX
import ench.autodropx.forge.feature.config.ConfigManager
import net.minecraft.client.Minecraft
import net.minecraftforge.fml.common.Mod
import java.util.logging.Logger

@Mod(AutoDropX.MOD_ID)
object AutoDropXForge {
    val MC: Minecraft by lazy {
        Minecraft.getInstance()
    }

    val logger = Logger.getLogger("AutoDropXForge")

    init {
        ForgeEventHandler
        ModEventHandler
        ConfigManager.loadFromFile()
    }
}

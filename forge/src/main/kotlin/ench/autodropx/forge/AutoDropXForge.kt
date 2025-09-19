package ench.autodropx.forge

import ench.autodropx.AutoDropX
import ench.autodropx.forge.feature.config.ConfigManager
import net.minecraft.client.Minecraft
import net.minecraftforge.fml.common.Mod
import com.mojang.logging.LogUtils
import org.slf4j.Logger

@Mod(AutoDropX.MOD_ID)
object AutoDropXForge {
    val MC: Minecraft by lazy {
        Minecraft.getInstance()
    }

    val logger: Logger = LogUtils.getLogger()

    init {
        ForgeEventHandler
        ModEventHandler
        ConfigManager.loadFromFile()
    }
}

package ench.autodropx.forge

import ench.autodropx.AutoDropX
import net.minecraft.client.Minecraft
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.fml.common.Mod
import thedarkcolour.kotlinforforge.KotlinModLoadingContext

@Mod(AutoDropX.MOD_ID)
object AutoDropXForge {
    val MC: Minecraft by lazy {
        Minecraft.getInstance()
    }

    init {
        ForgeEventHandler
        ModEventHandler
    }
}

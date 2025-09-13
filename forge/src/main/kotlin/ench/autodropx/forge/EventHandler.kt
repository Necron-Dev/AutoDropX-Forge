package ench.autodropx.forge

import ench.autodropx.forge.feature.DropManager
import net.minecraftforge.client.event.RegisterKeyMappingsEvent
import net.minecraftforge.common.MinecraftForge
import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import thedarkcolour.kotlinforforge.forge.MOD_BUS
import thedarkcolour.kotlinforforge.forge.MOD_CONTEXT

object ForgeEventHandler {
    init {
        MinecraftForge.EVENT_BUS.addListener(::onTick)
    }

    fun onTick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return

        KeyBinding.checkPressed()

        DropManager.tick()
    }
}

object ModEventHandler {
    init {
        MOD_CONTEXT.getKEventBus().addListener(::registerKeybinding)
    }

    fun registerKeybinding(event: RegisterKeyMappingsEvent) {
        event.register(KeyBinding.switchKeyMapping)
    }
}

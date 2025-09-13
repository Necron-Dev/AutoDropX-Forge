package ench.autodropx.forge

import com.mojang.blaze3d.platform.InputConstants
import ench.autodropx.forge.AutoDropXForge.MC
import net.minecraft.ChatFormatting
import net.minecraft.client.KeyMapping
import net.minecraft.client.gui.components.ChatComponent
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import org.lwjgl.glfw.GLFW

object KeyBinding {
    val switchKeyMapping by lazy {
        KeyMapping(
            "key.autodropx.switch",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_B,
            "key.categories.autodropx",
        )
    }

    fun checkPressed() {
        while (switchKeyMapping.consumeClick()) {
            val nextState = !Config.enabled
            MC.player?.displayClientMessage(
                Component
                    .translatable(if (nextState) "autodropx.enabled" else "autodropx.disabled")
                    .withStyle(if (nextState) ChatFormatting.GREEN else ChatFormatting.GRAY),
                true,
            )
            MC.player?.playSound(
                SoundEvents.EXPERIENCE_ORB_PICKUP,
                0.8f,
                if (nextState) 1.2f else 0.8f,
            )
            Config.enabled = nextState
        }
    }
}

package ench.autodropx.forge.feature

import mezz.jei.api.gui.handlers.IGhostIngredientHandler
import mezz.jei.api.ingredients.ITypedIngredient
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.AbstractContainerMenu

class ConfigContainer : AbstractContainerMenu

class ConfigScreen :
    AbstractContainerScreen<ConfigContainer>,
    IRecipeTransferHandler<ConfigContainer, Any?>,
    IGhostIngredientHandler<ConfigScreen> {
    constructor(container: ConfigContainer, inventory: Inventory, title: Component) : super(container, inventory, title) {
    }

    override fun renderBg(
        guiGraphics: GuiGraphics,
        partialTick: Float,
        mouseX: Int,
        mouseY: Int,
    ) {
        TODO("Not yet implemented")
    }

    override fun <I : Any?> getTargetsTyped(
        gui: ConfigContainer,
        ingredient: ITypedIngredient<I?>,
        doStart: Boolean,
    ): List<IGhostIngredientHandler.Target<I?>?> {
        TODO("Not yet implemented")
    }

    override fun onComplete() {
        TODO("Not yet implemented")
    }
}

package ench.autodropx.forge.feature.config

import mezz.jei.api.IModPlugin
import mezz.jei.api.JeiPlugin
import mezz.jei.api.gui.handlers.IGhostIngredientHandler
import mezz.jei.api.ingredients.ITypedIngredient
import mezz.jei.api.registration.IGuiHandlerRegistration
import net.minecraft.client.renderer.Rect2i
import net.minecraft.resources.ResourceLocation

@JeiPlugin
class ConfigJEIPlugin : IModPlugin {
    override fun getPluginUid(): ResourceLocation = ResourceLocation.tryBuild("autodropx", "config_jei")!!

    override fun registerGuiHandlers(registration: IGuiHandlerRegistration) {
        registration
            .addGhostIngredientHandler(
                ConfigContainerScreen::class.java,
                object : IGhostIngredientHandler<ConfigContainerScreen> {
                    override fun <I : Any> getTargetsTyped(
                        gui: ConfigContainerScreen,
                        ingredient: ITypedIngredient<I>,
                        doStart: Boolean,
                    ): List<IGhostIngredientHandler.Target<I>> {
                        val handler = gui.getJEIHandler()!!

                        @Suppress("UNCHECKED_CAST")
                        val targets =
                            handler::class.java
                                .getMethod(
                                    "getTargetsTyped",
                                    ConfigContainerScreen::class.java,
                                    Any::class.java,
                                    Boolean::class.java,
                                ).invoke(handler, gui, ingredient, doStart) as List<Any>

                        return targets.map { target ->
                            object : IGhostIngredientHandler.Target<I> {
                                override fun getArea(): Rect2i = target::class.java.getMethod("getArea").invoke(target) as Rect2i

                                override fun accept(ingredient: I) {
                                    target::class.java.getMethod("accept", Any::class.java).invoke(target, ingredient)
                                }
                            }
                        }
                    }

                    override fun onComplete() {}
                },
            )
    }
}

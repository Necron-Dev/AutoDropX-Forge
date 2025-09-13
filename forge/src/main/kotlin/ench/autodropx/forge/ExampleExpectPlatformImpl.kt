package ench.autodropx.forge

import net.minecraftforge.fml.loading.FMLPaths
import java.nio.file.Path

object ExampleExpectPlatformImpl {
    /**
     * This is our actual method to [ExampleExpectPlatform.getConfigDirectory].
     */
    @JvmStatic // Jvm Static is required so that java can access it
    fun getConfigDirectory(): Path = FMLPaths.CONFIGDIR.get()
}

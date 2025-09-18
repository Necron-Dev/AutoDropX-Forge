package ench.autodropx.forge.feature.drop

import ench.autodropx.forge.AutoDropXForge.MC
import ench.autodropx.forge.Config
import ench.autodropx.forge.feature.config.ConfigManager
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.resources.ResourceLocation
import net.minecraft.tags.TagKey
import net.minecraft.world.inventory.ClickType
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries

object DropManager {
    val itemStackToDrop: ArrayDeque<ItemStackToDrop> = ArrayDeque()
    val stepsToDo: ArrayDeque<Step> = ArrayDeque()

    var ticksToDrop: Int = 0

    data class ItemStackToDrop(
        val resourceLocation: ResourceLocation?,
        val forgeTag: TagKey<Item>?,
        val count: Int,
        val tagHash: Int,
        val inventoryIndex: Int,
    )

    enum class Action {
        DROP_STACK,
        TAKE_HALF,
        PLACE_INTO_SLOT,
        DROP_HAND,
        DROP_SLOT,
    }

    data class Step(
        val inventoryIndex: Int,
        val action: Action,
    )

    fun processNewItems(items: List<Pair<Int, ItemStack>>) {
        items.forEach { (inventoryIndex, stack) ->
            if (Config.isItemEnabled(stack)) {
                val itemId = ForgeRegistries.ITEMS.getKey(stack.item)
                println("Detected item to drop: $itemId x${stack.count} at slot $inventoryIndex")

                ItemStackToDrop(
                    resourceLocation = itemId,
                    forgeTag = null,
                    count = stack.count,
                    tagHash = stack.tag.hashCode(),
                    inventoryIndex,
                ).also(itemStackToDrop::add)
            }
        }
    }

    fun restoreState() {
        val items = MC.player?.inventory?.items ?: return
        val a = DiffScanner.getNewItems(items)
        a.forEach {
            println("Adding item ${it.first} ${it.second.descriptionId} x${it.second.count}")
        }
        processNewItems(a)
    }

    fun tick() {
        if (ticksToDrop > 0) {
            ticksToDrop--
            if (ticksToDrop == 0) restoreState()
            return
        }

        if (!Config.enabled) return

        scan()
        step()
    }

    fun scan() {
        if (itemStackToDrop.isEmpty()) return
        itemStackToDrop.forEach { toDrop ->
            val steps = scanAndGetSteps(toDrop)
            if (steps.isEmpty()) return@forEach
            steps.forEach(stepsToDo::add)
        }
        itemStackToDrop.clear()
    }

    fun step() {
        if (stepsToDo.isEmpty()) return
        stepsToDo.forEach { step ->
            var containerId = 0
            val slotId =
                if (MC.screen is AbstractContainerScreen<*>) {
                    val screen = MC.screen as AbstractContainerScreen<*>
                    val slot =
                        screen.menu.slots.withIndex().firstOrNull {
                            it.value.container == MC.player?.inventory && it.value.slotIndex == step.inventoryIndex
                        }
                    if (slot != null) containerId = screen.menu.containerId
                    slot?.index ?: if (step.inventoryIndex < 9) step.inventoryIndex + 36 else step.inventoryIndex
                } else if (step.inventoryIndex < 9) {
                    step.inventoryIndex + 36
                } else {
                    step.inventoryIndex
                }
            when (step.action) {
                Action.DROP_STACK -> {
                    MC.gameMode?.handleInventoryMouseClick(containerId, slotId, 1, ClickType.THROW, MC.player!!)
                }
                Action.DROP_SLOT -> {
                    MC.gameMode?.handleInventoryMouseClick(containerId, slotId, 0, ClickType.THROW, MC.player!!)
                }
                Action.DROP_HAND -> {
                    MC.gameMode?.handleInventoryMouseClick(containerId, -999, 0, ClickType.PICKUP, MC.player!!)
                }
                Action.TAKE_HALF -> {
                    MC.gameMode?.handleInventoryMouseClick(containerId, slotId, 1, ClickType.PICKUP, MC.player!!)
                }
                Action.PLACE_INTO_SLOT -> {
                    MC.gameMode?.handleInventoryMouseClick(containerId, slotId, 0, ClickType.PICKUP, MC.player!!)
                }
            }
            println("Drop Action:${step.action.name} container:$containerId slot:$slotId")
        }
        stepsToDo.clear()
    }

    fun scanAndGetSteps(target: ItemStackToDrop): List<Step> {
        val result = mutableListOf<Step>()
        if (MC.player?.inventory == null) return result

        MC.player?.inventory?.let { it.items[target.inventoryIndex] }?.let {
            if (it.count - target.count <= 0) {
                Step(target.inventoryIndex, Action.DROP_STACK).also(result::add)
            } else {
                MC.player
                    ?.inventory
                    ?.let { it1 ->
                        it1.items[target.inventoryIndex]
                    }?.let { it1 ->
                        DropAlgorithm
                            .solve(
                                it1.count,
                                target.count,
                            )
                    }?.operations
                    ?.forEach { operation ->
                        Step(target.inventoryIndex, operation.action).also(result::add)
                    }
            }
        }

        return result
    }
}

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

                // 计算需要丢弃的数量，考虑最小保留数量
                val dropCount = calculateDropCount(stack, inventoryIndex)

                if (dropCount > 0) {
                    ItemStackToDrop(
                        resourceLocation = itemId,
                        forgeTag = null,
                        count = dropCount,
                        tagHash = stack.tag.hashCode(),
                        inventoryIndex,
                    ).also(itemStackToDrop::add)

                    println("Will drop $dropCount items, keeping ${stack.count - dropCount} for minimum retention")
                } else {
                    println("Item ${stack.descriptionId} meets minimum retention requirement, not dropping")
                }
            }
        }
    }

    /**
     * 计算需要丢弃的物品数量，考虑最小保留数量和背包中的总数量
     */
    private fun calculateDropCount(
        newStack: ItemStack,
        slotIndex: Int,
    ): Int {
        val player = MC.player ?: return 0
        val inventory = player.inventory

        // 获取配置项
        val configItem = Config.getItemConfig(newStack) ?: return 0
        val minKeepAmount = configItem.leastAmount

        // 计算背包中该物品的总数量
        val totalCount = getTotalItemCount(newStack, inventory.items)

        // 如果总数量小于等于最小保留数量，则不丢弃
        if (totalCount <= minKeepAmount) {
            return 0
        }

        // 计算需要丢弃的数量
        val shouldDrop = totalCount - minKeepAmount

        // 确保不会丢弃超过当前槽位的物品数量
        val currentSlotStack = inventory.items[slotIndex]
        val maxDropFromSlot =
            if (isSameConfiguredItem(newStack, currentSlotStack, configItem)) {
                currentSlotStack.count
            } else {
                0
            }

        return minOf(shouldDrop, maxDropFromSlot, newStack.count)
    }

    /**
     * 获取背包中指定物品的总数量
     */
    private fun getTotalItemCount(
        targetStack: ItemStack,
        inventoryItems: List<ItemStack>,
    ): Int {
        val configItem = Config.getItemConfig(targetStack) ?: return 0

        return inventoryItems.sumOf { stack ->
            if (isSameConfiguredItem(targetStack, stack, configItem)) {
                stack.count
            } else {
                0
            }
        }
    }

    /**
     * 根据配置的匹配模式判断两个物品是否相同
     */
    private fun isSameConfiguredItem(
        targetStack: ItemStack,
        compareStack: ItemStack,
        configItem: ench.autodropx.forge.feature.config.ConfigContainerMenu.ConfigItem,
    ): Boolean {
        if (compareStack.isEmpty) return false

        return when (configItem.matchMode) {
            ench.autodropx.forge.feature.config.ConfigContainerMenu.ConfigItem.MatchMode.ID -> {
                // 只匹配物品ID
                targetStack.item == compareStack.item
            }
            ench.autodropx.forge.feature.config.ConfigContainerMenu.ConfigItem.MatchMode.ID_NBT -> {
                // 匹配物品ID和NBT
                ItemStack.isSameItemSameTags(targetStack, compareStack)
            }
            ench.autodropx.forge.feature.config.ConfigContainerMenu.ConfigItem.MatchMode.ITEM_TAG -> {
                // 匹配物品标签
                val targetTag = configItem.getCurrentTag() ?: return false
                val compareTags =
                    compareStack.item
                        .builtInRegistryHolder()
                        .tags()
                        .map { it.location().toString() }
                        .toList()
                compareTags.contains(targetTag)
            }
        }
    }

    fun restoreState() {
        val items = MC.player?.inventory?.items ?: return
        val newItems = DiffScanner.getNewItems(items)
        newItems.forEach {
            println("Adding item ${it.first} ${it.second.descriptionId} x${it.second.count}")
        }
        processNewItems(newItems)
    }

    fun tick() {
        if (ticksToDrop > 0) {
            ticksToDrop--
            if (ticksToDrop == 0) restoreState()
            return
        }

        if (!Config.enabled) return

        // 定期检查背包状态，处理超出最小保留数量的物品
        periodicInventoryCheck()

        scan()
        step()
    }

    /**
     * 定期检查背包中的物品是否超出最小保留数量
     */
    private fun periodicInventoryCheck() {
        val player = MC.player ?: return
        val inventory = player.inventory

        // 每20tick检查一次（1秒）
        if (player.tickCount % 20 != 0) return

        val configuredItems = ConfigManager.getConfiguredItems()

        for (configItem in configuredItems) {
            if (configItem.item.isEmpty) continue

            // 计算该配置物品在背包中的总数量
            val totalCount = getTotalItemCount(configItem.item, inventory.items)

            // 如果超出最小保留数量，标记需要丢弃的物品
            if (totalCount > configItem.leastAmount) {
                val excessCount = totalCount - configItem.leastAmount
                markExcessItemsForDrop(configItem, excessCount, inventory.items)
            }
        }
    }

    /**
     * 标记超出数量的物品准备丢弃
     */
    private fun markExcessItemsForDrop(
        configItem: ench.autodropx.forge.feature.config.ConfigContainerMenu.ConfigItem,
        excessCount: Int,
        inventoryItems: List<ItemStack>,
    ) {
        var remainingToDrop = excessCount

        // 从背包末尾开始丢弃（优先丢弃非快捷栏的物品）
        for (i in inventoryItems.indices.reversed()) {
            if (remainingToDrop <= 0) break

            val stack = inventoryItems[i]
            if (isSameConfiguredItem(configItem.item, stack, configItem)) {
                val dropFromThisSlot = minOf(remainingToDrop, stack.count)

                if (dropFromThisSlot > 0) {
                    val itemId = ForgeRegistries.ITEMS.getKey(stack.item)

                    ItemStackToDrop(
                        resourceLocation = itemId,
                        forgeTag = null,
                        count = dropFromThisSlot,
                        tagHash = stack.tag.hashCode(),
                        inventoryIndex = i,
                    ).also(itemStackToDrop::add)

                    remainingToDrop -= dropFromThisSlot

                    println("Marked $dropFromThisSlot items at slot $i for dropping (excess)")
                }
            }
        }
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

        MC.player?.inventory?.let { it.items[target.inventoryIndex] }?.let { currentStack ->
            // 验证当前槽位的物品是否与目标匹配
            val itemId = ForgeRegistries.ITEMS.getKey(currentStack.item)
            if (itemId != target.resourceLocation) {
                println("Item mismatch at slot ${target.inventoryIndex}: expected ${target.resourceLocation}, found $itemId")
                return result
            }

            // 如果目标丢弃数量大于等于当前槽位数量，直接丢弃整个堆叠
            if (target.count >= currentStack.count) {
                Step(target.inventoryIndex, Action.DROP_STACK).also(result::add)
            } else {
                // 使用算法计算如何丢弃指定数量
                DropAlgorithm
                    .solve(currentStack.count, target.count)
                    ?.operations
                    ?.forEach { operation ->
                        Step(target.inventoryIndex, operation.action).also(result::add)
                    }
            }
        }

        return result
    }
}

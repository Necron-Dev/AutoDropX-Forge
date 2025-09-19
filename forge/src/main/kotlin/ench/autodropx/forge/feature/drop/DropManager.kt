package ench.autodropx.forge.feature.drop

import ench.autodropx.forge.AutoDropXForge
import ench.autodropx.forge.AutoDropXForge.MC
import ench.autodropx.forge.Config
import ench.autodropx.forge.feature.config.ConfigManager
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import ench.autodropx.forge.feature.config.ConfigContainerScreen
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
        val player = MC.player ?: return
        val inventory = player.inventory
        if (items.isEmpty()) return

        // 按配置项分组
        val grouped =
            mutableMapOf<
                ench.autodropx.forge.feature.config.ConfigContainerMenu.ConfigItem,
                MutableList<Pair<Int, ItemStack>>,
            >()

        items.forEach { (inventoryIndex, diffStack) ->
            val cfg = Config.getItemConfig(diffStack) ?: return@forEach
            grouped.getOrPut(cfg) { mutableListOf() }.add(inventoryIndex to diffStack)
        }

        // 每组单独处理
        for ((cfg, diffs) in grouped) {
            if (diffs.isEmpty()) continue

            // 优先从背包末尾丢
            diffs.sortByDescending { it.first }

            // 背包里该物品总数
            var currentTotal = getTotalItemCount(diffs[0].second, inventory.items)
            val mustKeep = cfg.leastAmount
            var remainingShouldDrop = (currentTotal - mustKeep).coerceAtLeast(0)

            if (remainingShouldDrop <= 0) continue

            for ((inventoryIndex, diffStack) in diffs) {
                if (remainingShouldDrop <= 0) break

                val currentSlotStack = inventory.items.getOrNull(inventoryIndex) ?: continue
                if (!isSameConfiguredItem(diffStack, currentSlotStack, cfg)) continue

                val maxDropFromSlot = currentSlotStack.count
                val maxAllowed = minOf(remainingShouldDrop, maxDropFromSlot, diffStack.count)

                val allowedByKeep = (currentTotal - mustKeep).coerceAtLeast(0)
                val dropFromThis = minOf(maxAllowed, allowedByKeep)

                if (dropFromThis <= 0) continue

                val itemId = ForgeRegistries.ITEMS.getKey(currentSlotStack.item)
                ItemStackToDrop(
                    resourceLocation = itemId,
                    forgeTag = null,
                    count = dropFromThis,
                    tagHash = currentSlotStack.tag.hashCode(),
                    inventoryIndex = inventoryIndex,
                ).also(itemStackToDrop::add)

                remainingShouldDrop -= dropFromThis
                currentTotal -= dropFromThis

                AutoDropXForge.logger.debug(
                    "Marked to drop {} of {} at slot {} (remaining={}, total={})",
                    dropFromThis,
                    currentSlotStack.descriptionId,
                    inventoryIndex,
                    remainingShouldDrop,
                    currentTotal,
                )
            }
        }
    }

    /**
     * 计算需要丢弃的物品数量，**仅基于本次新捡起的 stack**（调用者传入的 stack 是 diff（只包含新捡起数量））。
     * 结果保证：
     *  - 不会丢超过新捡起的数量（<= newStack.count）
     *  - 不会让总数低于 minKeepAmount（这里通过 shouldDrop 的计算保证）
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

        // 计算背包中该物品的总数量（注意：inventory 已经是“拿之后”的状态，newStack 为“本次新增数量”）
        val totalCount = getTotalItemCount(newStack, inventory.items)

        // 如果总数量小于等于最小保留数量，则不丢弃
        if (totalCount <= minKeepAmount) {
            return 0
        }

        // 计算理论上可丢弃的数量（总量 - 最小保留）
        val shouldDrop = totalCount - minKeepAmount

        // 确保不会丢弃超过当前槽位的物品数量（当前槽位为 inventory.items[slotIndex]）
        val currentSlotStack = inventory.items[slotIndex]
        val maxDropFromSlot =
            if (isSameConfiguredItem(newStack, currentSlotStack, configItem)) {
                currentSlotStack.count
            } else {
                0
            }

        // 关键：只丢本次新增的数量（newStack.count），并且不要超过 shouldDrop 与当前槽可丢数量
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
            AutoDropXForge.logger.debug("New diff {} {} x{}", it.first, it.second.descriptionId, it.second.count)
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

        // 注意：已移除周期性全背包扫描（periodicInventoryCheck）调用。
        // 这样避免“从箱子拿东西后，后续周期性扫描把老物品也当作丢弃来源”——
        // 现在只在真正的捡起事件（processNewItems / restoreState）中决定是否丢弃，且仅丢该次新增数量。
        // 如果你仍然需要周期性扫描（例如手动触发把多余物品清理到最小保留），可以在配置中增加开关并恢复调用。
        // periodicInventoryCheck()

        scan()
        step()
    }

    /**
     * 定期检查背包中的物品是否超出最小保留数量
     *
     * 注意：保留此函数以便将来按需恢复为可选行为，但目前 tick() 不再自动调用它，
     * 以免把“容器取出”的物品误判为可丢弃来源。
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

            AutoDropXForge.logger.debug("Marked {} items at slot {} for dropping (excess)", dropFromThisSlot, i)
                }
            }
        }
    }

    fun scan() {
        if (itemStackToDrop.isEmpty()) return
        itemStackToDrop.forEach { toDrop ->
            val steps = simpleScanAndGetSteps(toDrop)
            if (steps.isEmpty()) return@forEach
            steps.forEach(stepsToDo::add)
        }
        itemStackToDrop.clear()
    }

    fun step() {
        if (stepsToDo.isEmpty()) return

        // 打开配置界面时，禁止执行自动丢弃步骤（该界面槽位不可交互）
        if (MC.screen is ConfigContainerScreen) return

        // 在容器界面且手上（鼠标）拿着物品时，暂不执行任何自动丢弃步骤
        // 以避免使用 Q 丢弃导致误操作。
        if (MC.screen is AbstractContainerScreen<*>) {
            val carried = MC.player?.containerMenu?.carried
            if (carried != null && !carried.isEmpty) return
        }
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
            AutoDropXForge.logger.debug("Drop Action:{} container:{} slot:{}", step.action.name, containerId, slotId)
        }
        stepsToDo.clear()
    }

    private fun simpleScanAndGetSteps(target: ItemStackToDrop): List<Step> {
        val result = mutableListOf<Step>()
        val playerInventory = MC.player?.inventory ?: return result

        val currentStack = playerInventory.items.getOrNull(target.inventoryIndex) ?: return result

        val itemId = ForgeRegistries.ITEMS.getKey(currentStack.item)
        if (itemId != target.resourceLocation) {
            AutoDropXForge.logger.debug(
                "Item mismatch at slot {}: expected {}, found {}",
                target.inventoryIndex,
                target.resourceLocation,
                itemId,
            )
            return result
        }

        if (target.count >= currentStack.count) {
            result.add(Step(target.inventoryIndex, Action.DROP_STACK))
        } else {
            repeat(target.count) {
                result.add(Step(target.inventoryIndex, Action.DROP_SLOT))
            }
        }

        return result
    }

    fun scanAndGetSteps(target: ItemStackToDrop): List<Step> {
        val result = mutableListOf<Step>()
        val playerInventory = MC.player?.inventory ?: return result

        // 获取当前槽位的物品
        val currentStack = playerInventory.items.getOrNull(target.inventoryIndex) ?: return result

        // 验证当前槽位的物品是否与目标匹配
        val itemId = ForgeRegistries.ITEMS.getKey(currentStack.item)
        if (itemId != target.resourceLocation) {
            AutoDropXForge.logger.debug(
                "Item mismatch at slot {}: expected {}, found {}",
                target.inventoryIndex,
                target.resourceLocation,
                itemId,
            )
            return result
        }

        // 获取最小保留数量
        val minKeep = Config.getItemConfig(currentStack)?.leastAmount ?: 0

        if (target.count >= currentStack.count) {
            // 丢弃整个堆
            Step(target.inventoryIndex, Action.DROP_STACK).also(result::add)
        } else {
            // 使用算法计算如何丢弃指定数量，同时保证槽位 ≥ minKeep
            DropAlgorithm
                .solve(
                    total = currentStack.count,
                    drop = target.count,
                    minKeep = minKeep,
                )?.operations
                ?.forEach { operation ->
                    Step(target.inventoryIndex, operation.action).also(result::add)
                }
        }

        return result
    }
}

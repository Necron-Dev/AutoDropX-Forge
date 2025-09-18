package ench.autodropx.forge.feature.drop

import net.minecraft.core.NonNullList
import net.minecraft.world.item.ItemStack

object DiffScanner {
    var lastSnapshot: List<ItemStack>? = null

    fun takeSnapshot(items: NonNullList<ItemStack>): List<ItemStack> =
        buildList {
            items.forEach { it.copy().also(::add) }
        }

    fun getDiff(
        before: List<ItemStack>,
        after: List<ItemStack>,
    ): List<Pair<Int, ItemStack>> {
        if (before.size != after.size) return emptyList()
        val newItems = mutableListOf<Pair<Int, ItemStack>>()

        for (i in before.indices) {
            val beforeItem = before[i]
            val afterItem = after[i]

            // 如果物品类型相同但数量增加了，说明有新物品
            if (beforeItem.item == afterItem.item &&
                beforeItem.count < afterItem.count
            ) {
                // 创建一个代表新增物品的ItemStack
                val diffCount = afterItem.count - beforeItem.count
                val newItemStack = afterItem.copy()
                newItemStack.count = diffCount
                newItems.add(i to newItemStack)
            } else if (beforeItem.isEmpty && !afterItem.isEmpty) {
                // 如果原来是空槽，现在有物品了
                newItems.add(i to afterItem.copy())
            }
        }

        return newItems
    }

    fun saveState(items: NonNullList<ItemStack>) {
        lastSnapshot = takeSnapshot(items)
    }

    fun getNewItems(items: NonNullList<ItemStack>): List<Pair<Int, ItemStack>> {
        if (lastSnapshot == null) return emptyList()
        val newItems = getDiff(lastSnapshot!!, takeSnapshot(items))
        lastSnapshot = null
        return newItems
    }
}

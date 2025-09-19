package ench.autodropx.forge.feature.config

import ench.autodropx.forge.AutoDropXForge.MC
import ench.autodropx.forge.Config
import mezz.jei.api.constants.VanillaTypes
import mezz.jei.api.ingredients.ITypedIngredient
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.inventory.ClickType
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import org.lwjgl.glfw.GLFW
import java.awt.Color

class ConfigContainerScreen(
    container: ConfigContainerMenu,
    playerInventory: Inventory,
    title: Component,
) : AbstractContainerScreen<ConfigContainerMenu>(container, playerInventory, title) {
    private var jeiHandler: JEIGhostHandler? = null

    private val containerBackground = ResourceLocation.tryParse("textures/gui/container/generic_54.png")

    private data class ConfigSlotInfo(
        val x: Int,
        val y: Int,
        val index: Int,
    )

    private val configSlotInfos = mutableListOf<ConfigSlotInfo>()
    private var selectedSlotIndex = -1

    // Profile buttons
    private var btnPrev: Button? = null
    private var btnNext: Button? = null
    private var btnNew: Button? = null
    private var btnDel: Button? = null
    private var btnRen: Button? = null
    private var btnRenOk: Button? = null
    private var btnRenCancel: Button? = null
    private var renameField: EditBox? = null
    private var renaming: Boolean = false

    init {
        imageHeight = 222
        inventoryLabelY = imageHeight - 94

        for (row in 0 until 6) {
            for (col in 0 until 9) {
                val x = 8 + col * 18
                val y = 18 + row * 18
                val index = col + row * 9
                configSlotInfos.add(ConfigSlotInfo(x, y, index))
            }
        }

        initJEIIntegration()
    }

    override fun init() {
        super.init()
        rebuildHeaderWidgets()
    }

    private fun rebuildHeaderWidgets() {
        // clear old widgets
        listOf(btnPrev, btnNext, btnNew, btnDel, btnRen, btnRenOk, btnRenCancel, renameField).forEach { w ->
            if (w != null) removeWidget(w)
        }
        btnPrev = null
        btnNext = null
        btnNew = null
        btnDel = null
        btnRen = null
        btnRenOk = null
        btnRenCancel = null
        renameField =
            null

        val y = topPos - 14
        val xStart = leftPos + 1

        // Previous profile
        btnPrev =
            addRenderableWidget(
                Button
                    .builder(Component.literal("<")) {
                        Config.saveCurrentConfig(menu)
                        if (ConfigManager.switchToPrevProfile()) {
                            renaming = false
                            menu.setConfigItems(ConfigManager.loadConfig())
                            rebuildHeaderWidgets()
                        }
                    }.pos(xStart, y)
                    .size(18, 12)
                    .build(),
            )

        // Next profile
        btnNext =
            addRenderableWidget(
                Button
                    .builder(Component.literal(">")) {
                        Config.saveCurrentConfig(menu)
                        if (ConfigManager.switchToNextProfile()) {
                            renaming = false
                            menu.setConfigItems(ConfigManager.loadConfig())
                            rebuildHeaderWidgets()
                        }
                    }.pos(xStart + 20, y)
                    .size(18, 12)
                    .build(),
            )

        // New profile (clone current)
        btnNew =
            addRenderableWidget(
                Button
                    .builder(Component.literal("New")) {
                        Config.saveCurrentConfig(menu)
                        ConfigManager.createProfile(copyCurrent = true)
                        menu.setConfigItems(ConfigManager.loadConfig())
                        renaming = false
                        rebuildHeaderWidgets()
                    }.pos(xStart + 42, y)
                    .size(34, 12)
                    .build(),
            )

        // Delete current profile (keeps at least 1)
        btnDel =
            addRenderableWidget(
                Button
                    .builder(Component.literal("Del")) {
                        if (ConfigManager.deleteCurrentProfile()) {
                            menu.setConfigItems(ConfigManager.loadConfig())
                            renaming = false
                            rebuildHeaderWidgets()
                        }
                    }.pos(xStart + 78, y)
                    .size(30, 12)
                    .build(),
            )

        // Rename toggle
        btnRen =
            addRenderableWidget(
                Button
                    .builder(Component.literal("Rename")) {
                        renaming = !renaming
                        rebuildHeaderWidgets()
                    }.pos(xStart + 112, y)
                    .size(50, 12)
                    .build(),
            )

        if (renaming) {
            val fieldX = xStart + 168
            renameField = EditBox(font, fieldX, y, 80, 12, Component.literal("Profile Name"))
            renameField!!.value = ConfigManager.getCurrentProfileName()
            addRenderableWidget(renameField!!)

            btnRenOk =
                addRenderableWidget(
                    Button
                        .builder(Component.literal("OK")) {
                            val newName = renameField!!.value
                            if (newName.isNotBlank()) {
                                Config.saveCurrentConfig(menu)
                                if (ConfigManager.renameCurrentProfile(newName)) {
                                    menu.setConfigItems(ConfigManager.loadConfig())
                                    renaming = false
                                    rebuildHeaderWidgets()
                                } else {
                                    // failed: maybe play a sound or keep editing
                                    minecraft?.player?.playSound(SoundEvents.VILLAGER_NO, 0.6f, 1.0f)
                                }
                            }
                        }.pos(fieldX + 84, y)
                        .size(24, 12)
                        .build(),
                )

            btnRenCancel =
                addRenderableWidget(
                    Button
                        .builder(Component.literal("X")) {
                            renaming = false
                            rebuildHeaderWidgets()
                        }.pos(fieldX + 110, y)
                        .size(18, 12)
                        .build(),
                )
        }
    }

    private fun initJEIIntegration() {
        try {
            Class.forName("mezz.jei.api.gui.handlers.IGhostIngredientHandler")
            jeiHandler = JEIGhostHandler()
        } catch (_: ClassNotFoundException) {
        }
    }

    override fun renderBg(
        guiGraphics: GuiGraphics,
        partialTick: Float,
        mouseX: Int,
        mouseY: Int,
    ) {
        val i = (this.width - this.imageWidth) / 2
        val j = (this.height - this.imageHeight) / 2
        guiGraphics.blit(containerBackground!!, i, j - 1, 0f, 0f, imageWidth, imageHeight, 256, 256)
    }

    override fun renderLabels(
        guiGraphics: GuiGraphics,
        mouseX: Int,
        mouseY: Int,
    ) {
        guiGraphics.drawString(font, title, 8, 6, 4210752, false)
        guiGraphics.drawString(font, playerInventoryTitle, 8, imageHeight - 96 + 2, 4210752, false)

        // Profile name display inside container label area (non-overlapping)
        val profileText = Component.literal("Profile: ${ConfigManager.getCurrentProfileName()}")
        guiGraphics.drawString(font, profileText, 2, -23, 0xFFFFFF, true)
    }

    @Suppress("WRONG_NULLABILITY_FOR_JAVA_OVERRIDE")
    override fun slotClicked(
        slot: Slot?,
        slotId: Int,
        button: Int,
        clickType: ClickType,
    ) {
        if (slotId >= 0 && slotId < menu.slots.size) {
            val slot = menu.slots[slotId]
            if (slot is ConfigContainerMenu.PlayerInventorySlot && clickType == ClickType.PICKUP) {
                val stackInSlot = slot.item
                if (!stackInSlot.isEmpty && menu.carried.isEmpty) {
                    val copy = stackInSlot.copy()
                    copy.count = 1
                    menu.carried = copy
                    return
                }
            }
        }
    }

    override fun mouseClicked(
        mouseX: Double,
        mouseY: Double,
        button: Int,
    ): Boolean {
        val configSlotIndex = getConfigSlotAt(mouseX, mouseY)
        if (configSlotIndex >= 0) {
            handleConfigSlotClick(configSlotIndex, button)
            return true
        }

        if (button == 0 && !menu.carried.isEmpty) {
            menu.carried = ItemStack.EMPTY
            return true
        }

        return super.mouseClicked(mouseX, mouseY, button)
    }

    override fun mouseScrolled(
        mouseX: Double,
        mouseY: Double,
        deltaY: Double,
    ): Boolean {
        val configSlotIndex = getConfigSlotAt(mouseX, mouseY)
        if (configSlotIndex >= 0) {
            val configItem = menu.getConfigItem(configSlotIndex)
            if (!configItem.item.isEmpty) {
                val isShiftPressed = isShiftPressed()
                val isCtrlPressed = isCtrlPressed()

                val stepSize =
                    when {
                        isCtrlPressed -> 64
                        isShiftPressed -> 8
                        else -> 1
                    }

                val currentAmount = configItem.leastAmount
                val newAmount =
                    if (deltaY > 0) {
                        currentAmount + stepSize
                    } else {
                        (currentAmount - stepSize).coerceAtLeast(0)
                    }

                menu.setConfigItemAmount(configSlotIndex, newAmount.coerceAtMost(999))

                // 播放点击声音
                minecraft?.player?.playSound(
                    SoundEvents.UI_BUTTON_CLICK.get(),
                    1.0f,
                    1.0f,
                )

                return true
            }
        }

        return super.mouseScrolled(mouseX, mouseY, deltaY)
    }

    private fun isShiftPressed(): Boolean = GLFW.glfwGetKey(minecraft!!.window.window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS

    private fun isCtrlPressed(): Boolean = GLFW.glfwGetKey(minecraft!!.window.window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS

    override fun keyPressed(
        keyCode: Int,
        scanCode: Int,
        modifiers: Int,
    ): Boolean {
        // ESC键关闭配置界面
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) { // ESC key
            minecraft?.player?.closeContainer()
            return true
        }

        // E键切换启用状态
        val mouseX = MC.mouseHandler.xpos() * MC.window.guiScaledWidth / MC.window.width
        val mouseY = MC.mouseHandler.ypos() * MC.window.guiScaledHeight / MC.window.height
        val configSlotIndex = getConfigSlotAt(mouseX, mouseY)
        if (configSlotIndex >= 0 && keyCode == GLFW.GLFW_KEY_F) { // E key
            val configItem = menu.getConfigItem(configSlotIndex)
            if (!configItem.item.isEmpty) {
                menu.setConfigItemEnabled(configSlotIndex, !configItem.enabled)

                // 播放点击声音
                minecraft?.player?.playSound(
                    SoundEvents.UI_BUTTON_CLICK.get(),
                    1.0f,
                    1.0f,
                )
                return true
            }
        }

        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    private fun getConfigSlotAt(
        mouseX: Double,
        mouseY: Double,
    ): Int {
        val relativeX = mouseX - leftPos
        val relativeY = mouseY - topPos

        configSlotInfos.forEach { slotInfo ->
            if (relativeX >= slotInfo.x - 1 && relativeX < slotInfo.x + 17 &&
                relativeY >= slotInfo.y - 1 && relativeY < slotInfo.y + 17
            ) {
                return slotInfo.index
            }
        }
        return -1
    }

    private fun handleConfigSlotClick(
        slotIndex: Int,
        button: Int,
    ) {
        val carriedStack = menu.carried
        val configItem = menu.getConfigItem(slotIndex)

        when (button) {
            0 -> { // 左键
                selectedSlotIndex = slotIndex
                if (carriedStack.isEmpty) {
                    if (!configItem.item.isEmpty) {
                        menu.carried = configItem.item.copy()
                        menu.clearConfigItem(slotIndex)
                        selectedSlotIndex = -1
                    }
                } else {
                    // 放下手上的物品到配置槽位
                    menu.setConfigItem(slotIndex, carriedStack)
                    menu.carried = ItemStack.EMPTY

                    // 播放点击声音
                    minecraft?.player?.playSound(
                        SoundEvents.UI_BUTTON_CLICK.get(),
                        1.0f,
                        1.0f,
                    )
                }
            }
            1 -> { // 右键 - 切换匹配模式或标签
                if (!configItem.item.isEmpty) {
                    selectedSlotIndex = slotIndex

                    when (configItem.matchMode) {
                        ConfigContainerMenu.ConfigItem.MatchMode.ID -> {
                            menu.setConfigItemMode(slotIndex, ConfigContainerMenu.ConfigItem.MatchMode.ID_NBT)
                        }
                        ConfigContainerMenu.ConfigItem.MatchMode.ID_NBT -> {
                            // 从ID_NBT切换到ITEM_TAG时，如果有标签就选择第一个标签
                            val availableTags = configItem.getAvailableTags()
                            if (availableTags.isNotEmpty()) {
                                menu.setConfigItemMode(slotIndex, ConfigContainerMenu.ConfigItem.MatchMode.ITEM_TAG)
                                menu.setConfigItemTag(slotIndex, availableTags.first())
                            } else {
                                menu.setConfigItemMode(slotIndex, ConfigContainerMenu.ConfigItem.MatchMode.ID)
                            }
                        }
                        ConfigContainerMenu.ConfigItem.MatchMode.ITEM_TAG -> {
                            // 在标签模式中循环切换标签，或回到ID模式
                            val availableTags = configItem.getAvailableTags()
                            if (availableTags.isEmpty()) {
                                menu.setConfigItemMode(slotIndex, ConfigContainerMenu.ConfigItem.MatchMode.ID)
                            } else {
                                val currentTag = configItem.getCurrentTag()
                                val currentIndex = availableTags.indexOf(currentTag)
                                val nextIndex = currentIndex + 1

                                if (nextIndex >= availableTags.size) {
                                    // 回到ID模式
                                    menu.setConfigItemMode(slotIndex, ConfigContainerMenu.ConfigItem.MatchMode.ID)
                                } else {
                                    // 切换到下一个标签
                                    menu.setConfigItemTag(slotIndex, availableTags[nextIndex])
                                }
                            }
                        }
                    }

                    // 播放点击声音
                    minecraft?.player?.playSound(
                        SoundEvents.UI_BUTTON_CLICK.get(),
                        1.0f,
                        1.0f,
                    )
                }
            }
            2 -> { // 中键删除
                if (!configItem.item.isEmpty) {
                    menu.clearConfigItem(slotIndex)
                    selectedSlotIndex = -1

                    // 播放点击声音
                    minecraft?.player?.playSound(
                        SoundEvents.UI_BUTTON_CLICK.get(),
                        1.0f,
                        1.0f,
                    )
                }
            }
        }
    }

    override fun render(
        guiGraphics: GuiGraphics,
        mouseX: Int,
        mouseY: Int,
        partialTick: Float,
    ) {
        renderBackground(guiGraphics)
        // header background bar inside title area
        val headerY = topPos + 1
        val headerX1 = leftPos + 4
        val headerX2 = leftPos + imageWidth - 4
        guiGraphics.fill(headerX1, headerY, headerX2, headerY + 14, 0x66000000)
        super.render(guiGraphics, mouseX, mouseY, partialTick)

        val configSlotIndex = getConfigSlotAt(mouseX.toDouble(), mouseY.toDouble())

        // 渲染配置槽位
        configSlotInfos.forEach { slotInfo ->
            val item = menu.getConfigItem(slotInfo.index)
            val slotX = leftPos + slotInfo.x
            val slotY = topPos + slotInfo.y - 1

            if (!item.item.isEmpty) {
                val alpha = if (item.enabled) 255 else 128

                // 创建显示用的物品堆，数量设为最小保留数量
                val displayStack = item.item.copy()
                displayStack.count = if (item.leastAmount > 0) item.leastAmount else 1

                guiGraphics.renderItem(displayStack, slotX, slotY)

                if (item.leastAmount > 0) {
                    // 强制显示数量，即使是1也要显示
                    val countText = item.leastAmount.toString()
                    val textRenderer = font
                    val textWidth = textRenderer.width(countText)
                    val textX = slotX + 17 - textWidth
                    val textY = slotY + 9

                    // 绘制数量文本的阴影
                    guiGraphics.drawString(textRenderer, countText, textX + 1, textY + 1, 0x000000, false)
                    // 绘制数量文本
                    guiGraphics.drawString(textRenderer, countText, textX, textY, 0xFFFFFF, false)
                } else {
                    // 如果最小数量为0，使用原版的装饰渲染（不会显示数量1）
                    guiGraphics.renderItemDecorations(font, displayStack, slotX, slotY)
                }

                // 显示匹配模式指示器
                val modeColor =
                    when (item.matchMode) {
                        ConfigContainerMenu.ConfigItem.MatchMode.ID -> Color.GREEN.rgb
                        ConfigContainerMenu.ConfigItem.MatchMode.ID_NBT -> Color.MAGENTA.rgb
                        ConfigContainerMenu.ConfigItem.MatchMode.ITEM_TAG -> Color.ORANGE.rgb
                    }

                // 在槽位右上角画一个小方块表示模式
                guiGraphics.fill(slotX + 13, slotY + 1, slotX + 15, slotY + 3, modeColor)

                // 在槽位左上角画一个小方块表示启用状态
                val enabledColor = if (item.enabled) Color.GREEN.rgb else Color.RED.rgb
                guiGraphics.fill(slotX + 1, slotY + 1, slotX + 3, slotY + 3, enabledColor)
            }

            // 高亮选中的槽位
            if (slotInfo.index == selectedSlotIndex) {
                guiGraphics.fill(slotX - 1, slotY - 1, slotX + 17, slotY + 17, 0xFFFFFF)
            }
        }

        // 显示tooltip
        if (configSlotIndex >= 0) {
            val item = menu.getConfigItem(configSlotIndex)
            if (!item.item.isEmpty) {
                val tooltipLines = mutableListOf<Component>()

                // 物品名称
                tooltipLines.add(item.item.hoverName)
                tooltipLines.add(Component.literal(""))

                // 启用状态
                val statusText = if (item.enabled) "启用" else "禁用"
                val statusColor = if (item.enabled) 0x55FF55 else 0xFF5555
                tooltipLines.add(Component.literal("规则: $statusText").withStyle { it.withColor(statusColor) })
                tooltipLines.add(Component.literal(""))

                // 匹配模式标题
                tooltipLines.add(Component.literal("匹配模式:").withStyle { it.withColor(0xFFFF55) })

                // 获取物品的注册名和标签
                val itemId =
                    net.minecraft.core.registries.BuiltInRegistries.ITEM
                        .getKey(item.item.item)
                        .toString()
                val itemTags = item.getAvailableTags()
                val currentTag = item.getCurrentTag()

                // ID 匹配模式
                val idPrefix = if (item.matchMode == ConfigContainerMenu.ConfigItem.MatchMode.ID) "- [ID 匹配] - " else "- ID 匹配 - "
                tooltipLines.add(
                    Component.literal("$idPrefix$itemId").withStyle {
                        if (item.matchMode ==
                            ConfigContainerMenu.ConfigItem.MatchMode.ID
                        ) {
                            it.withColor(0x55FF55)
                        } else {
                            it.withColor(0xAAAAAA)
                        }
                    },
                )

                // NBT 匹配模式
                val nbtPrefix = if (item.matchMode == ConfigContainerMenu.ConfigItem.MatchMode.ID_NBT) "- [NBT 匹配]" else "- NBT 匹配"
                tooltipLines.add(
                    Component.literal(nbtPrefix).withStyle {
                        if (item.matchMode ==
                            ConfigContainerMenu.ConfigItem.MatchMode.ID_NBT
                        ) {
                            it.withColor(0x55FF55)
                        } else {
                            it.withColor(0xAAAAAA)
                        }
                    },
                )

                // 物品标签匹配模式 - 展开显示所有标签
                if (itemTags.isNotEmpty()) {
                    itemTags.forEach { tag ->
                        val isSelected = (item.matchMode == ConfigContainerMenu.ConfigItem.MatchMode.ITEM_TAG && tag == currentTag)
                        val tagPrefix = if (isSelected) "- [物品标签] - " else "- 物品标签 - "
                        tooltipLines.add(
                            Component.literal("$tagPrefix#$tag").withStyle {
                                if (isSelected) it.withColor(0x55FF55) else it.withColor(0xAAAAAA)
                            },
                        )
                    }
                } else {
                    val tagPrefix = if (item.matchMode == ConfigContainerMenu.ConfigItem.MatchMode.ITEM_TAG) "- [物品标签] - " else "- 物品标签 - "
                    tooltipLines.add(
                        Component.literal("${tagPrefix}无标签").withStyle {
                            if (item.matchMode ==
                                ConfigContainerMenu.ConfigItem.MatchMode.ITEM_TAG
                            ) {
                                it.withColor(0xFF5555)
                            } else {
                                it.withColor(0xAAAAAA)
                            }
                        },
                    )
                }

                tooltipLines.add(Component.literal(""))

                // 最小数量
                tooltipLines.add(Component.literal("最小数量: ${item.leastAmount}").withStyle { it.withColor(0x55FFFF) })

                tooltipLines.add(Component.literal(""))

                // 操作提示
                tooltipLines.add(Component.literal("通过滚轮调整数量").withStyle { it.withColor(0xCCCCCC) })
                tooltipLines.add(Component.literal("按住 [Shift] 步长8").withStyle { it.withColor(0x999999) })
                tooltipLines.add(Component.literal("按住 [Ctrl] 步长64").withStyle { it.withColor(0x999999) })
                tooltipLines.add(Component.literal(""))

                if (item.matchMode == ConfigContainerMenu.ConfigItem.MatchMode.ITEM_TAG && itemTags.size > 1) {
                    tooltipLines.add(Component.literal("右键: 切换标签/模式").withStyle { it.withColor(0x888888) })
                } else {
                    tooltipLines.add(Component.literal("右键: 切换匹配模式").withStyle { it.withColor(0x888888) })
                }
                tooltipLines.add(Component.literal("中键: 删除配置").withStyle { it.withColor(0x888888) })
                tooltipLines.add(Component.literal("[E]键: 切换启用状态").withStyle { it.withColor(0x888888) })

                guiGraphics.renderComponentTooltip(font, tooltipLines, mouseX, mouseY)
                return
            }
        }

        renderTooltip(guiGraphics, mouseX, mouseY)
    }

    inner class JEIGhostHandler {
        fun <I> getTargetsTyped(
            gui: ConfigContainerScreen,
            ingredient: I,
            doStart: Boolean,
        ): List<Any> {
            val targets = mutableListOf<Any>()
            if (ingredient is ITypedIngredient<*> && ingredient.type == VanillaTypes.ITEM_STACK) {
                val itemStack = ingredient.itemStack
                if (itemStack.isEmpty) return emptyList()
                configSlotInfos.forEach { slotInfo ->
                    targets.add(
                        ConfigTarget<I>(
                            leftPos + slotInfo.x,
                            topPos + slotInfo.y - 1,
                            16,
                            16,
                            slotInfo.index,
                            itemStack.get(),
                        ),
                    )
                }
            }

            return targets
        }
    }

    private inner class ConfigTarget<I>(
        private val x: Int,
        private val y: Int,
        private val width: Int,
        private val height: Int,
        private val slotIndex: Int,
        private val targetItem: ItemStack,
    ) {
        fun getArea(): Any =
            try {
                val rectangle2dClass = Class.forName("net.minecraft.client.renderer.Rect2i")
                rectangle2dClass
                    .getConstructor(Int::class.java, Int::class.java, Int::class.java, Int::class.java)
                    .newInstance(x, y, width, height)
            } catch (e: Exception) {
                try {
                    val rectangle2dClass = Class.forName("net.minecraft.client.gui.components.Tooltip\$TooltipRenderType")
                    Any()
                } catch (e2: Exception) {
                    Any()
                }
            }

        fun accept(ingredient: I) {
            if (ingredient is ItemStack) {
                menu.setConfigItem(slotIndex, ingredient)
            }
        }
    }

    fun getJEIHandler(): Any? = jeiHandler
}

@file:JvmMultifileClass()
@file:JvmName("MixinCallback")

package ench.autodropx.forge.feature

import ench.autodropx.forge.AutoDropXForge.MC
import ench.autodropx.forge.Config
import ench.autodropx.forge.feature.drop.DiffScanner
import ench.autodropx.forge.feature.drop.DropManager
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket

fun containerSetSlotPre(packet: ClientboundContainerSetSlotPacket) {
    if (!Config.enabled) return

    if (DropManager.ticksToDrop == 0) {
        val items = MC.player?.inventory?.items ?: return
        DiffScanner.saveState(items)
    }

    DropManager.ticksToDrop = 10
}

fun containerSetSlotPost(packet: ClientboundContainerSetSlotPacket) {
//    if (!Config.enabled) return
//
//    DropManager.ticksToDrop = 4
}

fun takeItemEntityPre(packet: ClientboundTakeItemEntityPacket) {
    if (!Config.enabled) return

    if (packet.playerId != MC.player?.id) return

//    DropManager.ticksToDrop = 4
//    val itemEntity = MC.level?.getEntity(packet.itemId)
//    if (itemEntity !is ItemEntity) return
//    val itemStack = itemEntity.item
//    println("taking item ${itemStack.descriptionId} x${itemStack.count}")
}

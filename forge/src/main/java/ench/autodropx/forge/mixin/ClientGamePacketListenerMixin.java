package ench.autodropx.forge.mixin;

import ench.autodropx.forge.feature.MixinCallback;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public class ClientGamePacketListenerMixin {
    @Inject(method = "handleContainerSetSlot", at = @At("HEAD"))
    public void handleContainerSetSlotPre(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        MixinCallback.containerSetSlotPre(packet);
    }

    @Inject(method = "handleContainerSetSlot", at = @At("RETURN"))
    public void handleContainerSetSlotPost(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        MixinCallback.containerSetSlotPost(packet);
    }

    @Inject(method = "handleTakeItemEntity", at = @At("HEAD"))
    public void handleTakeItemEntityPre(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
        MixinCallback.takeItemEntityPre(packet);
    }
}

package com.suwako.frozeneffect.mixin;

import com.suwako.frozeneffect.Freeze;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class PlayerPacketsMixin {
    @Shadow public ServerPlayer player;
    @Shadow private boolean clientIsFloating;

    @Inject(method = "tick", at = @At("HEAD"))
    private void frozen$allowHover(CallbackInfo ci) {
        if (Freeze.active(player)) clientIsFloating = false;
    }

    // Wait for vanilla's handoff to the server thread. Leave teleport ACKs and chat untouched.
    @Inject(method = {"handleMovePlayer", "handleMoveVehicle", "handlePlayerInput", "handlePlayerCommand",
            "handleInteract", "handleUseItem", "handleUseItemOn", "handlePlayerAction", "handleAnimate"},
            at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"),
            cancellable = true, require = 9)
    private void frozen$actions(CallbackInfo ci) {
        if (Freeze.active(player)) ci.cancel();
    }

    @Inject(method = {"handleSetCarriedItem", "handleContainerClick", "handleSetCreativeModeSlot", "handlePickItem"},
            at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V"),
            cancellable = true, require = 4)
    private void frozen$inventory(CallbackInfo ci) {
        if (Freeze.active(player)) {
            player.connection.send(new ClientboundSetCarriedItemPacket(player.getInventory().selected));
            player.containerMenu.sendAllDataToRemote();
            ci.cancel();
        }
    }
}

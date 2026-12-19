package com.suwako.frozeneffect.mixin;

import com.suwako.frozeneffect.Freeze;
import net.minecraft.client.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class ControlsMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void frozen$keys(CallbackInfo ci) {
        Minecraft mc = (Minecraft)(Object)this;
        if (Freeze.active(mc.player)) {
            var options = mc.options;
            for (KeyMapping key : options.keyHotbarSlots) while (key.consumeClick()) {}
            for (KeyMapping key : new KeyMapping[]{options.keyDrop, options.keyAttack, options.keyUse,
                    options.keyPickItem, options.keySwapOffhand, options.keyInventory}) {
                key.setDown(false);
                while (key.consumeClick()) {}
            }
            if (mc.gameMode != null) mc.gameMode.stopDestroyBlock();
            // Leave the vanilla perspective, chat and command bindings intact.
        }
    }
}

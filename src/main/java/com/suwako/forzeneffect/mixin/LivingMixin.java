package com.suwako.forzeneffect.mixin;

import com.suwako.forzeneffect.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class LivingMixin {
    @ModifyVariable(method = {
            "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            "forceAddEffect"
    }, at = @At("HEAD"), argsOnly = true)
    private MobEffectInstance forzen$protect(MobEffectInstance effect) {
        return Freeze.adjustDuration((LivingEntity)(Object)this, effect);
    }

    @Inject(method = "onEffectAdded", at = @At("RETURN"))
    private void forzen$added(MobEffectInstance effect, Entity source, CallbackInfo ci) {
        if (effect.getEffect() == ForzenEffect.FORZEN.get()) Freeze.start((LivingEntity)(Object)this);
    }

    @Inject(method = "onEffectRemoved", at = @At("RETURN"))
    private void forzen$removed(MobEffectInstance effect, CallbackInfo ci) {
        if (effect.getEffect() == ForzenEffect.FORZEN.get()) Freeze.finish((LivingEntity)(Object)this);
    }
}

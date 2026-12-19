package com.suwako.frozeneffect.mixin;

import com.suwako.frozeneffect.*;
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
    private MobEffectInstance frozen$protect(MobEffectInstance effect) {
        return Freeze.adjustDuration((LivingEntity)(Object)this, effect);
    }

    @Inject(method = "onEffectAdded", at = @At("RETURN"))
    private void frozen$added(MobEffectInstance effect, Entity source, CallbackInfo ci) {
        if (effect.getEffect() == FrozenEffect.FROZEN.get()) Freeze.start((LivingEntity)(Object)this);
    }

    @Inject(method = "onEffectRemoved", at = @At("RETURN"))
    private void frozen$removed(MobEffectInstance effect, CallbackInfo ci) {
        if (effect.getEffect() == FrozenEffect.FROZEN.get()) Freeze.finish((LivingEntity)(Object)this);
    }
}

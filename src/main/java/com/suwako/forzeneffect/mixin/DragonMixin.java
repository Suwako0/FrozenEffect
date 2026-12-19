package com.suwako.forzeneffect.mixin;

import com.suwako.forzeneffect.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({EnderDragon.class, WitherBoss.class})
abstract class DragonMixin {
    @Inject(method = "addEffect", at = @At("HEAD"), cancellable = true)
    private void forzen$boss(MobEffectInstance effect, Entity source, CallbackInfoReturnable<Boolean> cir) {
        if (effect.getEffect() != ForzenEffect.FORZEN.get()) return;
        LivingEntity boss = (LivingEntity)(Object)this;
        if (!boss.hasEffect(ForzenEffect.FORZEN.get())) {
            boss.forceAddEffect(effect, source);
            cir.setReturnValue(boss.hasEffect(ForzenEffect.FORZEN.get()));
        } else cir.setReturnValue(false);
    }
}

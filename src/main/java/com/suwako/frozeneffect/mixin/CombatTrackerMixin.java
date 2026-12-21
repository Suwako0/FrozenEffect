package com.suwako.frozeneffect.mixin;

import com.suwako.frozeneffect.Freeze;
import com.suwako.frozeneffect.FrozenEffect;
import net.minecraft.world.damagesource.CombatTracker;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CombatTracker.class)
abstract class CombatTrackerMixin {
    @Shadow @Final private LivingEntity mob;

    // Both players and mobs record damage after absorption and all Forge damage listeners.
    @Inject(method = "recordDamage", at = @At("RETURN"))
    private void frozen$melee(DamageSource source, float damage, CallbackInfo ci) {
        if (damage <= 0 || mob.level().isClientSide || !(source.getEntity() instanceof LivingEntity attacker)
                || source.getDirectEntity() != attacker) return;
        if (!source.is(DamageTypes.PLAYER_ATTACK) && !source.is(DamageTypes.MOB_ATTACK)
                && !source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)) return;
        int rank = attacker.getMainHandItem().getEnchantmentLevel(FrozenEffect.FROSTBIND.get());
        if (rank > 0) Freeze.apply(mob, 20 * rank, attacker);
    }
}

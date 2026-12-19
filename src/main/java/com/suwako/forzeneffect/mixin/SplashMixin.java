package com.suwako.forzeneffect.mixin;

import com.suwako.forzeneffect.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.projectile.ThrownPotion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ThrownPotion.class)
abstract class SplashMixin {
    @Redirect(method = "onHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;levelEvent(ILnet/minecraft/core/BlockPos;I)V"))
    private void forzen$shatter(Level level, int event, BlockPos pos, int color,
            net.minecraft.world.phys.HitResult hit) {
        var bottle = (ThrownPotion)(Object)this;
        var contents = bottle.getItem().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        for (var effect : contents.getAllEffects()) {
            if (!effect.is(ForzenEffect.FORZEN)) continue;
            if (level instanceof net.minecraft.server.level.ServerLevel server) {
                var impact = hit.getLocation();
                server.sendParticles(ForzenEffect.BURST.get(), impact.x, impact.y + .12,
                        impact.z, 64, .065, .025, .065, 0);
            }
            level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.NEUTRAL, .9f, 1.32f);
            return;
        }
        level.levelEvent(event, pos, color);
    }

    @Inject(method = "applySplash", at = @At("HEAD"))
    private void forzen$splash(Iterable<MobEffectInstance> effects, Entity hit, CallbackInfo ci) {
        ThrownPotion potion = (ThrownPotion)(Object)this;
        for (var effect : effects) {
            if (!effect.is(ForzenEffect.FORZEN)) continue;
            int ticks = effect.isInfiniteDuration() ? Integer.MAX_VALUE : effect.getDuration();
            if (hit != null) Freeze.apply(hit, ticks, potion.getOwner());
            for (Entity target : potion.level().getEntities(potion, potion.getBoundingBox().inflate(4, 2, 4))) {
                double distance = target.getBoundingBox().distanceToSqr(potion.position());
                if (distance >= 16) continue;
                int duration = (int)Math.round(ticks * (1 - Math.sqrt(distance) / 4));
                if (duration > 20) Freeze.apply(target, duration, potion.getOwner());
            }
        }
    }
}

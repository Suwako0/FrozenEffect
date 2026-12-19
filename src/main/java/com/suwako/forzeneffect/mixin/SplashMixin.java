package com.suwako.forzeneffect.mixin;

import com.suwako.forzeneffect.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.BlockPos;
import java.util.List;
import net.minecraft.sounds.*;
import net.minecraft.world.item.alchemy.PotionUtils;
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
        for (var effect : PotionUtils.getMobEffects(bottle.getItem())) {
            if (effect.getEffect() != ForzenEffect.FORZEN.get()) continue;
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
    private void forzen$splash(List<MobEffectInstance> effects, Entity hit, CallbackInfo ci) {
        ThrownPotion potion = (ThrownPotion)(Object)this;
        for (var effect : effects) {
            if (effect.getEffect() != ForzenEffect.FORZEN.get()) continue;
            int ticks = effect.getDuration();
            if (hit != null) Freeze.apply(hit, ticks, potion.getOwner());
            for (Entity target : potion.level.getEntities(potion, potion.getBoundingBox().inflate(4, 2, 4))) {
                var box = target.getBoundingBox();
                double distance = potion.position().distanceToSqr(
                        net.minecraft.util.Mth.clamp(potion.getX(), box.minX, box.maxX),
                        net.minecraft.util.Mth.clamp(potion.getY(), box.minY, box.maxY),
                        net.minecraft.util.Mth.clamp(potion.getZ(), box.minZ, box.maxZ));
                if (distance >= 16) continue;
                int duration = (int)Math.round(ticks * (1 - Math.sqrt(distance) / 4));
                if (duration > 20) Freeze.apply(target, duration, potion.getOwner());
            }
        }
    }
}

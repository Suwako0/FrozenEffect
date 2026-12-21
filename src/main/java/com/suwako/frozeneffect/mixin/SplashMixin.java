package com.suwako.frozeneffect.mixin;

import com.suwako.frozeneffect.*;
import java.util.List;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ThrownPotion.class)
abstract class SplashMixin {
    @Redirect(method = "onHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;levelEvent(ILnet/minecraft/core/BlockPos;I)V"))
    private void frozen$shatter(Level level, int event, BlockPos pos, int color,
            net.minecraft.world.phys.HitResult hit) {
        var bottle = (ThrownPotion)(Object)this;
        for (var effect : PotionUtils.getMobEffects(bottle.getItem())) {
            if (effect.getEffect() != FrozenEffect.FROZEN.get()) continue;
            if (level instanceof ServerLevel server) {
                var impact = hit.getLocation();
                if (bottle.getItem().is(Items.SPLASH_POTION)) frozen$freezeSurface(server, bottle, impact);
                server.sendParticles(FrozenEffect.BURST.get(), impact.x, impact.y + .12,
                        impact.z, 64, .065, .025, .065, 0);
            }
            level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.NEUTRAL, .9f, 1.32f);
            return;
        }
        level.levelEvent(event, pos, color);
    }

    @Unique
    private static void frozen$freezeSurface(ServerLevel level, ThrownPotion bottle, Vec3 impact) {
        int radius = (int)ThrownPotion.SPLASH_RANGE;
        BlockPos center = new BlockPos(impact);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -2, -radius),
                center.offset(radius, 1, radius))) {
            double dx = pos.getX() + .5 - impact.x;
            double dz = pos.getZ() + .5 - impact.z;
            if (dx * dx + dz * dz > radius * radius || !level.hasChunkAt(pos)) continue;
            if (level.getBlockState(pos).is(Blocks.WATER) && level.isEmptyBlock(pos.above())
                    && bottle.mayInteract(level, pos)) {
                level.setBlockAndUpdate(pos, Blocks.ICE.defaultBlockState());
            }
        }
    }

    @Inject(method = "applySplash", at = @At("HEAD"))
    private void frozen$splash(List<MobEffectInstance> effects, Entity hit, CallbackInfo ci) {
        ThrownPotion potion = (ThrownPotion)(Object)this;
        for (var effect : effects) {
            if (effect.getEffect() != FrozenEffect.FROZEN.get()) continue;
            int ticks = effect.getDuration();
            if (hit != null && !(Freeze.root(hit) instanceof Projectile)) Freeze.apply(hit, ticks, potion.getOwner());
            for (Entity target : potion.level.getEntities(potion, potion.getBoundingBox().inflate(4, 2, 4))) {
                if (Freeze.root(target) instanceof Projectile) continue;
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

package com.suwako.frozeneffect.mixin;

import com.suwako.frozeneffect.FrozenEffect;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ProjectileUtil.class)
abstract class ProjectileUtilMixin {
    // Include the water surface in vanilla's hit test so closer blocks and entities still win.
    @ModifyArg(method = "getHitResult", index = 3, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/ClipContext;<init>(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/ClipContext$Block;Lnet/minecraft/world/level/ClipContext$Fluid;Lnet/minecraft/world/entity/Entity;)V"))
    private static ClipContext.Fluid frozen$waterHit(Vec3 from, Vec3 to, ClipContext.Block block,
            ClipContext.Fluid fluid, Entity projectile) {
        if (projectile instanceof ThrownPotion bottle && !bottle.isInWater()
                && bottle.getItem().is(Items.SPLASH_POTION)) {
            var contents = bottle.getItem().getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
            for (var effect : contents.getAllEffects()) {
                if (effect.is(FrozenEffect.FROZEN)) return ClipContext.Fluid.WATER;
            }
        }
        return fluid;
    }
}

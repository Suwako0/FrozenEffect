package com.suwako.frozeneffect.mixin;

import com.suwako.frozeneffect.client.FrostAssets;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemRenderer.class)
abstract class PotionModelMixin {
    @Inject(method = "getModel", at = @At("HEAD"), cancellable = true)
    private void frozen$bottle(ItemStack stack, Level level, LivingEntity entity, int seed,
            CallbackInfoReturnable<BakedModel> cir) {
        var id = FrostAssets.bottle(stack);
        if (id == null) return;
        var manager = ((ItemRenderer)(Object)this).getItemModelShaper().getModelManager();
        var model = manager.getModel(id);
        if (model != manager.getMissingModel()) cir.setReturnValue(model);
    }
}

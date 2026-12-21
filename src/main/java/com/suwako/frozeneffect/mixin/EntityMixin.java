package com.suwako.frozeneffect.mixin;

import com.suwako.frozeneffect.*;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.MoverType;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Entity.class)
abstract class EntityMixin implements FrozenFlag {
    @Unique private static final EntityDataAccessor<Long> FROZEN_STATE =
            SynchedEntityData.defineId(Entity.class, EntityDataSerializers.LONG);

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/syncher/SynchedEntityData$Builder;build()Lnet/minecraft/network/syncher/SynchedEntityData;"))
    private SynchedEntityData frozen$define(SynchedEntityData.Builder builder) {
        return builder.define(FROZEN_STATE, 0L).build();
    }

    public long frozen$state() {
        return ((Entity)(Object)this).getEntityData().get(FROZEN_STATE);
    }

    public void frozen$state(long value) {
        ((Entity)(Object)this).getEntityData().set(FROZEN_STATE, value);
    }

    @Inject(method = {"move", "turn"}, at = @At("HEAD"), cancellable = true)
    private void frozen$stop(CallbackInfo ci) {
        if (Freeze.active((Entity)(Object)this)) ci.cancel();
    }

    @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;Z)Z", at = @At("HEAD"), cancellable = true)
    private void frozen$mount(Entity mount, boolean force, CallbackInfoReturnable<Boolean> cir) {
        if (Freeze.active((Entity)(Object)this)) cir.setReturnValue(false);
    }
}

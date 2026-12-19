package com.suwako.forzeneffect.mixin;

import com.suwako.forzeneffect.*;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.MoverType;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Entity.class)
abstract class EntityMixin implements FrozenFlag {
    @Unique private static final EntityDataAccessor<Long> FORZEN_STATE =
            SynchedEntityData.defineId(Entity.class, EntityDataSerializers.LONG);

    @Redirect(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/syncher/SynchedEntityData$Builder;build()Lnet/minecraft/network/syncher/SynchedEntityData;"))
    private SynchedEntityData forzen$define(SynchedEntityData.Builder builder) {
        return builder.define(FORZEN_STATE, 0L).build();
    }

    public long forzen$state() {
        return ((Entity)(Object)this).getEntityData().get(FORZEN_STATE);
    }

    public void forzen$state(long value) {
        ((Entity)(Object)this).getEntityData().set(FORZEN_STATE, value);
    }

    @Inject(method = {"move", "turn"}, at = @At("HEAD"), cancellable = true)
    private void forzen$stop(CallbackInfo ci) {
        if (Freeze.active((Entity)(Object)this)) ci.cancel();
    }

    @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;Z)Z", at = @At("HEAD"), cancellable = true)
    private void forzen$mount(Entity mount, boolean force, CallbackInfoReturnable<Boolean> cir) {
        if (Freeze.active((Entity)(Object)this)) cir.setReturnValue(false);
    }
}

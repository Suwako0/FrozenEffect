package com.suwako.frozeneffect.mixin;

import com.suwako.frozeneffect.*;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.MoverType;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(Entity.class)
abstract class EntityMixin implements FrozenFlag {
    @Unique private static final EntityDataAccessor<CompoundTag> FROZEN_STATE =
            SynchedEntityData.defineId(Entity.class, EntityDataSerializers.COMPOUND_TAG);

    @Inject(method = "<init>", at = @At("RETURN"))
    private void frozen$define(CallbackInfo ci) {
        ((Entity)(Object)this).getEntityData().define(FROZEN_STATE, new CompoundTag());
    }

    public long frozen$state() {
        return ((Entity)(Object)this).getEntityData().get(FROZEN_STATE).getLong("state");
    }

    public void frozen$state(long value) {
        // 1.19.2 has no LONG serializer. Keep the absolute thaw deadline in one update.
        CompoundTag data = new CompoundTag();
        if (value != 0) data.putLong("state", value);
        ((Entity)(Object)this).getEntityData().set(FROZEN_STATE, data);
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

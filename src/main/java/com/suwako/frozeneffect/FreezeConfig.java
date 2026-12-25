package com.suwako.frozeneffect;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.common.ForgeConfigSpec;

public final class FreezeConfig {
    static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> IGNORED;

    static {
        var builder = new ForgeConfigSpec.Builder();
        IGNORED = builder.comment("Entity IDs immune to Frozen, e.g. [\"minecraft:ender_dragon\"]. Empty by default.")
                .defineListAllowEmpty("ignoredEntities", List.<String>of(),
                        value -> value instanceof String id && validId(id));
        SPEC = builder.build();
    }

    public static boolean validId(String id) {
        var key = ResourceLocation.tryParse(id);
        return key != null && !key.getPath().isEmpty() && key.toString().equals(id);
    }

    static boolean ignores(EntityType<?> type) {
        var ids = IGNORED.get();
        return !ids.isEmpty() && ids.contains(EntityType.getKey(type).toString());
    }
}

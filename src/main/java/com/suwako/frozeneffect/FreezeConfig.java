package com.suwako.frozeneffect;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.common.ModConfigSpec;

final class FreezeConfig {
    static final ModConfigSpec SPEC;
    static final ModConfigSpec.ConfigValue<List<? extends String>> IGNORED;

    static {
        var builder = new ModConfigSpec.Builder();
        IGNORED = builder.comment("Entity IDs immune to Frozen, e.g. [\"minecraft:ender_dragon\"]. Empty by default.")
                .defineListAllowEmpty("ignoredEntities", List.<String>of(), () -> "minecraft:ender_dragon",
                        value -> value instanceof String id && validId(id));
        SPEC = builder.build();
    }

    private static boolean validId(String id) {
        var key = ResourceLocation.tryParse(id);
        return key != null && !key.getPath().isEmpty() && key.toString().equals(id);
    }

    static boolean ignores(EntityType<?> type) {
        var ids = IGNORED.get();
        return !ids.isEmpty() && ids.contains(EntityType.getKey(type).toString());
    }
}

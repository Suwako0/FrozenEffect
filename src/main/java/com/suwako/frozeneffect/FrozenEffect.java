package com.suwako.frozeneffect;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.core.particles.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.world.item.alchemy.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.neoforged.neoforge.registries.*;

@Mod(FrozenEffect.ID)
public final class FrozenEffect {
    public static final String ID = "frozeneffect";
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, ID);
    private static final DeferredRegister<Potion> POTIONS = DeferredRegister.create(Registries.POTION, ID);
    public static final DeferredHolder<MobEffect, MobEffect> FROZEN = EFFECTS.register("frozen",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x86E4FF) {});
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(Registries.PARTICLE_TYPE, ID);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> BURST =
            PARTICLES.register("ice_burst", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> SHARD =
            PARTICLES.register("ice_shard", () -> new SimpleParticleType(false));
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
    public static final ResourceKey<Enchantment> FROSTBIND = ResourceKey.create(Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath(ID, "frozen"));
    public static final ResourceKey<Enchantment> FROST_PROTECTION = ResourceKey.create(Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath(ID, "frost_protection"));
    public static final DeferredHolder<Potion, Potion> NORMAL = potion("frozen", 100);
    public static final DeferredHolder<Potion, Potion> LONG = potion("long_frozen", 200);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("frozen",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.frozeneffect"))
                    .icon(() -> PotionContents.createItemStack(Items.SPLASH_POTION, NORMAL))
                    .displayItems((params, output) -> {
                        var enchantments = params.holders().lookupOrThrow(Registries.ENCHANTMENT);
                        for (var key : java.util.List.of(FROSTBIND, FROST_PROTECTION)) {
                            enchantments.get(key).ifPresent(ench -> {
                                for (int level = 1; level <= ench.value().getMaxLevel(); level++) {
                                    output.accept(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(ench, level)));
                                }
                            });
                        }
                        for (Item item : new Item[]{Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION}) {
                            output.accept(PotionContents.createItemStack(item, NORMAL));
                            output.accept(PotionContents.createItemStack(item, LONG));
                        }
                    }).build());

    private static DeferredHolder<Potion, Potion> potion(String id, int ticks) {
        return POTIONS.register(id, () -> new Potion("frozen", new MobEffectInstance(FROZEN, ticks, 0, false, true, true)));
    }

    public FrozenEffect(IEventBus bus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, FreezeConfig.SPEC);
        EFFECTS.register(bus);
        POTIONS.register(bus);
        PARTICLES.register(bus);
        TABS.register(bus);
        NeoForge.EVENT_BUS.addListener(this::brew);
        NeoForge.EVENT_BUS.register(Freeze.class);
    }

    private void brew(RegisterBrewingRecipesEvent event) {
        event.getBuilder().addMix(Potions.AWKWARD, Items.BLUE_ICE, NORMAL);
        event.getBuilder().addMix(NORMAL, Items.REDSTONE, LONG);
    }
}

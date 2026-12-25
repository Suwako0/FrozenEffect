package com.suwako.frozeneffect;

import net.minecraft.core.particles.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.common.brewing.IBrewingRecipe;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;

@Mod(FrozenEffect.ID)
public final class FrozenEffect {
    public static final String ID = "frozeneffect";
    private static final DeferredRegister<MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, ID);
    private static final DeferredRegister<Potion> POTIONS = DeferredRegister.create(ForgeRegistries.POTIONS, ID);
    private static final DeferredRegister<Enchantment> ENCHANTMENTS = DeferredRegister.create(ForgeRegistries.ENCHANTMENTS, ID);
    private static final DeferredRegister<ParticleType<?>> PARTICLES = DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final RegistryObject<MobEffect> FROZEN = EFFECTS.register("frozen",
            () -> new MobEffect(MobEffectCategory.HARMFUL, 0x86E4FF) {});
    public static final RegistryObject<SimpleParticleType> BURST =
            PARTICLES.register("ice_burst", () -> new SimpleParticleType(false));
    public static final RegistryObject<SimpleParticleType> SHARD =
            PARTICLES.register("ice_shard", () -> new SimpleParticleType(false));
    public static final RegistryObject<Enchantment> FROSTBIND = ENCHANTMENTS.register("frozen",
            () -> new FrostEnchantment(EnchantmentCategory.WEAPON, EquipmentSlot.MAINHAND));
    public static final RegistryObject<Enchantment> FROST_PROTECTION = ENCHANTMENTS.register("frost_protection",
            () -> new FrostEnchantment(EnchantmentCategory.ARMOR_CHEST, EquipmentSlot.CHEST));
    public static final RegistryObject<Potion> NORMAL = potion("frozen", 100);
    public static final RegistryObject<Potion> LONG = potion("long_frozen", 200);

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("frozen",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.frozeneffect"))
                    .icon(() -> bottle(Items.SPLASH_POTION, NORMAL.get()))
                    .displayItems((params, output) -> {
                        for (var ench : new Enchantment[]{FROSTBIND.get(), FROST_PROTECTION.get()}) {
                            for (int level = 1; level <= ench.getMaxLevel(); level++) {
                                output.accept(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(ench, level)));
                            }
                        }
                        for (Item item : new Item[]{Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION}) {
                            output.accept(bottle(item, NORMAL.get()));
                            output.accept(bottle(item, LONG.get()));
                        }
                    }).build());

    public static ItemStack bottle(Item item, Potion potion) {
        return PotionUtils.setPotion(new ItemStack(item), potion);
    }

    private static RegistryObject<Potion> potion(String id, int ticks) {
        return POTIONS.register(id, () -> new Potion("frozen", new MobEffectInstance(FROZEN.get(), ticks)));
    }

    public FrozenEffect() {
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(
                net.minecraftforge.fml.config.ModConfig.Type.COMMON, FreezeConfig.SPEC);
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        EFFECTS.register(bus);
        POTIONS.register(bus);
        ENCHANTMENTS.register(bus);
        PARTICLES.register(bus);
        TABS.register(bus);
        bus.addListener(this::setup);
        MinecraftForge.EVENT_BUS.register(Freeze.class);
    }

    private void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            BrewingRecipeRegistry.addRecipe(new Mix(Potions.AWKWARD, Items.BLUE_ICE, NORMAL.get()));
            BrewingRecipeRegistry.addRecipe(new Mix(NORMAL.get(), Items.REDSTONE, LONG.get()));
        });
    }

    private record Mix(Potion input, Item ingredient, Potion output) implements IBrewingRecipe {
        public boolean isInput(ItemStack stack) {
            return stack.getItem() instanceof PotionItem && PotionUtils.getPotion(stack) == input;
        }
        public boolean isIngredient(ItemStack stack) { return stack.is(ingredient); }
        public ItemStack getOutput(ItemStack stack, ItemStack reagent) {
            return isInput(stack) && isIngredient(reagent) ? bottle(stack.getItem(), output) : ItemStack.EMPTY;
        }
    }

    private static final class FrostEnchantment extends Enchantment {
        FrostEnchantment(EnchantmentCategory category, EquipmentSlot slot) {
            super(Rarity.RARE, category, new EquipmentSlot[]{slot});
        }
        @Override public int getMaxLevel() { return 3; }
        @Override public int getMinCost(int level) { return 10 * level; }
        @Override public int getMaxCost(int level) { return getMinCost(level) + 30; }
        @Override public boolean canEnchant(ItemStack stack) {
            return (category == EnchantmentCategory.WEAPON && stack.getItem() instanceof AxeItem)
                    || super.canEnchant(stack);
        }
    }
}

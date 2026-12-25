package com.suwako.frozeneffect;

import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.gametest.*;

@GameTestHolder("frozeneffect")
@PrefixGameTestTemplate(false)
public class FreezeTests {
    @GameTest(templateNamespace="minecraft", template="igloo/top")
    public static void ignoredEntities(GameTestHelper h) {
        var original = FreezeConfig.IGNORED.get();
        var dragon = EntityType.ENDER_DRAGON.create(h.getLevel());
        var arrow = EntityType.ARROW.create(h.getLevel());
        var chicken = EntityType.CHICKEN.create(h.getLevel());
        try {
            FreezeConfig.IGNORED.set(java.util.List.of("minecraft:ender_dragon", "minecraft:arrow"));
            h.assertTrue(!Freeze.apply(dragon.getSubEntities()[0], 20, null), "ignored dragon part");
            h.assertTrue(!dragon.addEffect(new net.minecraft.world.effect.MobEffectInstance(FrozenEffect.FROZEN.get(), 20))
                    && !dragon.hasEffect(FrozenEffect.FROZEN.get()), "ignored boss accepted effect");
            h.assertTrue(!Freeze.apply(arrow, 20, null), "ignored arrow");
            h.assertTrue(Freeze.apply(chicken, 20, null), "unlisted chicken");
            FreezeConfig.IGNORED.set(java.util.List.of("minecraft:chicken"));
            Freeze.tick(chicken);
            h.assertTrue(!Freeze.active(chicken) && !chicken.hasEffect(FrozenEffect.FROZEN.get())
                    && Freeze.protectionLeft(chicken) == 0, "reconfigured chicken remained frozen");
            h.assertTrue(Freeze.apply(dragon, 20, null), "removed immunity");
        } finally {
            FreezeConfig.IGNORED.set(original);
        }
        h.succeed();
    }

    private static ServerPlayer testPlayer(GameTestHelper h, Vec3 pos) {
        // Forge's vanilla mock login has no Netty channel. Attach an in-memory connection
        // and insert the player directly so the real packet listener and player ticks run.
        var level = h.getLevel();
        var player = new ServerPlayer(level.getServer(), level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "FreezeTester"));
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player);
        player.moveTo(pos.x, pos.y, pos.z);
        level.addNewPlayer(player);
        return player;
    }

    private static void removeTestPlayer(ServerPlayer player) {
        player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        ((io.netty.channel.embedded.EmbeddedChannel)player.connection.connection.channel()).finishAndReleaseAll();
    }

    @GameTest(templateNamespace="minecraft", template="igloo/top")
    public static void sweepDamage(GameTestHelper h) {
        var attacker = h.makeMockSurvivalPlayer();
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(FrozenEffect.FROSTBIND.get(), 2);
        sword.enchant(Enchantments.SWEEPING_EDGE, 3);
        attacker.setItemSlot(EquipmentSlot.MAINHAND, sword);
        attacker.getAttribute(Attributes.ATTACK_SPEED).setBaseValue(100);
        var main = h.spawn(EntityType.COW, 3, 2, 3);
        attacker.setPos(main.position().add(0, 0, -1));
        attacker.setOnGround(true);
        var swept = h.spawn(EntityType.COW, 4, 2, 3);
        var immune = h.spawn(EntityType.COW, 2, 2, 3);
        immune.setInvulnerable(true);
        var creative = testPlayer(h, main.position().add(0, 0, 1));
        creative.setGameMode(GameType.CREATIVE);
        var shielded = h.spawn(EntityType.COW, 3, 2, 4);
        shielded.setAbsorptionAmount(10);
        var cancelled = h.spawn(EntityType.COW, 2, 2, 4);
        class CancelDamage {
            boolean intercepted;

            @net.minecraftforge.eventbus.api.SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
            public void cancel(net.minecraftforge.event.entity.living.LivingDamageEvent event) {
                if (event.getEntity() == cancelled) {
                    intercepted = true;
                    event.setCanceled(true);
                }
            }
        }
        var listener = new CancelDamage();
        var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        bus.register(listener);
        try {
            attacker.attack(main);
            h.assertTrue(creative.isCreative() && creative.getHealth() == creative.getMaxHealth()
                    && !Freeze.active(creative), "creative sweep");
        } finally {
            bus.unregister(listener);
            removeTestPlayer(creative);
        }
        h.assertTrue(listener.intercepted && cancelled.getHealth() == cancelled.getMaxHealth() && !Freeze.active(cancelled), "cancelled sweep");
        h.assertTrue(Freeze.active(main) && main.getEffect(FrozenEffect.FROZEN.get()).getDuration() == 40,
                "primary hit did not apply rank II");
        h.assertTrue(swept.getHealth() < swept.getMaxHealth() && Freeze.active(swept), "damaging sweep");
        h.assertTrue(!Freeze.active(immune), "invulnerable sweep");
        h.assertTrue(shielded.getAbsorptionAmount() < 10 && shielded.getHealth() == shielded.getMaxHealth()
                && !Freeze.active(shielded), "fully absorbed sweep");
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="igloo/top")
    public static void waterSplash(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(1, 2, 3));
        for (int x = 0; x <= 5; x++) {
            level.setBlockAndUpdate(center.east(x).above(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(center.east(x), Blocks.WATER.defaultBlockState());
        }
        level.setBlockAndUpdate(center.below(), Blocks.WATER.defaultBlockState());
        level.setBlockAndUpdate(center.east(2).above(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(center.east(3), Blocks.OAK_SLAB.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true));
        var start = center.getCenter().add(0, .9, 0);
        for (var stack : new ItemStack[]{FrozenEffect.bottle(Items.SPLASH_POTION, Potions.POISON),
                FrozenEffect.bottle(Items.LINGERING_POTION, FrozenEffect.NORMAL.get()),
                FrozenEffect.bottle(Items.SPLASH_POTION, FrozenEffect.LONG.get())}) {
            var bottle = new ThrownPotion(level, start.x, start.y, start.z);
            bottle.setItem(stack);
            bottle.setDeltaMovement(0, -.8, 0);
            bottle.tick();
            if (stack.is(Items.LINGERING_POTION) || PotionUtils.getPotion(stack) == Potions.POISON) {
                h.assertTrue(!bottle.isRemoved() && level.getBlockState(center).is(Blocks.WATER), "unrelated potion");
            } else h.assertTrue(bottle.isRemoved(), "passed through water surface");
        }
        h.assertTrue(level.getBlockState(center).is(Blocks.ICE) && level.getBlockState(center.east()).is(Blocks.ICE)
                && level.getBlockState(center.east(4)).is(Blocks.ICE), "surface not frozen");
        h.assertTrue(level.getBlockState(center.below()).is(Blocks.WATER)
                && level.getBlockState(center.east(2)).is(Blocks.WATER)
                && level.getBlockState(center.east(3)).is(Blocks.OAK_SLAB)
                && level.getBlockState(center.east(5)).is(Blocks.WATER), "ice outside exposed splash area");
        h.succeed();
    }

    @GameTest(templateNamespace="minecraft", template="igloo/top", timeoutTicks=150)
    public static void frostProtection(GameTestHelper h) {
        var level = h.getLevel();
        var ench = FrozenEffect.FROST_PROTECTION.get();
        h.assertTrue(ench.getMaxLevel() == 3 && ench.isTradeable() && ench.isDiscoverable(), "protection availability");
        for (var item : new net.minecraft.world.item.Item[]{Items.DIAMOND_HELMET, Items.DIAMOND_LEGGINGS,
                Items.DIAMOND_BOOTS, Items.ELYTRA, Items.DIAMOND_SWORD}) {
            var stack = new ItemStack(item);
            h.assertTrue(!ench.canEnchant(stack) && !stack.canApplyAtEnchantingTable(ench), "invalid protection item " + item);
        }
        var tab = FrozenEffect.TAB.get();
        tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(
                level.enabledFeatures(), true, level.registryAccess()));
        int[] expected = {100, 70, 50, 30};
        for (int i = 1; i <= 3; i++) {
            int rank = i;
            h.assertTrue(tab.getDisplayItems().stream().anyMatch(stack -> stack.is(Items.ENCHANTED_BOOK)
                    && EnchantmentHelper.getEnchantments(stack).getOrDefault(ench, 0) == rank), "missing protection book");
            var armor = new ItemStack(Items.DIAMOND_CHESTPLATE);
            h.assertTrue(armor.canApplyAtEnchantingTable(ench) && ench.canEnchant(armor), "chestplate rejected");
            armor.enchant(ench, rank);
            var mob = EntityType.ZOMBIE.create(level);
            mob.setItemSlot(EquipmentSlot.CHEST, armor);
            h.assertTrue(Freeze.apply(mob, 100, null)
                    && mob.getEffect(FrozenEffect.FROZEN.get()).getDuration() == expected[rank], "wrong protection " + rank);
            var loaded = EntityType.ZOMBIE.create(level);
            loaded.load(mob.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            Freeze.join(new net.minecraftforge.event.entity.EntityJoinLevelEvent(loaded, level));
            h.assertTrue(loaded.getEffect(FrozenEffect.FROZEN.get()).getDuration() == expected[rank], "double reduction");
        }
        var armor = new ItemStack(Items.IRON_CHESTPLATE);
        armor.enchant(ench, 3);
        var helmet = new ItemStack(Items.IRON_HELMET);
        helmet.enchant(ench, 3);
        var unguarded = EntityType.ZOMBIE.create(level);
        unguarded.setItemSlot(EquipmentSlot.HEAD, helmet);
        h.assertTrue(Freeze.apply(unguarded, 100, null)
                && unguarded.getEffect(FrozenEffect.FROZEN.get()).getDuration() == 100, "forced helmet reduced freeze");
        var infinite = EntityType.ZOMBIE.create(level);
        infinite.setItemSlot(EquipmentSlot.CHEST, armor.copy());
        infinite.forceAddEffect(new net.minecraft.world.effect.MobEffectInstance(FrozenEffect.FROZEN.get(), -1), null);
        h.assertTrue(infinite.getEffect(FrozenEffect.FROZEN.get()).isInfiniteDuration(), "infinite freeze changed");
        var mob = h.spawn(EntityType.COW, 3, 2, 3);
        mob.setItemSlot(EquipmentSlot.CHEST, armor);
        mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(FrozenEffect.FROZEN.get(), 100));
        h.runAtTickTime(32, () -> h.assertTrue(!Freeze.active(mob) && Freeze.protectionLeft(mob) > 0,
                "protected target did not thaw after 30 ticks"));
        h.runAtTickTime(148, () -> {
            h.assertTrue(Freeze.protectionLeft(mob) == 0, "cooldown based on unadjusted duration");
            h.succeed();
        });
    }

    @GameTest(templateNamespace="minecraft", template="igloo/top", timeoutTicks=300)
    public static void lifecycle(GameTestHelper h) {
        h.assertTrue(Freeze.protection(20) == 110 && Freeze.protection(100) == 150
                && Freeze.protection(200) == 200 && Freeze.protection(21) == 111, "cooldown formula");
        var chicken = h.spawn(EntityType.CHICKEN, 3, 2, 3);
        var pos = chicken.position();
        h.assertTrue(Freeze.apply(chicken, 20, null), "initial");
        h.assertTrue(Freeze.protectionLeft(chicken) == 0, "tinted while frozen");
        h.assertTrue(!Freeze.apply(chicken, 80, null), "stacked");
        chicken.move(MoverType.SELF, new Vec3(1,1,1));
        h.assertTrue(pos.equals(chicken.position()), "moved");
        var dragon = EntityType.ENDER_DRAGON.create(h.getLevel());
        h.assertTrue(Freeze.apply(dragon, 100, null) && Freeze.active(dragon), "dragon");
        dragon.removeEffect(FrozenEffect.FROZEN.get());
        h.assertTrue(Freeze.protectionLeft(dragon) == 100, "early thaw deadline");
        h.assertTrue(!Freeze.active(dragon) && !Freeze.apply(dragon, 10, null), "cleared");
        var arrow = h.spawn(EntityType.ARROW, 2, 2, 2);
        arrow.setDeltaMovement(.12, 0, 0);
        h.assertTrue(Freeze.apply(arrow, 20, null), "arrow");
        var level = h.getLevel();
        var player = testPlayer(h, pos);
        // GameTest's EmbeddedChannel has no network tick. In a normal connection the
        // game packet listener calls ServerPlayer.doTick once each server tick.
        for (int i = 1; i <= 20; i++) h.runAtTickTime(i, player::doTick);
        h.assertTrue(Freeze.apply(player, 20, null), "player");
        player.connection.handleSetCarriedItem(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(3));
        h.assertTrue(player.getInventory().selected == 0, "slot changed while frozen");
        var dead = h.spawn(EntityType.PIG, 4, 2, 3);
        Freeze.apply(dead, 200, null);
        dead.kill();
        h.assertTrue(!Freeze.active(dead), "death");
        var ench = FrozenEffect.FROSTBIND.get();
        h.assertTrue(ench.isTradeable() && ench.isDiscoverable(), "weapon enchant availability");
        var tab = FrozenEffect.TAB.get();
        tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(
                h.getLevel().enabledFeatures(), true, h.getLevel().registryAccess()));
        for (int i=1; i<=3; i++) {
            int rank = i;
            h.assertTrue(tab.getDisplayItems().stream().anyMatch(item -> item.is(Items.ENCHANTED_BOOK)
                    && EnchantmentHelper.getEnchantments(item).getOrDefault(ench, 0) == rank), "missing book " + rank);
        }
        ItemStack normal = BrewingRecipeRegistry.getOutput(FrozenEffect.bottle(Items.POTION, Potions.AWKWARD), new ItemStack(Items.BLUE_ICE));
        h.assertTrue(PotionUtils.getColor(normal) == 0x86e4ff, "wrong potion tint");
        ItemStack longer = BrewingRecipeRegistry.getOutput(normal, new ItemStack(Items.REDSTONE));
        ItemStack splash = BrewingRecipeRegistry.getOutput(longer, new ItemStack(Items.GUNPOWDER));
        h.assertTrue(splash.is(Items.SPLASH_POTION) && PotionUtils.getMobEffects(splash).get(0).getDuration() == 200, "brewing");
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(ench, 3);
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);
        var target = h.spawn(EntityType.COW, 3, 2, 4);
        var drop = new ItemEntity(h.getLevel(), target.getX(), target.getY(), target.getZ(), new ItemStack(Items.STICK));
        var legacy = drop.getPersistentData();
        legacy.putInt("frozeneffect.remaining", 40);
        legacy.putLong("frozeneffect.elapsed", 20);
        legacy.putLong("frozeneffect.protectedUntil", h.getLevel().getGameTime() + 200);
        legacy.putDouble("frozeneffect.vx", .15);
        legacy.putDouble("frozeneffect.vy", .2);
        legacy.putDouble("frozeneffect.vz", -.1);
        h.assertTrue(h.getLevel().addFreshEntity(drop), "could not spawn drop");
        var velocity = new Vec3(.15, .2, -.1);
        h.assertTrue(drop.getDeltaMovement().equals(velocity) && !legacy.contains("frozeneffect.remaining")
                && !legacy.contains("frozeneffect.protectedUntil") && !legacy.contains("frozeneffect.vx"),
                "old frozen drop did not resume");
        h.assertTrue(!Freeze.apply(drop, 100, null), "drop accepted freeze");
        Freeze.start(drop);
        h.assertTrue(!Freeze.active(drop), "drop locked directly");
        target.hurt(player.damageSources().playerAttack(player), 1f);
        h.assertTrue(target.hasEffect(FrozenEffect.FROZEN.get())
                && target.getEffect(FrozenEffect.FROZEN.get()).getDuration() == 60, "frostbind III");
        var armor = new ItemStack(Items.IRON_CHESTPLATE);
        armor.enchant(FrozenEffect.FROST_PROTECTION.get(), 3);
        var guarded = h.spawn(EntityType.COW, 3, 2, 4);
        guarded.setItemSlot(EquipmentSlot.CHEST, armor);
        guarded.hurt(player.damageSources().playerAttack(player), 1f);
        h.assertTrue(guarded.getEffect(FrozenEffect.FROZEN.get()).getDuration() == 18, "protected melee");

        class Bottle extends ThrownPotion {
            Bottle() { super(h.getLevel(), target.getX(), target.getY(), target.getZ()); }
            void ground() {
                onHit(new net.minecraft.world.phys.BlockHitResult(position(), net.minecraft.core.Direction.UP,
                        blockPosition(), false));
            }
            void hit(Entity e) { onHit(new net.minecraft.world.phys.EntityHitResult(e)); }
        }
        var bottle = new Bottle();
        bottle.setItem(splash);
        var snowball = h.spawn(EntityType.SNOWBALL, 3, 2, 4);
        var flyingPotion = h.spawn(EntityType.POTION, 4, 2, 4);
        snowball.setDeltaMovement(velocity);
        flyingPotion.setDeltaMovement(velocity);
        var sheep = h.spawn(EntityType.SHEEP, 4, 2, 4);
        bottle.hit(sheep);
        var direct = new Bottle();
        direct.setItem(splash);
        direct.hit(snowball);
        h.assertTrue(!Freeze.active(snowball) && !Freeze.active(flyingPotion)
                && snowball.getDeltaMovement().equals(velocity) && flyingPotion.getDeltaMovement().equals(velocity),
                "splash stopped a projectile");
        h.assertTrue(sheep.hasEffect(FrozenEffect.FROZEN.get())
                && sheep.getEffect(FrozenEffect.FROZEN.get()).getDuration() == 200, "splash");
        h.assertTrue(target.getEffect(FrozenEffect.FROZEN.get()).getDuration() == 60, "splash extended active timer");
        var groundTarget = h.spawn(EntityType.COW, 3, 2, 4);
        groundTarget.setItemSlot(EquipmentSlot.CHEST, armor.copy());
        var groundBottle = new Bottle();
        groundBottle.setItem(splash);
        groundBottle.ground();
        h.assertTrue(groundTarget.hasEffect(FrozenEffect.FROZEN.get())
                && groundTarget.getEffect(FrozenEffect.FROZEN.get()).getDuration() == 60, "protected ground splash");
        h.assertTrue(!Freeze.active(drop) && Freeze.protectionLeft(drop) == 0
                && drop.getDeltaMovement().equals(velocity), "splash affected dropped item");
        h.runAtTickTime(10, () -> h.assertTrue(Freeze.active(chicken) && pos.equals(chicken.position())
                && Freeze.active(player) && Freeze.active(arrow), "early thaw"));
        h.runAtTickTime(22, () -> {
            h.assertTrue(!Freeze.active(chicken), "chicken still frozen " + chicken.getEffect(FrozenEffect.FROZEN.get()));
            h.assertTrue(arrow.getDeltaMovement().x > 0, "projectile did not resume");
            h.assertTrue(!Freeze.active(arrow), "arrow still frozen " + arrow.getPersistentData());
            h.assertTrue(!Freeze.active(player), "player still frozen " + player.getEffect(FrozenEffect.FROZEN.get()) + player.getPersistentData());
            h.assertTrue(!Freeze.apply(chicken, 20, null), "no cooldown " + chicken.getPersistentData());
            h.assertTrue(Freeze.protectionLeft(chicken) > 0 && Freeze.protectionLeft(arrow) > 0
                    && Freeze.protectionLeft(player) > 0, "missing thaw tint");
            long left = Freeze.protectionLeft(chicken);
            Freeze.finish(chicken);
            h.assertTrue(Freeze.protectionLeft(chicken) == left, "duplicate thaw");
            var reloaded = EntityType.CHICKEN.create(h.getLevel());
            reloaded.load(chicken.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            Freeze.join(new net.minecraftforge.event.entity.EntityJoinLevelEvent(reloaded, h.getLevel()));
            h.assertTrue(Freeze.protectionLeft(reloaded) == left, "lost protection on reload");
        });
        h.runAtTickTime(127, () -> h.assertTrue(!Freeze.apply(chicken, 20, null), "protection short"));
        h.runAtTickTime(132, () -> {
            removeTestPlayer(player);
            h.assertTrue(Freeze.protectionLeft(chicken) == 0, "tint outlasted protection");
            h.assertTrue(Freeze.apply(chicken, 20, null), "protection long");
            h.succeed();
        });
    }
}

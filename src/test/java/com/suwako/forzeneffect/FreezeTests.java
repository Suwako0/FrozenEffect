package com.suwako.forzeneffect;

import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.gametest.*;

@GameTestHolder("forzeneffect")
@PrefixGameTestTemplate(false)
public class FreezeTests {
    private static void assertTrue(GameTestHelper h, boolean condition, String message) {
        if (!condition) h.fail(message);
    }

    @GameTest(templateNamespace="minecraft", template="igloo/top", timeoutTicks=150)
    public static void frostProtection(GameTestHelper h) {
        var level = h.getLevel();
        var ench = ForzenEffect.FROST_PROTECTION.get();
        assertTrue(h, ench.getMaxLevel() == 3 && ench.isTradeable() && ench.isDiscoverable(), "protection availability");
        for (var item : new net.minecraft.world.item.Item[]{Items.DIAMOND_HELMET, Items.DIAMOND_LEGGINGS,
                Items.DIAMOND_BOOTS, Items.ELYTRA, Items.DIAMOND_SWORD}) {
            var stack = new ItemStack(item);
            assertTrue(h, !ench.canEnchant(stack) && !stack.canApplyAtEnchantingTable(ench), "invalid protection item " + item);
        }
        var tab = net.minecraft.core.NonNullList.<ItemStack>create();
        ForzenEffect.TAB.fillItemList(tab);
        int[] expected = {100, 70, 50, 30};
        for (int i = 1; i <= 3; i++) {
            int rank = i;
            assertTrue(h, tab.stream().anyMatch(stack -> stack.is(Items.ENCHANTED_BOOK)
                    && EnchantmentHelper.getEnchantments(stack).getOrDefault(ench, 0) == rank), "missing protection book");
            var armor = new ItemStack(Items.DIAMOND_CHESTPLATE);
            assertTrue(h, armor.canApplyAtEnchantingTable(ench) && ench.canEnchant(armor), "chestplate rejected");
            armor.enchant(ench, rank);
            var mob = EntityType.ZOMBIE.create(level);
            mob.setItemSlot(EquipmentSlot.CHEST, armor);
            assertTrue(h, Freeze.apply(mob, 100, null)
                    && mob.getEffect(ForzenEffect.FORZEN.get()).getDuration() == expected[rank], "wrong protection " + rank);
            var loaded = EntityType.ZOMBIE.create(level);
            loaded.load(mob.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            Freeze.join(new net.minecraftforge.event.entity.EntityJoinLevelEvent(loaded, level));
            assertTrue(h, loaded.getEffect(ForzenEffect.FORZEN.get()).getDuration() == expected[rank], "double reduction");
        }
        var armor = new ItemStack(Items.IRON_CHESTPLATE);
        armor.enchant(ench, 3);
        var helmet = new ItemStack(Items.IRON_HELMET);
        helmet.enchant(ench, 3);
        var unguarded = EntityType.ZOMBIE.create(level);
        unguarded.setItemSlot(EquipmentSlot.HEAD, helmet);
        assertTrue(h, Freeze.apply(unguarded, 100, null)
                && unguarded.getEffect(ForzenEffect.FORZEN.get()).getDuration() == 100, "forced helmet reduced freeze");
        var longFreeze = EntityType.ZOMBIE.create(level);
        longFreeze.setItemSlot(EquipmentSlot.CHEST, armor.copy());
        longFreeze.forceAddEffect(new net.minecraft.world.effect.MobEffectInstance(ForzenEffect.FORZEN.get(), 1000000), null);
        assertTrue(h, longFreeze.getEffect(ForzenEffect.FORZEN.get()).getDuration() == 300000, "long freeze duration");
        var mob = h.spawn(EntityType.COW, 3, 2, 3);
        mob.setItemSlot(EquipmentSlot.CHEST, armor);
        mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(ForzenEffect.FORZEN.get(), 100));
        h.runAtTickTime(32, () -> assertTrue(h, !Freeze.active(mob) && Freeze.protectionLeft(mob) > 0,
                "protected target did not thaw after 30 ticks"));
        h.runAtTickTime(139, () -> {
            assertTrue(h, Freeze.protectionLeft(mob) == 0, "cooldown based on unadjusted duration");
            h.succeed();
        });
    }

    @GameTest(templateNamespace="minecraft", template="igloo/top", timeoutTicks=300)
    public static void lifecycle(GameTestHelper h) {
        assertTrue(h, Freeze.protection(20) == 104 && Freeze.protection(100) == 120
                && Freeze.protection(200) == 140 && Freeze.protection(21) == 105, "cooldown formula");
        var chicken = h.spawn(EntityType.CHICKEN, 3, 2, 3);
        var pos = chicken.position();
        assertTrue(h, Freeze.apply(chicken, 20, null), "initial");
        assertTrue(h, Freeze.protectionLeft(chicken) == 0, "tinted while frozen");
        assertTrue(h, !Freeze.apply(chicken, 80, null), "stacked");
        chicken.move(MoverType.SELF, new Vec3(1,1,1));
        assertTrue(h, pos.equals(chicken.position()), "moved");
        var dragon = EntityType.ENDER_DRAGON.create(h.getLevel());
        assertTrue(h, Freeze.apply(dragon, 100, null) && Freeze.active(dragon), "dragon");
        dragon.removeEffect(ForzenEffect.FORZEN.get());
        assertTrue(h, Freeze.protectionLeft(dragon) == 100, "early thaw deadline");
        assertTrue(h, !Freeze.active(dragon) && !Freeze.apply(dragon, 10, null), "cleared");
        var arrow = h.spawn(EntityType.ARROW, 2, 2, 2);
        arrow.setDeltaMovement(.12, 0, 0);
        assertTrue(h, Freeze.apply(arrow, 20, null), "arrow");
        // Forge's vanilla mock login has no Netty channel. Attach an in-memory connection
        // and insert the player directly so the real packet listener and player ticks run.
        var level = h.getLevel();
        var player = new net.minecraft.server.level.ServerPlayer(level.getServer(), level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "FreezeTester"), null);
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        var channel = new io.netty.channel.embedded.EmbeddedChannel(connection);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(), connection, player);
        player.moveTo(pos.x, pos.y, pos.z);
        level.addNewPlayer(player);
        // GameTest's EmbeddedChannel has no network tick. In a normal connection the
        // game packet listener calls ServerPlayer.doTick once each server tick.
        for (int i = 1; i <= 20; i++) h.runAtTickTime(i, player::doTick);
        assertTrue(h, Freeze.apply(player, 20, null), "player");
        player.connection.handleSetCarriedItem(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(3));
        assertTrue(h, player.getInventory().selected == 0, "slot changed while frozen");
        var dead = h.spawn(EntityType.PIG, 4, 2, 3);
        Freeze.apply(dead, 200, null);
        dead.kill();
        assertTrue(h, !Freeze.active(dead), "death");
        var ench = ForzenEffect.FROSTBIND.get();
        assertTrue(h, ench.isTradeable() && ench.isDiscoverable(), "weapon enchant availability");
        var tab = net.minecraft.core.NonNullList.<ItemStack>create();
        ForzenEffect.TAB.fillItemList(tab);
        for (int i=1; i<=3; i++) {
            int rank = i;
            assertTrue(h, tab.stream().anyMatch(item -> item.is(Items.ENCHANTED_BOOK)
                    && EnchantmentHelper.getEnchantments(item).getOrDefault(ench, 0) == rank), "missing book " + rank);
        }
        ItemStack normal = BrewingRecipeRegistry.getOutput(ForzenEffect.bottle(Items.POTION, Potions.AWKWARD), new ItemStack(Items.BLUE_ICE));
        assertTrue(h, PotionUtils.getColor(normal) == 0x86e4ff, "wrong potion tint");
        ItemStack longer = BrewingRecipeRegistry.getOutput(normal, new ItemStack(Items.REDSTONE));
        ItemStack splash = BrewingRecipeRegistry.getOutput(longer, new ItemStack(Items.GUNPOWDER));
        assertTrue(h, splash.is(Items.SPLASH_POTION) && PotionUtils.getMobEffects(splash).get(0).getDuration() == 200, "brewing");
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(ench, 3);
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);
        var target = h.spawn(EntityType.COW, 3, 2, 4);
        var drop = new ItemEntity(h.getLevel(), target.getX(), target.getY(), target.getZ(), new ItemStack(Items.STICK));
        var legacy = drop.getPersistentData();
        legacy.putInt("forzeneffect.remaining", 40);
        legacy.putLong("forzeneffect.elapsed", 20);
        legacy.putLong("forzeneffect.protectedUntil", h.getLevel().getGameTime() + 200);
        legacy.putDouble("forzeneffect.vx", .15);
        legacy.putDouble("forzeneffect.vy", .2);
        legacy.putDouble("forzeneffect.vz", -.1);
        assertTrue(h, h.getLevel().addFreshEntity(drop), "could not spawn drop");
        var velocity = new Vec3(.15, .2, -.1);
        assertTrue(h, drop.getDeltaMovement().equals(velocity) && !legacy.contains("forzeneffect.remaining")
                && !legacy.contains("forzeneffect.protectedUntil") && !legacy.contains("forzeneffect.vx"),
                "old frozen drop did not resume");
        assertTrue(h, !Freeze.apply(drop, 100, null), "drop accepted freeze");
        Freeze.start(drop);
        assertTrue(h, !Freeze.active(drop), "drop locked directly");
        target.hurt(net.minecraft.world.damagesource.DamageSource.playerAttack(player), 1f);
        assertTrue(h, target.hasEffect(ForzenEffect.FORZEN.get())
                && target.getEffect(ForzenEffect.FORZEN.get()).getDuration() == 60, "frostbind III");
        var armor = new ItemStack(Items.IRON_CHESTPLATE);
        armor.enchant(ForzenEffect.FROST_PROTECTION.get(), 3);
        var guarded = h.spawn(EntityType.COW, 3, 2, 4);
        guarded.setItemSlot(EquipmentSlot.CHEST, armor);
        guarded.hurt(net.minecraft.world.damagesource.DamageSource.playerAttack(player), 1f);
        assertTrue(h, guarded.getEffect(ForzenEffect.FORZEN.get()).getDuration() == 18, "protected melee");

        class Bottle extends net.minecraft.world.entity.projectile.ThrownPotion {
            Bottle() { super(h.getLevel(), target.getX(), target.getY(), target.getZ()); }
            void ground() {
                onHit(new net.minecraft.world.phys.BlockHitResult(position(), net.minecraft.core.Direction.UP,
                        blockPosition(), false));
            }
            void hit(Entity e) { onHit(new net.minecraft.world.phys.EntityHitResult(e)); }
        }
        var bottle = new Bottle();
        bottle.setItem(splash);
        var sheep = h.spawn(EntityType.SHEEP, 4, 2, 4);
        bottle.hit(sheep);
        assertTrue(h, sheep.hasEffect(ForzenEffect.FORZEN.get())
                && sheep.getEffect(ForzenEffect.FORZEN.get()).getDuration() == 200, "splash");
        assertTrue(h, target.getEffect(ForzenEffect.FORZEN.get()).getDuration() == 60, "splash extended active timer");
        var groundTarget = h.spawn(EntityType.COW, 3, 2, 4);
        groundTarget.setItemSlot(EquipmentSlot.CHEST, armor.copy());
        var groundBottle = new Bottle();
        groundBottle.setItem(splash);
        groundBottle.ground();
        assertTrue(h, groundTarget.hasEffect(ForzenEffect.FORZEN.get())
                && groundTarget.getEffect(ForzenEffect.FORZEN.get()).getDuration() == 60, "protected ground splash");
        assertTrue(h, !Freeze.active(drop) && Freeze.protectionLeft(drop) == 0
                && drop.getDeltaMovement().equals(velocity), "splash affected dropped item");
        h.runAtTickTime(10, () -> assertTrue(h, Freeze.active(chicken) && pos.equals(chicken.position())
                && Freeze.active(player) && Freeze.active(arrow), "early thaw"));
        h.runAtTickTime(22, () -> {
            assertTrue(h, !Freeze.active(chicken), "chicken still frozen " + chicken.getEffect(ForzenEffect.FORZEN.get()));
            assertTrue(h, arrow.getDeltaMovement().x > 0, "projectile did not resume");
            assertTrue(h, !Freeze.active(arrow), "arrow still frozen " + arrow.getPersistentData());
            assertTrue(h, !Freeze.active(player), "player still frozen " + player.getEffect(ForzenEffect.FORZEN.get()) + player.getPersistentData());
            assertTrue(h, !Freeze.apply(chicken, 20, null), "no cooldown " + chicken.getPersistentData());
            assertTrue(h, Freeze.protectionLeft(chicken) > 0 && Freeze.protectionLeft(arrow) > 0
                    && Freeze.protectionLeft(player) > 0, "missing thaw tint");
            long left = Freeze.protectionLeft(chicken);
            Freeze.finish(chicken);
            assertTrue(h, Freeze.protectionLeft(chicken) == left, "duplicate thaw");
            var reloaded = EntityType.CHICKEN.create(h.getLevel());
            reloaded.load(chicken.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
            Freeze.join(new net.minecraftforge.event.entity.EntityJoinLevelEvent(reloaded, h.getLevel()));
            assertTrue(h, Freeze.protectionLeft(reloaded) == left, "lost protection on reload");
        });
        h.runAtTickTime(121, () -> assertTrue(h, !Freeze.apply(chicken, 20, null), "protection short"));
        h.runAtTickTime(126, () -> {
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            channel.finishAndReleaseAll();
            assertTrue(h, Freeze.protectionLeft(chicken) == 0, "tint outlasted protection");
            assertTrue(h, Freeze.apply(chicken, 20, null), "protection long");
            h.succeed();
        });
    }
}

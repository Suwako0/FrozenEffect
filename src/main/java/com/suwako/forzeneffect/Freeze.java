package com.suwako.forzeneffect;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.world.item.enchantment.EnchantmentCategory;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.eventbus.api.Event;
import static com.suwako.forzeneffect.ForzenEffect.FORZEN;

public final class Freeze {
    private static final String AGE = "forzeneffect.elapsed";
    private static final String LEFT = "forzeneffect.remaining";
    private static final String UNTIL = "forzeneffect.protectedUntil";

    public static boolean active(Entity e) {
        return e instanceof FrozenFlag f && f.forzen$isLocked() && e.isAlive();
    }

    public static long protectionLeft(Entity e) {
        if (!(e instanceof FrozenFlag f)) return 0;
        long until = f.forzen$state();
        return until > 0 && e.isAlive() ? Math.max(0, until - e.level().getGameTime()) : 0;
    }

    public static Entity root(Entity e) {
        return e instanceof PartEntity<?> part ? part.getParent() : e;
    }

    private static boolean allowed(Entity e) {
        return !(e instanceof ItemEntity) && e.isAlive() && !active(e)
                && e.getPersistentData().getLong(UNTIL) <= e.level().getGameTime()
                && (!(e instanceof LivingEntity l) || !l.hasEffect(FORZEN.get()));
    }

    public static boolean apply(Entity entity, int ticks, Entity source) {
        Entity e = root(entity);
        if (ticks <= 0 || e.level().isClientSide || !allowed(e)) return false;
        if (e instanceof LivingEntity l) {
            return l.addEffect(new MobEffectInstance(FORZEN.get(), ticks, 0, false, false, true), source);
        }
        e.getPersistentData().putInt(LEFT, ticks);
        start(e);
        return true;
    }

    // Scale only new applications. Saved effects and client packets already carry the final duration.
    public static MobEffectInstance adjustDuration(LivingEntity target, MobEffectInstance effect) {
        if (target.level().isClientSide || effect.getEffect() != FORZEN.get()) return effect;
        var chest = target.getItemBySlot(EquipmentSlot.CHEST);
        int ticks = effect.getDuration();
        if (ticks > 0 && EnchantmentCategory.ARMOR_CHEST.canEnchant(chest.getItem())) {
            int level = chest.getEnchantmentLevel(ForzenEffect.FROST_PROTECTION.get());
            if (level > 0) {
                int tenths = level == 1 ? 7 : level == 2 ? 5 : 3;
                ticks = (int)(((long)ticks * tenths + 9) / 10);
            }
        }
        // Keep potion colour in the bottle, but use our own particles on the entity.
        return new MobEffectInstance(effect.getEffect(), ticks, effect.getAmplifier(),
                effect.isAmbient(), false, effect.showIcon());
    }

    @SubscribeEvent
    public static void applicable(MobEffectEvent.Applicable event) {
        if (event.getEffectInstance().getEffect() == FORZEN.get() && !event.getEntity().level().isClientSide) {
            event.setResult(allowed(event.getEntity()) ? Event.Result.ALLOW
                    : Event.Result.DENY);
        }
    }

    @SubscribeEvent
    public static void melee(LivingDamageEvent event) {
        var source = event.getSource();
        if (event.getAmount() <= 0 || !(source.getEntity() instanceof LivingEntity attacker)
                || source.getDirectEntity() != attacker || attacker.level().isClientSide) return;
        int level = attacker.getMainHandItem().getEnchantmentLevel(ForzenEffect.FROSTBIND.get());
        if (level > 0) apply(event.getEntity(), 20 * level, attacker);
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        Entity e = event.getEntity();
        if (event.getLevel().isClientSide || !e.isAlive()) return;
        if (e instanceof ItemEntity) {
            // Release drops saved frozen by older versions without triggering a thaw burst.
            var data = e.getPersistentData();
            if (data.contains("forzeneffect.vx")) restoreVelocity(e);
            data.remove(AGE);
            data.remove(LEFT);
            data.remove(UNTIL);
            return;
        }
        if (e instanceof LivingEntity l ? l.hasEffect(FORZEN.get()) : e.getPersistentData().getInt(LEFT) > 0) {
            start(e);
        } else {
            long until = e.getPersistentData().getLong(UNTIL);
            ((FrozenFlag)e).forzen$state(until > e.level().getGameTime() ? until : 0L);
        }
    }

    public static void start(Entity e) {
        if (e instanceof ItemEntity || e.level().isClientSide || !e.isAlive() || active(e)) return;
        if (!(e instanceof LivingEntity) && !e.getPersistentData().contains("forzeneffect.vx")) {
            var velocity = e.getDeltaMovement();
            e.getPersistentData().putDouble("forzeneffect.vx", velocity.x);
            e.getPersistentData().putDouble("forzeneffect.vy", velocity.y);
            e.getPersistentData().putDouble("forzeneffect.vz", velocity.z);
        }
        if (e.isPassenger()) e.stopRiding();
        if (e instanceof LivingEntity l) l.stopUsingItem();
        if (e instanceof ServerPlayer p && p.connection != null) {
            if (p.containerMenu != p.inventoryMenu) p.closeContainer();
            p.connection.teleport(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
        }
        e.setDeltaMovement(Vec3.ZERO);
        e.hurtMarked = true;
        ((FrozenFlag)e).forzen$state(FrozenFlag.LOCKED);
    }

    public static long protection(long ticks) {
        return 100L + (ticks + 4L) / 5L;
    }

    public static void finish(Entity e) {
        if (e.level().isClientSide || !((FrozenFlag)e).forzen$isLocked()) return;
        var data = e.getPersistentData();
        long until = e.level().getGameTime() + protection(data.getLong(AGE));
        data.putLong(UNTIL, until);
        data.remove(AGE);
        data.remove(LEFT);
        ((FrozenFlag)e).forzen$state(until);
        if (e.isAlive() && e.level() instanceof ServerLevel level) shatter(level, e);
        restoreVelocity(e);
    }

    private static void restoreVelocity(Entity e) {
        var data = e.getPersistentData();
        if (data.contains("forzeneffect.vx")) {
            e.setDeltaMovement(data.getDouble("forzeneffect.vx"), data.getDouble("forzeneffect.vy"),
                    data.getDouble("forzeneffect.vz"));
            for (String axis : new String[]{"vx","vy","vz"}) data.remove("forzeneffect." + axis);
            e.hurtMarked = true;
        } else e.setDeltaMovement(Vec3.ZERO);
    }

    private static void shatter(ServerLevel level, Entity e) {
        var center = e.getBoundingBox().getCenter();
        float width = e.getBbWidth(), height = e.getBbHeight();
        int count = net.minecraft.util.Mth.clamp((int)(10 + 8 * (width + height)), 12, 72);
        level.sendParticles(ForzenEffect.SHARD.get(), center.x, center.y, center.z, count,
                width * .32, height * .29, width * .32, .12);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.GLASS_BREAK,
                e.getSoundSource(), .85f, .88f + level.random.nextFloat() * .18f);
    }

    // Called at the normal Entity.tick site on both sides, after tickCount and old pose advance.
    public static void tick(Entity e) {
        if (!((FrozenFlag)e).forzen$isLocked()) {
            e.tick();
            return;
        }
        if (!e.isAlive() || (!e.level().isClientSide && e instanceof LivingEntity l && !l.hasEffect(FORZEN.get()))) {
            finish(e);
            e.tick();
            return;
        }
        e.setDeltaMovement(Vec3.ZERO);
        if (!e.level().isClientSide) {
            var data = e.getPersistentData();
            data.putLong(AGE, data.getLong(AGE) + 1);
            if (!(e instanceof LivingEntity)) {
                int left = data.getInt(LEFT) - 1;
                if (left <= 0) finish(e);
                else data.putInt(LEFT, left);
            }
        }
        // Players must keep networking, inventory, damage and status timers ticking.
        if (e instanceof Player) e.tick();
        else if (e instanceof LivingEntity l) l.baseTick();
        if (active(e)) e.setDeltaMovement(Vec3.ZERO);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("forzen").requires(s -> s.hasPermission(2))
            .then(Commands.argument("targets", EntityArgument.entities())
                .then(Commands.argument("seconds", IntegerArgumentType.integer(0, 1000000)).executes(ctx -> {
                    int ticks = IntegerArgumentType.getInteger(ctx, "seconds") * 20;
                    int count = 0;
                    for (Entity target : EntityArgument.getEntities(ctx, "targets")) {
                        Entity e = root(target);
                        if (ticks > 0) {
                            if (apply(e, ticks, ctx.getSource().getEntity())) count++;
                        } else if (active(e)) {
                            if (e instanceof LivingEntity l) {
                                if (l.removeEffect(FORZEN.get())) count++;
                            } else {
                                finish(e);
                                count++;
                            }
                        }
                    }
                    int changed = count;
                    ctx.getSource().sendSuccess(() -> Component.translatable("commands.forzeneffect.changed", changed), true);
                    return count;
                }))));
    }
}

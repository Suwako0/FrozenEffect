package com.suwako.frozeneffect;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import static com.suwako.frozeneffect.FrozenEffect.FROZEN;

public final class Freeze {
    private static final String AGE = "frozeneffect.elapsed";
    private static final String LEFT = "frozeneffect.remaining";
    private static final String UNTIL = "frozeneffect.protectedUntil";

    public static boolean active(Entity e) {
        return e instanceof FrozenFlag f && f.frozen$isLocked() && e.isAlive();
    }

    public static long protectionLeft(Entity e) {
        if (!(e instanceof FrozenFlag f)) return 0;
        long until = f.frozen$state();
        return until > 0 && e.isAlive() ? Math.max(0, until - e.level().getGameTime()) : 0;
    }

    public static Entity root(Entity e) {
        return e instanceof PartEntity<?> part ? part.getParent() : e;
    }

    private static boolean allowed(Entity e) {
        return !(e instanceof ItemEntity) && e.isAlive() && !active(e) && !FreezeConfig.ignores(e.getType())
                && e.getPersistentData().getLong(UNTIL) <= e.level().getGameTime()
                && (!(e instanceof LivingEntity l) || !l.hasEffect(FROZEN));
    }

    public static boolean apply(Entity entity, int ticks, Entity source) {
        Entity e = root(entity);
        if (ticks <= 0 || e.level().isClientSide || !allowed(e)) return false;
        if (e instanceof LivingEntity l) {
            return l.addEffect(new MobEffectInstance(FROZEN, ticks, 0, false, false, true), source);
        }
        e.getPersistentData().putInt(LEFT, ticks);
        start(e);
        return true;
    }

    // Vanilla runs post_attack even for sweep targets that rejected the hit.
    @SubscribeEvent
    public static void onMeleeDamage(LivingDamageEvent.Post event) {
        var target = event.getEntity();
        var source = event.getSource();
        if (target.level().isClientSide || event.getNewDamage() <= 0 || !source.isDirect()
                || !(source.getEntity() instanceof LivingEntity attacker)) return;
        if (!source.is(DamageTypes.PLAYER_ATTACK) && !source.is(DamageTypes.MOB_ATTACK)
                && !source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)) return;
        var weapon = attacker.getMainHandItem();
        if (!weapon.isEnchanted()) return;
        var enchantment = target.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(FrozenEffect.FROSTBIND);
        if (enchantment.isPresent()) {
            int rank = weapon.getEnchantmentLevel(enchantment.get());
            if (rank > 0) apply(target, 20 * rank, attacker);
        }
    }

    // Scale only new applications. Saved effects and client packets already carry the final duration.
    public static MobEffectInstance adjustDuration(LivingEntity target, MobEffectInstance effect) {
        if (target.level().isClientSide || !effect.is(FROZEN) || effect.getDuration() <= 0) return effect;
        var chest = target.getItemBySlot(EquipmentSlot.CHEST);
        if (!chest.is(ItemTags.CHEST_ARMOR_ENCHANTABLE)) return effect;
        var enchantment = target.registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                .getHolder(FrozenEffect.FROST_PROTECTION);
        if (enchantment.isEmpty()) return effect;
        int level = chest.getEnchantmentLevel(enchantment.get());
        if (level <= 0) return effect;
        int tenths = switch (level) {
            case 1 -> 7;
            case 2 -> 5;
            default -> 3;
        };
        int ticks = (int)Math.ceilDiv((long)effect.getDuration() * tenths, 10L);
        return new MobEffectInstance(effect.getEffect(), ticks, effect.getAmplifier(),
                effect.isAmbient(), effect.isVisible(), effect.showIcon());
    }

    @SubscribeEvent
    public static void applicable(MobEffectEvent.Applicable event) {
        if (event.getEffectInstance().is(FROZEN) && !event.getEntity().level().isClientSide) {
            event.setResult(allowed(event.getEntity()) ? MobEffectEvent.Applicable.Result.APPLY
                    : MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
        }
    }

    @SubscribeEvent
    public static void particles(EffectParticleModificationEvent event) {
        if (event.getEffect().is(FROZEN)) event.setVisible(false);
    }

    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        Entity e = event.getEntity();
        if (event.getLevel().isClientSide || !e.isAlive()) return;
        if (e instanceof ItemEntity || FreezeConfig.ignores(e.getType())) {
            clearFreeze(e);
            return;
        }
        if (e instanceof LivingEntity l ? l.hasEffect(FROZEN) : e.getPersistentData().getInt(LEFT) > 0) {
            start(e);
        } else {
            long until = e.getPersistentData().getLong(UNTIL);
            ((FrozenFlag)e).frozen$state(until > e.level().getGameTime() ? until : 0L);
        }
    }

    // Unlock before removing the effect so its removal hook skips the burst and cooldown.
    private static void clearFreeze(Entity e) {
        ((FrozenFlag)e).frozen$state(0L);
        if (e instanceof LivingEntity living && living.hasEffect(FROZEN)) living.removeEffect(FROZEN);
        var data = e.getPersistentData();
        if (data.contains("frozeneffect.vx")) restoreVelocity(e);
        data.remove(AGE);
        data.remove(LEFT);
        data.remove(UNTIL);
    }

    public static void start(Entity e) {
        if (e instanceof ItemEntity || e.level().isClientSide || !e.isAlive() || active(e)) return;
        if (!(e instanceof LivingEntity) && !e.getPersistentData().contains("frozeneffect.vx")) {
            var velocity = e.getDeltaMovement();
            e.getPersistentData().putDouble("frozeneffect.vx", velocity.x);
            e.getPersistentData().putDouble("frozeneffect.vy", velocity.y);
            e.getPersistentData().putDouble("frozeneffect.vz", velocity.z);
        }
        if (e.isPassenger()) e.stopRiding();
        if (e instanceof LivingEntity l) l.stopUsingItem();
        if (e instanceof ServerPlayer p && p.connection != null) {
            if (p.containerMenu != p.inventoryMenu) p.closeContainer();
            p.connection.teleport(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
        }
        e.setDeltaMovement(Vec3.ZERO);
        e.hurtMarked = true;
        ((FrozenFlag)e).frozen$state(FrozenFlag.LOCKED);
    }

    public static long protection(long ticks) {
        // 100 ticks base + ceil(0.5 * freeze duration)
        return 100L + Math.ceilDiv(ticks, 2L);
    }

    public static void finish(Entity e) {
        if (e.level().isClientSide || !((FrozenFlag)e).frozen$isLocked()) return;
        var data = e.getPersistentData();
        long until = e.level().getGameTime() + protection(data.getLong(AGE));
        data.putLong(UNTIL, until);
        data.remove(AGE);
        data.remove(LEFT);
        ((FrozenFlag)e).frozen$state(until);
        if (e.isAlive() && e.level() instanceof ServerLevel level) shatter(level, e);
        restoreVelocity(e);
    }

    private static void restoreVelocity(Entity e) {
        var data = e.getPersistentData();
        if (data.contains("frozeneffect.vx")) {
            e.setDeltaMovement(data.getDouble("frozeneffect.vx"), data.getDouble("frozeneffect.vy"),
                    data.getDouble("frozeneffect.vz"));
            for (String axis : new String[]{"vx","vy","vz"}) data.remove("frozeneffect." + axis);
            e.hurtMarked = true;
        } else e.setDeltaMovement(Vec3.ZERO);
    }

    private static void shatter(ServerLevel level, Entity e) {
        var center = e.getBoundingBox().getCenter();
        float width = e.getBbWidth(), height = e.getBbHeight();
        int count = Math.clamp((int)(10 + 8 * (width + height)), 12, 72);
        level.sendParticles(FrozenEffect.SHARD.get(), center.x, center.y, center.z, count,
                width * .32, height * .29, width * .32, .12);
        level.playSound(null, center.x, center.y, center.z, SoundEvents.GLASS_BREAK,
                e.getSoundSource(), .85f, .88f + level.random.nextFloat() * .18f);
    }

    @SubscribeEvent
    public static void before(EntityTickEvent.Pre event) {
        Entity e = event.getEntity();
        if (!((FrozenFlag)e).frozen$isLocked()) return;
        if (!e.level().isClientSide && FreezeConfig.ignores(e.getType())) {
            clearFreeze(e);
            return;
        }
        if (!e.isAlive() || (!e.level().isClientSide && e instanceof LivingEntity l && !l.hasEffect(FROZEN))) {
            finish(e);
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
        if (e instanceof Player) return;
        event.setCanceled(true);
        // Advance damage, fire, drowning and effect expiry, but skip mob AI and travel.
        if (e instanceof LivingEntity l) {
            l.baseTick();
            e.setDeltaMovement(Vec3.ZERO);
        }
    }

    @SubscribeEvent
    public static void after(EntityTickEvent.Post event) {
        if (active(event.getEntity())) event.getEntity().setDeltaMovement(Vec3.ZERO);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("frozen").requires(s -> s.hasPermission(2))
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
                                if (l.removeEffect(FROZEN)) count++;
                            } else {
                                finish(e);
                                count++;
                            }
                        }
                    }
                    int changed = count;
                    ctx.getSource().sendSuccess(() -> Component.translatable("commands.frozeneffect.changed", changed), true);
                    return count;
                }))));
    }
}

package dev.cosmojar.stellaritypaper.integration;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

public final class DamageSafetyHelper {

    private static final String[] GOD_METADATA_KEYS = {
            "god", "godmode", "invulnerable", "cmi_god", "essentials_god", "admin_god"
    };
    private static final ThreadLocal<Integer> INDIRECT_DAMAGE_DEPTH = ThreadLocal.withInitial(() -> 0);

    private DamageSafetyHelper() {}

    /**
     * Returns true when the current damage call originated from an indirect DoT or ability helper.
     */
    public static boolean isIndirectDamage() {
        return INDIRECT_DAMAGE_DEPTH.get() > 0;
    }

    /**
     * Returns true only for genuine direct melee player attacks (not DoTs, projectiles, sweeps, or abilities).
     */
    public static boolean isDirectMeleeAttack(final EntityDamageByEntityEvent event) {
        if (event == null || isIndirectDamage()) {
            return false;
        }
        if (!(event.getDamager() instanceof Player)) {
            return false;
        }
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
            return false;
        }
        try {
            return event.getDamageSource().getDirectEntity() instanceof Player;
        } catch (final Throwable ignored) {
            return true;
        }
    }

    /**
     * Applies indirect DoT or ability damage attributed to {@code source} without triggering direct-melee handlers.
     */
    public static void damageIndirectly(final LivingEntity target, final double amount, final Entity source) {
        if (target == null || !target.isValid() || target.isDead()) {
            return;
        }
        final int prevDepth = INDIRECT_DAMAGE_DEPTH.get();
        INDIRECT_DAMAGE_DEPTH.set(prevDepth + 1);
        try {
            if (source == null) {
                target.damage(amount);
                return;
            }
            try {
                final DamageSource damageSource = DamageSource.builder(DamageType.GENERIC)
                        .withCausingEntity(source)
                        .build();
                target.damage(amount, damageSource);
            } catch (final Throwable ignored) {
                target.damage(amount, source);
            }
        } finally {
            if (prevDepth <= 0) {
                INDIRECT_DAMAGE_DEPTH.remove();
            } else {
                INDIRECT_DAMAGE_DEPTH.set(prevDepth);
            }
        }
    }

    /**
     * Forwards a non-melee damage event from a boss hitbox to its base entity preserving its DamageSource.
     */
    public static void forwardDamage(final LivingEntity base, final EntityDamageByEntityEvent event) {
        if (base == null || !base.isValid() || base.isDead() || event == null) {
            return;
        }
        final boolean wasIndirect = isIndirectDamage()
                || event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK;
        final int prevDepth = INDIRECT_DAMAGE_DEPTH.get();
        if (wasIndirect) {
            INDIRECT_DAMAGE_DEPTH.set(prevDepth + 1);
        }
        try {
            try {
                base.damage(event.getDamage(), event.getDamageSource());
            } catch (final Throwable ignored) {
                if (event.getDamager() instanceof org.bukkit.entity.Projectile projectile) {
                    base.damage(event.getDamage(), projectile);
                } else {
                    base.damage(event.getDamage(), event.getDamager());
                }
            }
        } finally {
            if (wasIndirect) {
                if (prevDepth <= 0) {
                    INDIRECT_DAMAGE_DEPTH.remove();
                } else {
                    INDIRECT_DAMAGE_DEPTH.set(prevDepth);
                }
            }
        }
    }

    /**
     * Checks whether the player can be damaged by a boss or mob.
     * Returns false if the player is in Creative/Spectator, is invulnerable,
     * has god mode active (Essentials, metadata, etc.), or is protected by
     * WorldGuard (mob-damage deny, invincibility allow).
     *
     * @param player the victim player
     * @param damager the damager entity (e.g. boss), can be null
     * @return true if the player can be damaged, false if they are immune
     */
    public static boolean canDamage(final Player player, final Entity damager) {
        if (player == null || !player.isOnline() || player.isDead()) {
            return false;
        }

        if (player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) {
            return false;
        }

        if (player.isInvulnerable()) {
            return false;
        }

        if (hasGodMetadata(player)) {
            return false;
        }

        if (isEssentialsGodMode(player)) {
            return false;
        }

        final Location loc = player.getLocation();
        if (WorldGuardHook.isEnabled() && !WorldGuardHook.canTakeMobDamage(player, loc)) {
            return false;
        }

        return true;
    }

    /**
     * Checks if the player has any god-mode metadata flag set to true.
     */
    public static boolean hasGodMetadata(final Player player) {
        for (final String key : GOD_METADATA_KEYS) {
            if (player.hasMetadata(key)) {
                for (final org.bukkit.metadata.MetadataValue meta : player.getMetadata(key)) {
                    if (meta.asBoolean()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Checks if Essentials / EssentialsX has god mode enabled for the player.
     */
    public static boolean isEssentialsGodMode(final Player player) {
        try {
            final Plugin essPlugin = Bukkit.getPluginManager().getPlugin("Essentials");
            if (essPlugin == null || !essPlugin.isEnabled()) {
                return false;
            }
            final Method getUserMethod = essPlugin.getClass().getMethod("getUser", Player.class);
            final Object user = getUserMethod.invoke(essPlugin, player);
            if (user != null) {
                final Method isGodMethod = user.getClass().getMethod("isGodModeEnabled");
                final Object result = isGodMethod.invoke(user);
                if (result instanceof Boolean b && b) {
                    return true;
                }
            }
        } catch (final Throwable ignored) {
        }
        return false;
    }
}

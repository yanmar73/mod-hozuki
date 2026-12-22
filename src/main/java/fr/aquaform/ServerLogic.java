package fr.aquaform;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerFlyableFallEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Règles de jeu. Une partie (modificateurs, taille) tourne aussi côté client. */
public final class ServerLogic {
    private static final ResourceLocation MODIFIER = ResourceLocation.fromNamespaceAndPath(AquaForm.ID, "liquid");

    static void toggle(ServerPlayer player) {
        LiquidState state = player.getData(AquaForm.STATE);
        if (!player.isAlive() || player.isSpectator()) return;

        if (state.phase() == LiquidState.Phase.HUMAN) {
            if (player.isPassenger() || player.isSleeping() || player.isFallFlying()) return;
            state.set(LiquidState.Phase.LIQUEFYING, 0);
            play(player, SoundEvents.BUCKET_EMPTY, 0.8f);
        } else if (state.phase() == LiquidState.Phase.LIQUID) {
            var standing = EntityType.PLAYER.getDimensions().makeBoundingBox(player.position()).deflate(1.0E-7);
            if (!player.level().noCollision(player, standing)) {
                player.displayClientMessage(Component.translatable("aquaform.no_room"), true);
                return;
            }
            state.set(LiquidState.Phase.REFORMING, 0);
            play(player, SoundEvents.BUCKET_FILL, 0.7f);
        } else {
            return; // transformation en cours
        }
        applyModifiers(player);
        player.refreshDimensions();
        sync(player);
    }

    static void toggleSemi(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        LiquidState state = player.getData(AquaForm.STATE);
        state.setSemi(!state.semi());
        player.displayClientMessage(Component.translatable(state.semi() ? "aquaform.semi_on" : "aquaform.semi_off"), true);
        play(player, state.semi() ? SoundEvents.BUCKET_EMPTY : SoundEvents.BUCKET_FILL, 1.5f);
        applyModifiers(player);
        player.refreshDimensions();
        sync(player);
    }

    /** Sous forme semi-liquide, l'eau absorbe 30 % des dégâts. */
    static void incomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player player && player.getData(AquaForm.STATE).isSemi()
                && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setAmount(event.getAmount() * 0.7f);
        }
    }

    /** Liquéfie la zone touchée, seulement quand des dégâts ont vraiment été reçus. */
    static void damaged(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.getData(AquaForm.STATE).isSemi()) return;
        if (event.getNewDamage() <= 0) return;
        DamageSource source = event.getSource();
        float power = Math.min(1f, event.getNewDamage() / 8f);
        Entity direct = source.getDirectEntity();

        if (direct instanceof Projectile projectile) {
            hitByProjectile(player, projectile, power);
        } else if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            splash(player, false, 0, 18, 2, 1f);
            splash(player, false, -6, 18, 0, power);
            splash(player, false, 6, 18, 0, power);
            splash(player, false, 0, 6, 0, power);
        } else if (direct instanceof LivingEntity) {
            hitByMelee(player, direct, power);
        } else if (source.is(DamageTypes.CACTUS) || source.is(DamageTypes.SWEET_BERRY_BUSH)) {
            splash(player, false, 0, 6, 2, 0.1f);
        }
    }

    private static void hitByProjectile(ServerPlayer player, Projectile projectile, float power) {
        Vec3 from = body(player, projectile.position().subtract(player.position()));
        Vec3 way = projectile.getDeltaMovement().yRot(player.yBodyRot * Mth.DEG_TO_RAD);
        float[] at = HitZone.projectile((float) from.x, (float) from.y, (float) from.z,
                (float) way.x, (float) way.y, (float) way.z);
        splash(player, false, at[0], at[1], at[2], power);
    }

    /** Corps à corps : surtout le torse, et le bras tourné vers l'attaquant. */
    private static void hitByMelee(ServerPlayer player, Entity attacker, float power) {
        Vec3 from = body(player, attacker.position().subtract(player.position()));
        float arm = from.x > 2 ? 6 : from.x < -2 ? -6 : player.getRandom().nextBoolean() ? 6 : -6;
        float front = from.z < 0 ? -2 : 2;
        splash(player, false, arm * 0.2f, 17 + player.getRandom().nextFloat() * 4, front, power);
        splash(player, false, arm, 15 + player.getRandom().nextFloat() * 6, 0, power * 0.6f);
    }

    /** En créatif il n'y a pas de dégâts : l'impact d'un projectile est montré quand même. */
    static void projectileImpact(ProjectileImpactEvent event) {
        if (event.getRayTraceResult() instanceof EntityHitResult hit && hit.getEntity() instanceof ServerPlayer player
                && player.isCreative() && player.getData(AquaForm.STATE).isSemi()) {
            hitByProjectile(player, event.getProjectile(), 0.6f);
        }
    }

    /** Décalage monde converti dans le repère du corps, en pixels de modèle. */
    private static Vec3 body(Player player, Vec3 offset) {
        Vec3 local = offset.yRot(player.yBodyRot * Mth.DEG_TO_RAD);
        double pixel = 0.9375 / 16;
        return new Vec3(local.x / pixel, local.y / player.getBbHeight() * 32, local.z / pixel);
    }

    /** Atterrissage : rien sous 15 blocs, les pieds jusqu'à 30, au-delà les jambes éclatent. */
    private static void land(Player player, float distance) {
        if (!(player instanceof ServerPlayer serverPlayer) || distance <= 15f) return;
        LiquidState state = player.getData(AquaForm.STATE);
        if (!state.isSemi()) return;
        if (distance > 30f) {
            state.startCollapse();
            applyModifiers(player);
            player.refreshDimensions();
            splash(serverPlayer, true, 0, 0, 0, LiquidState.BURST_POWER);
        } else {
            splash(serverPlayer, true, 0, 0, 0, (distance - 15f) / 15f);
        }
    }

    static void flyableFall(PlayerFlyableFallEvent event) {
        land(event.getEntity(), event.getDistance()); // mode créatif
    }

    private static void splash(ServerPlayer player, boolean landing, float x, float y, float z, float power) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                new Network.Splash(player.getId(), landing, x, y, z, power));
        play(player, power > 0.4f ? SoundEvents.PLAYER_SPLASH_HIGH_SPEED : SoundEvents.PLAYER_SPLASH, 1.3f - 0.4f * power);
    }

    static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            applyModifiers(player);
            sync(player);
        }
    }

    static void playerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        LiquidState state = player.getData(AquaForm.STATE);
        if (state.collapsing()) {
            boolean over = state.tickCollapse();
            if (over || state.collapse() == LiquidState.LEGS_BACK) applyModifiers(player);
            player.refreshDimensions();
        }
        if (state.isHuman()) return;

        boolean changing = state.phase() != LiquidState.Phase.LIQUID;
        if (state.tick()) {
            applyModifiers(player);
            if (player instanceof ServerPlayer serverPlayer) sync(serverPlayer);
        }
        if (changing) player.refreshDimensions(); // la vue suit la taille
        player.setSprinting(false);

        if (!player.level().isClientSide && !state.isHuman()) {
            player.setAirSupply(player.getMaxAirSupply()); // l'eau ne se noie pas
            boolean moving = state.phase() == LiquidState.Phase.LIQUID
                    && player.getKnownMovement().horizontalDistanceSqr() > 1.0E-4;
            if (moving && player.tickCount % 12 == 0) play(player, SoundEvents.PLAYER_SWIM, 1.4f);
        }
    }

    /** Immobile pendant les transformations ; lent, sans saut et capable de monter un bloc en flaque. */
    static void applyModifiers(Player player) {
        LiquidState.Phase phase = player.getData(AquaForm.STATE).phase();
        boolean human = phase == LiquidState.Phase.HUMAN;
        boolean puddle = phase == LiquidState.Phase.LIQUID;
        boolean legsGone = player.getData(AquaForm.STATE).legsGone();
        set(player, Attributes.MOVEMENT_SPEED, human ? (legsGone ? -0.7 : 0) : puddle ? -0.2 : -1,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        set(player, Attributes.JUMP_STRENGTH, human && !legsGone ? 0 : -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        set(player, Attributes.STEP_HEIGHT, puddle ? 0.45 : 0, AttributeModifier.Operation.ADD_VALUE);
        boolean semi = player.getData(AquaForm.STATE).isSemi();
        set(player, NeoForgeMod.SWIM_SPEED, semi ? 0.8 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    private static void set(Player player, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(MODIFIER);
        if (amount != 0) instance.addTransientModifier(new AttributeModifier(MODIFIER, amount, operation));
    }

    static void size(EntityEvent.Size event) {
        if (!(event.getEntity() instanceof Player player) || !player.hasData(AquaForm.STATE)) return;
        LiquidState state = player.getData(AquaForm.STATE);
        if (state.isHuman() && !state.collapsing()) return;
        float height = state.height();
        event.setNewSize(EntityDimensions.scalable(height < 0.6f ? 0.8f : 0.6f, height).withEyeHeight(height * 0.9f));
    }

    static void fall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!player.getData(AquaForm.STATE).isHuman()) event.setCanceled(true);
        else land(player, event.getDistance());
    }

    static void attack(AttackEntityEvent event) {
        if (!event.getEntity().getData(AquaForm.STATE).isHuman()) {
            event.setCanceled(true);
        } else if (event.getTarget() instanceof ServerPlayer target && target.isCreative()
                && target.getData(AquaForm.STATE).isSemi()) {
            hitByMelee(target, event.getEntity(), 0.6f);
        }
    }

    static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof Player target && event.getEntity() instanceof ServerPlayer watcher) {
            PacketDistributor.sendToPlayer(watcher, Network.Sync.of(target));
        }
    }

    private static void sync(ServerPlayer player) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, Network.Sync.of(player));
    }

    private static void play(Player player, SoundEvent sound, float pitch) {
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 0.7f, pitch);
    }
}

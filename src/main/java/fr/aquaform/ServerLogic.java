package fr.aquaform;

import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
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

    static void playerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        LiquidState state = player.getData(AquaForm.STATE);
        if (state.isHuman()) return;

        if (state.tick()) {
            applyModifiers(player);
            player.refreshDimensions();
            if (player instanceof ServerPlayer serverPlayer) sync(serverPlayer);
        }
        player.setSprinting(false);

        if (player.level() instanceof ServerLevel level && !state.isHuman()) {
            player.setAirSupply(player.getMaxAirSupply()); // l'eau ne se noie pas
            boolean changing = state.phase() != LiquidState.Phase.LIQUID;
            boolean moving = player.getKnownMovement().horizontalDistanceSqr() > 1.0E-4;
            if (changing || (moving && player.tickCount % 3 == 0)) {
                level.sendParticles(ParticleTypes.SPLASH, player.getX(), player.getY() + 0.15, player.getZ(),
                        changing ? 6 : 3, 0.3, 0.05, 0.3, 0.02);
            }
            if (moving && player.tickCount % 12 == 0) play(player, SoundEvents.PLAYER_SWIM, 1.4f);
        }
    }

    /** Immobile pendant les transformations ; lent, sans saut et capable de monter un bloc en flaque. */
    static void applyModifiers(Player player) {
        LiquidState.Phase phase = player.getData(AquaForm.STATE).phase();
        boolean human = phase == LiquidState.Phase.HUMAN;
        boolean puddle = phase == LiquidState.Phase.LIQUID;
        set(player, Attributes.MOVEMENT_SPEED, human ? 0 : puddle ? -0.2 : -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        set(player, Attributes.JUMP_STRENGTH, human ? 0 : -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        set(player, Attributes.STEP_HEIGHT, puddle ? 0.45 : 0, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void set(Player player, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(MODIFIER);
        if (amount != 0) instance.addTransientModifier(new AttributeModifier(MODIFIER, amount, operation));
    }

    static void size(EntityEvent.Size event) {
        if (event.getEntity() instanceof Player player && player.hasData(AquaForm.STATE)
                && !player.getData(AquaForm.STATE).isHuman()) {
            event.setNewSize(EntityDimensions.scalable(0.8f, 0.35f).withEyeHeight(0.3f));
        }
    }

    static void fall(LivingFallEvent event) {
        if (event.getEntity() instanceof Player player && !player.getData(AquaForm.STATE).isHuman()) {
            event.setCanceled(true);
        }
    }

    static void attack(AttackEntityEvent event) {
        if (!event.getEntity().getData(AquaForm.STATE).isHuman()) event.setCanceled(true);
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

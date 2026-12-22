package fr.aquaform;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Network {
    /** Client vers serveur : le joueur a appuyé sur la touche. */
    public record Toggle() implements CustomPacketPayload {
        public static final Toggle INSTANCE = new Toggle();
        public static final Type<Toggle> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AquaForm.ID, "toggle"));
        public static final StreamCodec<ByteBuf, Toggle> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<Toggle> type() { return TYPE; }
    }

    /** Client vers serveur : activer ou couper la semi-liquéfaction. */
    public record ToggleSemi() implements CustomPacketPayload {
        public static final ToggleSemi INSTANCE = new ToggleSemi();
        public static final Type<ToggleSemi> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AquaForm.ID, "toggle_semi"));
        public static final StreamCodec<ByteBuf, ToggleSemi> CODEC = StreamCodec.unit(INSTANCE);

        @Override
        public Type<ToggleSemi> type() { return TYPE; }
    }

    /** Serveur vers clients : éclaboussure sur un joueur semi-liquide. */
    public record Splash(int entityId, boolean landing, float x, float y, float z, float power)
            implements CustomPacketPayload {
        public static final Type<Splash> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AquaForm.ID, "splash"));
        public static final StreamCodec<ByteBuf, Splash> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Splash::entityId,
                ByteBufCodecs.BOOL, Splash::landing,
                ByteBufCodecs.FLOAT, Splash::x,
                ByteBufCodecs.FLOAT, Splash::y,
                ByteBufCodecs.FLOAT, Splash::z,
                ByteBufCodecs.FLOAT, Splash::power,
                Splash::new);

        @Override
        public Type<Splash> type() { return TYPE; }
    }

    /** Serveur vers clients : état d'un joueur. */
    public record Sync(int entityId, int phase, int ticks, boolean semi) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AquaForm.ID, "sync"));
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Sync::entityId,
                ByteBufCodecs.VAR_INT, Sync::phase,
                ByteBufCodecs.VAR_INT, Sync::ticks,
                ByteBufCodecs.BOOL, Sync::semi,
                Sync::new);

        public static Sync of(Player player) {
            LiquidState state = player.getData(AquaForm.STATE);
            return new Sync(player.getId(), state.phase().ordinal(), state.ticks(), state.semi());
        }

        @Override
        public Type<Sync> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");
        registrar.playToServer(Toggle.TYPE, Toggle.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) ServerLogic.toggle(player);
        }));
        registrar.playToServer(ToggleSemi.TYPE, ToggleSemi.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) ServerLogic.toggleSemi(player);
        }));
        registrar.playToClient(Splash.TYPE, Splash.CODEC, (payload, context) -> context.enqueueWork(() -> {
            Entity entity = context.player().level().getEntity(payload.entityId());
            if (entity instanceof Player player) {
                if (payload.landing() && payload.power() >= LiquidState.BURST_POWER) {
                    player.getData(AquaForm.STATE).startCollapse();
                    ServerLogic.applyModifiers(player);
                    player.refreshDimensions();
                }
                player.getData(AquaForm.STATE).addHit(new LiquidState.Hit(payload.landing(),
                        payload.x(), payload.y(), payload.z(), payload.power(), player.tickCount));
            }
        }));
        registrar.playToClient(Sync.TYPE, Sync.CODEC, (payload, context) -> context.enqueueWork(() -> {
            Entity entity = context.player().level().getEntity(payload.entityId());
            if (entity instanceof Player player) {
                LiquidState state = player.getData(AquaForm.STATE);
                state.set(LiquidState.Phase.values()[payload.phase()], payload.ticks());
                state.setSemi(payload.semi());
                ServerLogic.applyModifiers(player);
                player.refreshDimensions();
            }
        }));
    }
}

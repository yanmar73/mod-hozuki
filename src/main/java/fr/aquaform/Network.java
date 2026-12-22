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

    /** Serveur vers clients : état d'un joueur. */
    public record Sync(int entityId, int phase, int ticks) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AquaForm.ID, "sync"));
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Sync::entityId,
                ByteBufCodecs.VAR_INT, Sync::phase,
                ByteBufCodecs.VAR_INT, Sync::ticks,
                Sync::new);

        public static Sync of(Player player) {
            LiquidState state = player.getData(AquaForm.STATE);
            return new Sync(player.getId(), state.phase().ordinal(), state.ticks());
        }

        @Override
        public Type<Sync> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(Toggle.TYPE, Toggle.CODEC, (payload, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) ServerLogic.toggle(player);
        }));
        registrar.playToClient(Sync.TYPE, Sync.CODEC, (payload, context) -> context.enqueueWork(() -> {
            Entity entity = context.player().level().getEntity(payload.entityId());
            if (entity instanceof Player player) {
                player.getData(AquaForm.STATE).set(LiquidState.Phase.values()[payload.phase()], payload.ticks());
                ServerLogic.applyModifiers(player);
                player.refreshDimensions();
            }
        }));
    }
}

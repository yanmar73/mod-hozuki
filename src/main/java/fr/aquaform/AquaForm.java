package fr.aquaform;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

@Mod(AquaForm.ID)
public final class AquaForm {
    public static final String ID = "aquaform";

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ID);

    /** Non sauvegardé : on redevient humain après une mort ou une reconnexion. */
    public static final Supplier<AttachmentType<LiquidState>> STATE =
            ATTACHMENTS.register("state", () -> AttachmentType.builder(() -> new LiquidState()).build());

    public AquaForm(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        modBus.addListener(Network::register);
        NeoForge.EVENT_BUS.addListener(ServerLogic::playerTick);
        NeoForge.EVENT_BUS.addListener(ServerLogic::size);
        NeoForge.EVENT_BUS.addListener(ServerLogic::fall);
        NeoForge.EVENT_BUS.addListener(ServerLogic::flyableFall);
        NeoForge.EVENT_BUS.addListener(ServerLogic::incomingDamage);
        NeoForge.EVENT_BUS.addListener(ServerLogic::damaged);
        NeoForge.EVENT_BUS.addListener(ServerLogic::projectileImpact);
        NeoForge.EVENT_BUS.addListener(ServerLogic::changedDimension);
        NeoForge.EVENT_BUS.addListener(ServerLogic::attack);
        NeoForge.EVENT_BUS.addListener(ServerLogic::startTracking);
    }
}

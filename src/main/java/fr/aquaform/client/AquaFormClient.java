package fr.aquaform.client;

import com.mojang.blaze3d.platform.InputConstants;
import fr.aquaform.AquaForm;
import fr.aquaform.LiquidState;
import fr.aquaform.Network;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@Mod(value = AquaForm.ID, dist = Dist.CLIENT)
public final class AquaFormClient {
    private static final KeyMapping TOGGLE = new KeyMapping("key.aquaform.toggle",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.aquaform");

    /** Vue à restaurer après la transformation. */
    private CameraType previousCamera;

    public AquaFormClient(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent event) -> event.register(TOGGLE));
        NeoForge.EVENT_BUS.addListener(this::clientTick);
        NeoForge.EVENT_BUS.addListener(this::renderPlayer);
        NeoForge.EVENT_BUS.addListener(this::renderHand);
        NeoForge.EVENT_BUS.addListener(this::interaction);
    }

    private static boolean localIsHuman() {
        var player = Minecraft.getInstance().player;
        return player == null || player.getData(AquaForm.STATE).isHuman();
    }

    private void clientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (TOGGLE.consumeClick()) {
            if (mc.player != null && mc.screen == null) PacketDistributor.sendToServer(Network.Toggle.INSTANCE);
        }
        if (mc.player == null) {
            previousCamera = null;
            return;
        }
        // en vue subjective on ne verrait rien : on passe en troisième personne le temps de la forme liquide
        if (!localIsHuman()) {
            if (previousCamera == null) {
                previousCamera = mc.options.getCameraType();
                if (previousCamera.isFirstPerson()) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        } else if (previousCamera != null) {
            mc.options.setCameraType(previousCamera);
            previousCamera = null;
        }
    }

    private void renderPlayer(RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) return;
        LiquidState state = player.getData(AquaForm.STATE);
        if (state.isHuman()) return;
        event.setCanceled(true);
        if (!player.isInvisible()) {
            LiquidRenderer.render(player, state, event.getPoseStack(), event.getMultiBufferSource(),
                    event.getPackedLight(), event.getPartialTick());
        }
    }

    private void renderHand(RenderHandEvent event) {
        if (!localIsHuman()) event.setCanceled(true);
    }

    private void interaction(InputEvent.InteractionKeyMappingTriggered event) {
        if (!localIsHuman()) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }
}

package fr.detectionbox;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = DetectionBoxMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class ClientSetup {
    static final KeyMapping TOGGLE = new KeyMapping("key.detectionbox.toggle",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.detectionbox");

    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @SubscribeEvent
    public static void layers(EntityRenderersEvent.AddLayers event) {
        for (String skin : event.getSkins()) {
            LivingEntityRenderer renderer = event.getSkin(skin);
            if (renderer != null) renderer.addLayer(new Skeletons.CaptureLayer<>(renderer));
        }
        for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES.getValues()) {
            if (type == EntityType.PLAYER) continue;
            LivingEntityRenderer renderer = event.getRenderer((EntityType) type);
            if (renderer != null) renderer.addLayer(new Skeletons.CaptureLayer<>(renderer));
        }
    }

    static void registerConfigScreen() {
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new ConfigScreen(parent)));
    }

    @SubscribeEvent
    public static void overlays(RegisterGuiOverlaysEvent event) {
        // Sous le reste du HUD : la barre d'objets et le chat restent lisibles.
        event.registerBelowAll("boxes", BoxRenderer::render);
    }
}

package fr.detectionbox;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(DetectionBoxMod.MODID)
public class DetectionBoxMod {
    public static final String MODID = "detectionbox";

    public DetectionBoxMod() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, Config.SPEC);
        if (FMLEnvironment.dist == Dist.CLIENT) ClientSetup.registerConfigScreen();
    }
}

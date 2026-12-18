package com.example.persistentfog;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * Clase principal. El mod es solo de cliente: en un servidor dedicado no registra nada.
 * El manejador de eventos ({@link FogColorHandler}) se registra solo en cliente mediante
 * {@code @Mod.EventBusSubscriber(value = Dist.CLIENT)}.
 */
@Mod(PersistentFog.MODID)
public class PersistentFog {
    public static final String MODID = "persistentfog";

    public PersistentFog(FMLJavaModLoadingContext context) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            context.registerConfig(ModConfig.Type.CLIENT, PersistentFogConfig.SPEC);
        }
    }
}

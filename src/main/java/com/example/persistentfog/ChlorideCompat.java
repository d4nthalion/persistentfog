package com.example.persistentfog;

import java.lang.reflect.Field;

import com.mojang.logging.LogUtils;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;

/**
 * Detecta si Chloride está sustituyendo el color de la niebla por el color del cielo.
 *
 * <p>Con la opción "Banda Azul del Mundo" desactivada ({@code blueBand = false}), Chloride envuelve
 * {@code CubicSampler.gaussianSampleVec3} en {@code FogRenderer.setupColor} y, en dimensiones con luz
 * del cielo, devuelve {@code level.getSkyColor(...)} en lugar del color de niebla del bioma. El cielo
 * se multiplica por el brillo sin mínimo, así que a medianoche vale 0 y no se puede recuperar dividiendo.
 *
 * <p>Se lee por reflexión para no depender de Chloride: si no está instalado, o cambia su código,
 * simplemente se considera que no sustituye nada.
 */
final class ChlorideCompat {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String CONFIG_CLASS = "me.srrapero720.chloride.ChlorideConfig";

    private static boolean initialized;
    private static Field worldField;
    private static Field fogField;
    private static Field blueBandField;

    private ChlorideCompat() {
    }

    /** true si Chloride está reemplazando el color de la niebla por el del cielo en este nivel. */
    static boolean replacesFogWithSky(ClientLevel level) {
        if (!level.dimensionType().hasSkyLight()) {
            return false;
        }
        if (!initialized) {
            initialize();
        }
        if (blueBandField == null) {
            return false;
        }
        try {
            Object world = worldField.get(null);
            Object fog = world == null ? null : fogField.get(world);
            return fog != null && !blueBandField.getBoolean(fog);
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("Could not read Chloride config; ignoring its blue band option", e);
            blueBandField = null;
            return false;
        }
    }

    private static void initialize() {
        initialized = true;
        if (!ModList.get().isLoaded("chloride")) {
            return;
        }
        try {
            Class<?> config = Class.forName(CONFIG_CLASS);
            worldField = config.getField("world");
            fogField = worldField.getType().getField("fog");
            blueBandField = fogField.getType().getField("blueBand");
            LOGGER.info("Chloride detected: its blue band option will be taken into account");
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("Chloride is installed but its config was not recognized; ignoring its blue band option", e);
            blueBandField = null;
        }
    }
}

package com.example.persistentfog;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;

/** Configuración de cliente: config/persistentfog-client.toml */
public final class PersistentFogConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue ENABLED;
    public static final ForgeConfigSpec.DoubleValue NIGHT_FOG_STRENGTH;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> AFFECTED_DIMENSIONS;

    private static List<? extends String> cachedSource;
    private static Set<String> cachedDimensions = Set.of();

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        ENABLED = builder
                .comment("Activa o desactiva el mod sin tener que quitarlo.",
                        "Con false la niebla se comporta exactamente como en vanilla.")
                .define("enabled", true);

        NIGHT_FOG_STRENGTH = builder
                .comment("Cuánto se deshace el oscurecimiento nocturno del color de la niebla.",
                        "0.0 = comportamiento de vanilla (de noche la niebla queda casi negra).",
                        "1.0 = la niebla tiene de noche exactamente el mismo color que a mediodía.",
                        "Valores intermedios mezclan ambos. Por defecto 0.6.",
                        "Se puede cambiar con el juego abierto: el cambio se aplica al guardar este archivo.")
                .defineInRange("nightFogStrength", 0.6D, 0.0D, 1.0D);

        AFFECTED_DIMENSIONS = builder
                .comment("Dimensiones en las que se corrige el color de la niebla (ids como \"minecraft:overworld\").",
                        "El Nether y el End no tienen ciclo de día y noche en la niebla y no hace falta añadirlos.")
                .defineListAllowEmpty("affectedDimensions", List.of("minecraft:overworld"),
                        o -> o instanceof String s && ResourceLocation.tryParse(s) != null);

        SPEC = builder.build();
    }

    private PersistentFogConfig() {
    }

    /** Devuelve las dimensiones configuradas; se recalcula solo cuando cambia la lista del config. */
    public static Set<String> affectedDimensions() {
        List<? extends String> source = AFFECTED_DIMENSIONS.get();
        if (source != cachedSource) {
            cachedDimensions = source.stream().map(String::trim).collect(Collectors.toUnmodifiableSet());
            cachedSource = source;
        }
        return cachedDimensions;
    }
}

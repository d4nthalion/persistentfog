package com.example.persistentfog;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.CubicSampler;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Deshace el oscurecimiento nocturno que vanilla aplica al color de la niebla.
 *
 * <p><b>Caso normal.</b> En 1.20.1, {@code FogRenderer.setupColor} calcula
 * {@code brightness = clamp(cos(timeOfDay * 2π) * 2 + 0.5, 0, 1)} y pasa el color del bioma por
 * {@code DimensionSpecialEffects.getBrightnessDependentFogColor(color, brightness)}; en el Overworld
 * eso multiplica rojo y verde por {@code brightness * 0.94 + 0.06} y azul por
 * {@code brightness * 0.91 + 0.09}. Polytone, cuando usa su {@code fog_colormap} de dimensión,
 * aplica esa misma función con el mismo brillo, así que se divide por ese factor. Además vanilla
 * mezcla en la niebla una parte del color del cielo, que de noche es negro; esa parte se sustituye
 * por la del cielo de día para que, con fuerza 1, el color sea exactamente el de mediodía. El factor
 * se obtiene preguntando a los efectos de la dimensión qué multiplicador aplican ahora frente a
 * pleno día, de modo que una dimensión sin ciclo (como el End) da factor 1 y no se toca.
 *
 * <p><b>Chloride con la banda azul desactivada.</b> Chloride sustituye el color de la niebla por el
 * color del cielo, que se multiplica por {@code brightness} sin mínimo: a medianoche es 0 y dividir no
 * sirve. En ese caso se calcula directamente el color del cielo a pleno día (con el {@code sky_color}
 * de los biomas, que incluye lo que cambie Polytone, y la lluvia actual) y se le aplica el mismo
 * oscurecimiento por profundidad que vanilla aplica después.
 *
 * <p>Prioridad {@link EventPriority#LOW}: Polytone y Chloride cambian el color mediante mixins antes
 * de que se lance el evento, así que se ven con cualquier prioridad; con LOW vemos también lo que hayan
 * ajustado otros mods con la prioridad normal, y dejamos LOWEST libre para los que quieran tener la
 * última palabra.
 */
@Mod.EventBusSubscriber(modid = PersistentFog.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class FogColorHandler {
    /** Por encima de esto se considera que es de día y no se hace nada. */
    private static final float DAYLIGHT_THRESHOLD = 0.999F;
    /** Mínimo del factor para no dividir por cero (vanilla nunca baja de 0.06). */
    private static final float MIN_FACTOR = 0.02F;
    private static final Vec3 WHITE = new Vec3(1.0D, 1.0D, 1.0D);

    private FogColorHandler() {
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        if (!PersistentFogConfig.ENABLED.get()) {
            return;
        }
        float strength = PersistentFogConfig.NIGHT_FOG_STRENGTH.get().floatValue();
        if (strength <= 0.0F) {
            return;
        }

        Camera camera = event.getCamera();
        if (camera.getFluidInCamera() != FogType.NONE) {
            return;
        }

        ClientLevel level = Minecraft.getInstance().level;
        if (level == null
                || !PersistentFogConfig.affectedDimensions().contains(level.dimension().location().toString())) {
            return;
        }

        float partialTick = (float) event.getPartialTick();
        Entity entity = camera.getEntity();
        if (entity instanceof LivingEntity living) {
            if (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS)) {
                return;
            }
            // La visión nocturna ya aclara la niebla en vanilla; se reduce nuestra corrección en la
            // misma medida para no acabar con una niebla blanca.
            if (living.hasEffect(MobEffects.NIGHT_VISION)) {
                strength *= 1.0F - GameRenderer.getNightVisionScale(living, partialTick);
                if (strength <= 0.0F) {
                    return;
                }
            }
        }

        float brightness = Mth.clamp(
                Mth.cos(level.getTimeOfDay(partialTick) * ((float) Math.PI * 2.0F)) * 2.0F + 0.5F, 0.0F, 1.0F);

        if (ChlorideCompat.replacesFogWithSky(level)) {
            restoreSkyBasedFog(event, level, camera, partialTick, brightness, strength);
        } else {
            restoreFogFactor(event, level, camera, partialTick, brightness, strength);
        }
    }

    /**
     * Caso normal. Vanilla calcula {@code c = P * (B * k * (1 - s) + skyNow * s)}, con {@code B} el color
     * de niebla del bioma, {@code k} el factor de brillo, {@code s} la parte del cielo que se mezcla según
     * la distancia de renderizado y {@code P} el oscurecimiento por profundidad. El color de pleno día es
     * {@code P * (B * (1 - s) + skyDay * s)}, que se puede escribir como
     * {@code c / k + P * s * (skyDay - skyNow / k)}: se divide por el factor y se cambia la parte del
     * cielo nocturno por la del cielo de día, así que con fuerza 1 el color es el de mediodía.
     */
    private static void restoreFogFactor(ViewportEvent.ComputeFogColor event, ClientLevel level, Camera camera,
                                         float partialTick, float brightness, float strength) {
        DimensionSpecialEffects effects = level.effects();
        Vec3 now = effects.getBrightnessDependentFogColor(WHITE, brightness);
        Vec3 day = effects.getBrightnessDependentFogColor(WHITE, 1.0F);
        float factorR = Math.max(relativeFactor(now.x, day.x), MIN_FACTOR);
        float factorG = Math.max(relativeFactor(now.y, day.y), MIN_FACTOR);
        float factorB = Math.max(relativeFactor(now.z, day.z), MIN_FACTOR);
        if (factorR >= DAYLIGHT_THRESHOLD && factorG >= DAYLIGHT_THRESHOLD && factorB >= DAYLIGHT_THRESHOLD) {
            return;
        }

        Vec3 skyNow = level.getSkyColor(camera.getPosition(), partialTick);
        Vec3 skyDay = daylightSkyColor(level, camera.getPosition(), partialTick);
        float skyShare = skyShare() * depthDarkening(level, camera);

        event.setRed(blend(event.getRed(),
                event.getRed() / factorR + skyShare * ((float) skyDay.x - (float) skyNow.x / factorR), strength));
        event.setGreen(blend(event.getGreen(),
                event.getGreen() / factorG + skyShare * ((float) skyDay.y - (float) skyNow.y / factorG), strength));
        event.setBlue(blend(event.getBlue(),
                event.getBlue() / factorB + skyShare * ((float) skyDay.z - (float) skyNow.z / factorB), strength));
    }

    /** Parte del color del cielo que vanilla mezcla en la niebla según la distancia de renderizado. */
    private static float skyShare() {
        int renderDistance = Minecraft.getInstance().options.getEffectiveRenderDistance();
        float f = 0.25F + 0.75F * renderDistance / 32.0F;
        return 1.0F - (float) Math.pow(f, 0.25D);
    }

    /** Chloride sin banda azul: la niebla es el cielo, así que se reconstruye el cielo de pleno día. */
    private static void restoreSkyBasedFog(ViewportEvent.ComputeFogColor event, ClientLevel level, Camera camera,
                                           float partialTick, float brightness, float strength) {
        if (brightness >= DAYLIGHT_THRESHOLD) {
            return;
        }
        Vec3 sky = daylightSkyColor(level, camera.getPosition(), partialTick);
        float depth = depthDarkening(level, camera);

        event.setRed(blend(event.getRed(), (float) sky.x * depth, strength));
        event.setGreen(blend(event.getGreen(), (float) sky.y * depth, strength));
        event.setBlue(blend(event.getBlue(), (float) sky.z * depth, strength));
    }

    /**
     * Igual que {@code ClientLevel.getSkyColor} pero con el brillo de pleno día: muestreo del
     * {@code sky_color} de los biomas cercanos y mezcla con gris por lluvia y tormenta.
     */
    private static Vec3 daylightSkyColor(ClientLevel level, Vec3 cameraPos, float partialTick) {
        BiomeManager biomes = level.getBiomeManager();
        Vec3 samplePos = cameraPos.subtract(2.0D, 2.0D, 2.0D).scale(0.25D);
        Vec3 sky = CubicSampler.gaussianSampleVec3(samplePos,
                (x, y, z) -> Vec3.fromRGB24(biomes.getNoiseBiomeAtQuart(x, y, z).value().getSkyColor()));
        float r = (float) sky.x;
        float g = (float) sky.y;
        float b = (float) sky.z;

        float rain = level.getRainLevel(partialTick);
        if (rain > 0.0F) {
            float gray = (r * 0.3F + g * 0.59F + b * 0.11F) * 0.6F;
            float keep = 1.0F - rain * 0.75F;
            r = r * keep + gray * (1.0F - keep);
            g = g * keep + gray * (1.0F - keep);
            b = b * keep + gray * (1.0F - keep);
        }
        float thunder = level.getThunderLevel(partialTick);
        if (thunder > 0.0F) {
            float gray = (r * 0.3F + g * 0.59F + b * 0.11F) * 0.2F;
            float keep = 1.0F - thunder * 0.75F;
            r = r * keep + gray * (1.0F - keep);
            g = g * keep + gray * (1.0F - keep);
            b = b * keep + gray * (1.0F - keep);
        }
        return new Vec3(r, g, b);
    }

    /** Oscurecimiento por profundidad que vanilla aplica en setupColor (no depende de la hora). */
    private static float depthDarkening(ClientLevel level, Camera camera) {
        float f = (float) (camera.getPosition().y - level.getMinBuildHeight())
                * level.getLevelData().getClearColorScale();
        if (f >= 1.0F) {
            return 1.0F;
        }
        f = Math.max(f, 0.0F);
        return f * f;
    }

    /** Multiplicador que aplica la dimensión ahora respecto al que aplica a pleno día. */
    private static float relativeFactor(double now, double day) {
        if (day <= 1.0E-6D) {
            return 1.0F;
        }
        return (float) Mth.clamp(now / day, 0.0D, 1.0D);
    }

    private static float blend(float current, float restored, float strength) {
        return Mth.lerp(strength, current, Mth.clamp(restored, 0.0F, 1.0F));
    }
}

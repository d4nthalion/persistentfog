# Persistent Fog 2.0.0 (Forge 1.20.1)

Mod **solo de cliente** que evita que la niebla se vuelva negra de noche, para que la niebla que tu pack de recursos define (por ejemplo con Polytone) se siga viendo de noche, también en las cuevas. Solo cambia el **color** de la niebla. No cambia dónde empieza ni dónde acaba la niebla, ni su forma, ni el cielo, ni las nubes.

## Novedades de la 2.0.0

- Con `nightFogStrength = 1.0` el color de la niebla de noche es **exactamente el de mediodía**, tanto en el caso normal como con Chloride. En la 1.0.0, en el caso normal se quedaba en torno al 85-90 %.
- Incluye el arreglo para Chloride con la opción "Banda Azul del Mundo" desactivada, con la que la niebla de noche quedaba negra. Es el mismo arreglo del jar que ya probasteis, que seguía llamándose 1.0.0.

## Instalación

1. Copia `build/libs/persistentfog-2.0.0.jar` en la carpeta `mods` de tu instancia (Forge 47.x, Minecraft 1.20.1) y borra la versión anterior si la tenías.
   - **No** uses `persistentfog-2.0.0-unobfuscated.jar`: es para desarrollo y no carga en el juego normal.
2. No hace falta instalarlo en el servidor. Si alguien lo pone en un servidor dedicado, Forge lo ignora (`clientSideOnly=true`).
3. La primera vez que arranques el juego se crea el archivo de configuración `config/persistentfog-client.toml`, dentro de la carpeta de la instancia.

Para compilarlo: `./gradlew build` (Java 17).

## Configuración (`config/persistentfog-client.toml`)

| Opción | Por defecto | Qué hace |
|---|---|---|
| `enabled` | `true` | Con `false` el mod no hace nada y la niebla es la de vanilla. |
| `nightFogStrength` | `0.6` | Cuánto color de día recupera la niebla de noche. `0.0` = vanilla (niebla negra de noche). `1.0` = exactamente el mismo color que a mediodía. `0.6` = 60 % del color de día. |
| `affectedDimensions` | `["minecraft:overworld"]` | Dimensiones en las que se aplica la corrección. El Nether y el End no se tocan. |

**Para ir probando valores:** abre el archivo con el Bloc de notas con el juego abierto, cambia `nightFogStrength`, guarda y vuelve al juego. Forge recarga el archivo y el cambio se ve en el momento, sin reiniciar. Con `/time set midnight` se compara rápido.

**Por qué, aunque el color sea igual, la noche se sigue viendo distinta:** la niebla se mezcla con lo que tapa. De noche, en superficie, los bloques, el cielo y las nubes se oscurecen, así que una niebla con el color de día sobre un fondo oscuro se ve distinta, más luminosa, aunque su color sea el mismo. Es normal. En las cuevas casi no pasa, porque allí la luz no depende de la hora.

El mod **no** cambia nada en estos casos:
- La cámara está bajo el agua, en lava o en nieve en polvo.
- El jugador tiene ceguera u oscuridad.
- Es de día.
- La dimensión no está en la lista.

Con visión nocturna la corrección se reduce en la misma proporción en que vanilla ya aclara la niebla, para que no se vuelva blanca.

## Cómo funciona (comprobado en el código de 1.20.1)

- `FogRenderer.setupColor` calcula `brightness = clamp(cos(timeOfDay·2π)·2 + 0.5, 0, 1)` y pasa el color de la niebla por `getBrightnessDependentFogColor`. En el Overworld eso multiplica rojo y verde por `b·0.94+0.06` y azul por `b·0.91+0.09`, que a medianoche deja el color al 6-9 %. Después mezcla una parte del color del cielo, que de noche es negro: en torno al 15 % con distancia de renderizado 12.
- Después Forge lanza `ViewportEvent.ComputeFogColor`. El mod lo escucha con prioridad `LOW`, divide el color por el factor de brillo, cambia la parte del cielo nocturno por la del cielo de día y lo mezcla con el original según `nightFogStrength`.
- **Polytone** cambia el color antes del evento, mediante un mixin, y aplica el mismo factor de vanilla (también con `fog_colormap`). Por eso el mod ve el color de tu pack y lo recupera con el mismo tono. Polytone 1.20 no tiene ninguna opción propia para quitar ese factor.
- **Chloride**: el mod no toca el inicio, el final ni la forma de la niebla, así que no compite con él. La distancia de Chloride es fija y no cambia con la hora.
- **Chloride con "Banda Azul del Mundo" desactivada**: Chloride sustituye el color de la niebla por el **color del cielo**, que de noche vale 0. El mod detecta esa opción (por reflexión, sin depender de Chloride) y en ese caso reconstruye el color del cielo a pleno día con el `sky_color` de los biomas cercanos (que incluye lo que cambie Polytone en cada bioma).
- **Límites conocidos:** no se tiene en cuenta un `sky_colormap` de dimensión de Polytone. Con lluvia, la parte del cielo es aproximada. Si usas shaders que dibujan su propia niebla, el mod no la cambia.

## Mediciones de la 2.0.0

Hechas en el juego con Embeddium 0.3.31, Chloride 2.0.3 (niebla personalizada, inicio -10 y final 150) y Polytone 1.20-3.5.26, con un pack de prueba con niebla y cielo verdes, a distancia de renderizado 12 y con tiempo despejado.

| Caso | Mediodía | Medianoche sin mod | Medianoche, 0.6 | Medianoche, 1.0 |
|---|---|---|---|---|
| Cueva Y=21, Chloride con banda azul (caso normal) | 0.260 / 0.762 / 0.386 | 0.013 / 0.039 / 0.029 | 0.161 / 0.473 / 0.243 | 0.260 / 0.762 / 0.386 |
| Cueva Y=21, Chloride sin banda azul | 0.314 / 0.816 / 0.439 | **0 / 0 / 0** | 0.188 / 0.489 / 0.264 | 0.314 / 0.816 / 0.439 |
| Cueva Y=-48, Chloride sin banda azul | 0.095 / 0.247 / 0.133 | **0 / 0 / 0** | 0.057 / 0.148 / 0.080 | 0.095 / 0.247 / 0.133 |

En superficie los valores son iguales que en la cueva a Y=21. Al atardecer (`/time set 12600`) con 1.0 también da exactamente el color de mediodía.

**Aviso sobre las cuevas profundas:** por debajo de Y≈-32 vanilla oscurece la niebla según la altura, a cualquier hora del día. En Y=-48 la deja en torno al 30 % incluso a mediodía. El mod no lo toca porque no depende de la noche, así que en cuevas muy profundas la niebla es más tenue de día y de noche.

## Plan de pruebas manual

Prepara un mundo de prueba en creativo con trucos activados, y ejecuta `/gamerule doDaylightCycle false` y `/weather clear`. Para cada lugar, mira hacia una zona abierta y compara los casos de abajo cambiando `nightFogStrength` en el `.toml`.

1. **Cueva con niebla de tu pack** (por ejemplo una cueva verde de `clifftree:*` o `terramity:*`):
   - `/time set noon`: fíjate en el color de la niebla.
   - `/time set midnight` con `0.0`: la niebla desaparece (como sin el mod).
   - `/time set midnight` con `1.0`: la niebla debe verse igual que a mediodía.
   - Prueba valores intermedios (`0.6`, `0.8`) hasta encontrar el que te guste.
2. **`pale_garden`** y un **bioma normal en superficie**: repite los pasos. Con `1.0` el color es el de mediodía, pero el fondo (cielo y bloques) se oscurece; es normal.
3. **Casos que no se deben tocar**, a medianoche: mete la cabeza en el agua, toma `/effect give @s minecraft:blindness` y `/effect give @s minecraft:darkness`, y ve al Nether y al End. En todos ellos la niebla debe ser igual que en vanilla.
4. **Atardecer** (`/time set 12800`): no debe haber saltos bruscos de color al pasar del día a la noche.

# Parásito Antiguo — Forge 1.20.1

Proyecto de Minecraft **1.20.1**, Forge **47.4.32**, Java **17**. Mod ID: `parasitoantiguo`.

## Modelo 3D integrado

El modelo de entidad ya no usa la figura provisional de cubos. El JAR incluye el archivo original `deep_monstrosity.glb` desde `reference/` y el cliente lee directamente:

- La malla original de 11 867 vértices y 53 304 índices.
- El esqueleto con 63 articulaciones y sus pesos de piel.
- Las cuatro imágenes incrustadas del GLB; se usa su textura difusa original.
- Los 43 clips originales, incluyendo reposo, caminar, correr, ataques, daño crítico y muerte.

La geometría no cambia al crecer. La criatura usa la misma malla y el mismo rig en todas las etapas; únicamente cambia la escala. Al aparecer se superpone un tono blanquecino que se desvanece gradualmente hasta revelar y conservar la textura original. El renderer evalúa las pistas de traslación, rotación y escala del rig y ejecuta un clip de ataque cuando la entidad golpea.

## Objetos

Los objetos registrados se añaden a las pestañas del inventario creativo: huevo generador, bulbo oscuro, huevo parasitario y ofrendas.

## Compilación

Requiere JDK 17 y Gradle 8.8:

```bash
gradle --no-daemon clean build
```

El JAR se genera en `build/libs/`. El workflow de GitHub Actions también compila con Java 17 y publica un artifact.

## Atribución

El modelo **Deep monstrosity** es de **Vasian-Digital3D**, procedente de Sketchfab, bajo licencia **CC BY 4.0**. Consulta [MODEL_ATTRIBUTION.md](MODEL_ATTRIBUTION.md).

## Alcance aún pendiente

La integración del modelo GLB y sus clips originales no implica que todas las mecánicas descritas en el documento maestro estén completas. Siguen requiriendo trabajo y pruebas dentro del juego, entre ellas: las escenas procedurales de acecho, la infección universal de animales, la física de pegoste con colisión propia, la secuencia cinematográfica de nacimiento, el rescate/intercepción física de proyectiles, el HUD temporizado del huevo, la destrucción avanzada y las animaciones adicionales personalizadas de patas con púas. No deben considerarse terminadas hasta probarlas en una partida real.

# Parásito Antiguo — Forge 1.20.1

Proyecto fuente para Minecraft 1.20.1, Forge 47.4.32 y Java 17. Mod ID: `parasitoantiguo`.

## Compilación

Requiere JDK 17 y Gradle 8.8. Desde la carpeta del proyecto:

```bash
gradle --no-daemon clean build
```

El JAR se genera en `build/libs/`. También hay un workflow de GitHub Actions (`.github/workflows/build.yml`) que compila con Java 17 y publica el JAR como artifact.

## Contenido implementado en esta versión fuente

- Entidad Parásito Antiguo con atributos de jefe (1024 HP), guardado NBT y sincronización de etapa/estado.
- Crecimiento por días: cría (1–5), juvenil (6–9) y coloso (10+), con cambio de escala visual y de colisión.
- Movimiento terrestre, persecución cuerpo a cuerpo, escalada básica cuando choca contra paredes y memoria de posiciones recientes.
- Selección de objetivos por etapa: animales y monstruos; el jugador pasa a ser objetivo directo desde el día 10.
- Captura tentacular funcional de corto alcance: eleva a la presa, inflige daño y la suelta.
- Regeneración del coloso hasta que recibe el golpe habilitador de una espada de diamante o netherita.
- Modo de frenesí con partículas y destrucción limitada por `mobGriefing`; camas y cofres próximos al punto de reaparición quedan protegidos.
- Infección de cerdos con bulbo, incubación de 24 000 ticks y nacimiento cuando el evento es observado; la muerte del cerdo infectado también libera al parásito.
- Protección básica del jugador antes del día 10, incluida la interceptación de daño de entidades y rescate de caídas largas.
- Ofrendas: galleta (debilidad), azúcar (veneno) y pastel arrojado (letal antes del día 10).
- Huevo tras la muerte del coloso, colocación en animales compatibles y temporizador de incubación de 15 minutos.
- Modelo y textura nativos provisionales, animación de patas y zarcillos, recetas y traducciones.

## Alcance técnico pendiente

El archivo `reference/deep_monstrosity.glb` se conserva como referencia; Minecraft Forge no carga GLB directamente como modelo de entidad. Este proyecto usa por ahora un modelo nativo provisional y no incluye conversión del rig GLB. Tampoco están terminados el acecho procedural de escenas (esquinas, ramas, ventanas), la interceptación física de proyectiles, las animaciones cinematográficas de cadáver/nacimiento, la física de pegoste con colisión propia, el HUD circular del huevo ni la destrucción procedural avanzada de puertas/ventanas y estructuras. Estas funciones no deben considerarse implementadas todavía.

La compilación no ha podido ejecutarse en este entorno: no hay Gradle instalado y la red no permite descargar la distribución. El workflow incluido permite verificarla en GitHub Actions con JDK 17.

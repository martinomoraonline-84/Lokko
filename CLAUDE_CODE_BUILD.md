# Lokko 2.0 — Guía de Compilación (Liquid Glass + Cocodrilo Animado + Ocultación Real)

## 1. Qué incluye esta versión Lokko-2.0
1. **Diseño Gráfico Completo (`LokkoDesign.kt`)**:
   - Estética **Liquid Glass** (tarjetas translúcidas con bordes brillantes en gradiente, sombras suaves y degradados naranja pastel `#FFF6EF` -> `#FFE3CC` en modo Día y terracota cálido `#241610` -> `#362017` en modo Noche, con selector Día/Noche en vivo).
   - **Cocodrilo Animado en Jetpack Compose (`AnimatedCrocLogo`)**: Parpadeo automático cada pocos segundos y tirador metálico de la cremallera que oscila suavemente.
   - **Calculadora Camuflada Funcional (`FakeCalculatorGate`)**: Si eliges el disfraz *Calculadora*, al abrir el icono aparece una calculadora real; al teclear tu PIN numérico y pulsar `=`, se abre la bóveda en secreto.
2. **Ocultación Real sin cambiar el nombre del paquete ni romper búsquedas**:
   - El nombre base del sistema (`AndroidManifest.xml` -> `application android:label="Lokko"`) y `packageName` (`com.lokko.applock`) **nunca se alteran**.
   - El modo **Ocultar Icono** desactiva exclusivamente los componentes de tipo `CATEGORY_LAUNCHER` (`LauncherDefault` y los alias visuales). El icono desaparece por completo del cajón de apps y del buscador del launcher, y solo se abre marcando `*#*#1234#*#*` en el teléfono (o desde Ajustes -> Aplicaciones -> Lokko).

## 2. Compilar el APK con Cursor / Claude Code
Abre la terminal en `Lokko-2.0`, ejecuta `claude` o abre Composer en Cursor (`Cmd + I`) y pega:

> "Inicializa el wrapper de Gradle (`gradle wrapper --gradle-version 8.7`) si no existe, compila `./gradlew assembleDebug` corrigiendo cualquier detalle de SDK si hiciera falta, y déjame listo `app/build/outputs/apk/debug/app-debug.apk`."

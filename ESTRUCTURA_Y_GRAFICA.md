# Lokko 2.1 — Estructura y gráfica

Documento de análisis de la app: cómo está organizada, cómo fluye el bloqueo y cómo está construida
cada pieza gráfica (para poder replicarla o ajustarla).

---

## 1. Qué es Lokko

App de bloqueo de aplicaciones para Android con estética **Liquid Glass**:
bóveda cifrada + pantalla de bloqueo que se muestra encima de la app protegida,
con **3 niveles de seguridad** (clave de 6 números, patrón de dibujo, huella del teléfono),
**2 preguntas de seguridad** personalizables y **correo de recuperación confirmado por código**.

---

## 2. Mapa de módulos

| Archivo | Responsabilidad |
|---------|-----------------|
| `MainActivity.kt` | Punto de entrada. Enruta: onboarding → desbloqueo → bóveda. Incluye la calculadora falsa del camuflaje |
| `OnboardingScreen.kt` | Asistente de 9 pasos: método → clave/patrón ×2 → huella → 2 preguntas → correo → resumen |
| `AppGate.kt` | Pantalla de desbloqueo de la bóveda + recuperación (2 preguntas + código del correo) |
| `VaultHome.kt` | Bóveda: pestañas **Apps**, **Huella**, **Camuflaje**, **Permisos** + diálogos de ajustes |
| `LokkoLocks.kt` | Piezas de bloqueo: `PinDots`, `NumericKeypad`, `PatternGrid`, `LockScreen` |
| `LokkoDesign.kt` | Sistema de diseño: paletas día/noche, cristal, fondo, cocodrilo animado, switch, píldoras |
| `SecurityVault.kt` | Persistencia cifrada (AES-256) de credenciales, preguntas, correo, apps y camuflaje |
| `BiometricHelper.kt` | `BiometricPrompt` + clave de Keystore para la huella |
| `PermissionsHelper.kt` | Comprobación en vivo y apertura de los ajustes de cada permiso |
| `CamouflageManager.kt` | Activa/desactiva `activity-alias` para cambiar icono y nombre visible |
| `AppLockAccessibilityService.kt` | Detector de apps en primer plano + `LockSession` (sesión de 60 s) |
| `LockOverlayActivity.kt` | Pantalla "App bloqueada" sobre la app protegida |
| `RecoveryMailer.kt` | Código de confirmación del correo (modo local o backend) |
| `BootReceiver.kt` | Reaplica camuflaje tras reiniciar |
| `SecretCodeReceiver.kt` | Abre Lokko con `*#*#1234#*#*` si el icono está oculto |

### Flujo del bloqueo

```
App protegida se abre
        │
        ▼
AppLockAccessibilityService  (TYPE_WINDOW_STATE_CHANGED)
        │  ¿paquete en locked_packages?
        ▼
LockSession.isUnlocked(pkg)  ── sí (< 60 s) ──► deja pasar
        │ no
        ▼
LockOverlayActivity  ──►  Petróleo: clave 6 / patrón / huella
        │
        ├─ correcto ──► LockSession.unlock(pkg) → finish() → sigue en la app
        └─ incorrecto ─► 5 fallos = bloqueo 30 s
```

---

## 3. Modelo de seguridad

| Dato | Cómo se guarda |
|------|----------------|
| Clave de 6 números | SHA-256 con sal (`lokko_salt::`), nunca en claro |
| Patrón de dibujo | SHA-256 de la secuencia de puntos (`0-1-2-5-8`) |
| Huella | No se guarda: la valida el sistema con `BiometricPrompt` + clave de Keystore |
| 2 preguntas | Texto de la pregunta + SHA-256 de la respuesta |
| Correo | Dirección + hash del código (caduca en 10 min) + flag `verified` |
| Todo el contenedor | `EncryptedSharedPreferences` AES-256-GCM (con respaldo a prefs privadas si el Keystore falla) |
| Sesión desbloqueada | En memoria, 60 s por paquete |

Contadores: 5 intentos fallidos → espera de 30 s.

---

## 4. Sistema de diseño (gráfica)

### 4.1 Paletas

**Día**
| Token | Hex | Uso |
|-------|-----|-----|
| `bgTop` | `#FFF8F2` | Fondo arriba |
| `bgBottom` | `#FFDDC0` | Fondo abajo |
| `glassFill` | `#BFFFFFFF` (75 % blanco) | Tarjetas |
| `glassBorderTop` | `#FFFFFF` | Borde superior del cristal |
| `glassBorderBottom` | `#66FF9E6D` | Borde inferior naranja |
| `accent` | `#FF8C5A` | Switch, píldora activa, botones |
| `textPrimary` | `#4A2E20` | Títulos |
| `textSecondary` | `#93654D` | Subtítulos |

**Noche**
| Token | Hex |
|-------|-----|
| `bgTop` | `#1B100B` |
| `bgBottom` | `#33200F` |
| `accent` | `#FF9666` |
| `textPrimary` | `#FFEDE2` |
| `textSecondary` | `#C9A28C` |

**Pantalla de bloqueo** (siempre oscura, la de la foto)
| Token | Hex |
|-------|-----|
| Fondo | `#0F0B08` → `#251812` |
| Panel | `#4E3B2E` al 90 % |
| Teclas | `#5A4536` |
| Puntos activos | `#FF8C5A` |
| Puntos inactivos | `#6B5445` |
| Huella | `#F5B841` |

### 4.2 Formas y medidas

- Tarjetas: radio **26 dp** (bóveda), **20 dp** (filas), **34–40 dp** (panel de bloqueo)
- Teclas del teclado numérico: **76 dp**, radio 30 % del lado
- Puntos del PIN: **14 dp**, separación 15–16 dp
- Patrón: cuadrícula 3×3, punto 8,5 % del lado, línea 2,6 % del ancho
- Tipografía: títulos 24–40 sp bold, cuerpo 12–16 sp, pistas 10–12 sp
- Sombras suaves + borde en degradado vertical (efecto vidrio)

### 4.3 Cocodrilo animado (`AnimatedCrocLogo`)

Dibujado 100 % en `Canvas` (sin imágenes), en escala 0–100:

1. Círculo pastel con degradado radial `#FFEAD8 → #FFC9A3`
2. Cabeza verde con degradado lineal `#9BE3BC → #58BF8A` y contorno `#22684B`
3. Dos ojos saltones (`#A9EBC7`) con esclerótica blanca y pupila `#15382A` — **parpadeo** cada 4,6 s
4. Nariz: dos puntos `#22684B`
5. Boca: línea de cremallera `#1F5C43` con **5 dientes** alternos (blancos con borde `#3C4A43`)
6. Cursor de la cremallera naranja `#FF8C5A` + **tirador** `#FFB088` que oscila ±8° (1,7 s)

### 4.4 Iconos de camuflaje (vectoriales, 108×108)

| Archivo | Diseño |
|---------|--------|
| `ic_lokko_croc.xml` | Cocodrilo sobre círculo crema |
| `ic_disguise_calc.xml` | Calculadora oscura con pantalla naranja y rejilla de teclas |
| `ic_disguise_notes.xml` | Bloc amarillo con hoja blanca, renglones y esquina doblada |
| `ic_disguise_weather.xml` | Cielo azul, sol `#FFD65A` y nube blanca con gotas |
| `ic_disguise_music.xml` | Degradado coral con dos notas blancas |
| `ic_disguise_calendar.xml` | Hoja blanca, cabecera roja, anillas y día marcado |
| `ic_disguise_gallery.xml` | Degradado violeta/rosa con sol y montañas verdes |
| `ic_disguise_hidden.xml` | Icono neutro con ojo tachado (modo sin acceso) |

Los iconos de las **apps reales** en la lista se cargan del sistema con `PackageManager` y se pintan
como `ImageBitmap` (así se ve el icono auténtico de WhatsApp, Instagram, etc.).

---

## 5. Camuflaje sin cambiar el nombre del sistema

- `applicationId` y `namespace` = **`com.lokko.applock`** (intactos).
- `android:label="Lokko"` en `<application>` (intacto).
- El camuflaje usa **8 `activity-alias`** con su propio `icon` + `label`:
  `LauncherDefault`, `LauncherCalculator`, `LauncherNotes`, `LauncherWeather`,
  `LauncherMusic`, `LauncherCalendar`, `LauncherGallery`, `LauncherHidden`.
- `CamouflageManager` habilita uno y deshabilita el resto con `setComponentEnabledSetting`.
- Por eso en **Ajustes → Aplicaciones** la app sigue llamándose **Lokko**.

---

## 6. Build

| Parámetro | Valor |
|-----------|-------|
| `compileSdk` / `targetSdk` | **37 (Android 17)** |
| `minSdk` | 26 (Android 8) |
| `buildToolsVersion` | 37.0.0 |
| Kotlin / Compose | 2.1.21 / BOM 2025.06.01 |
| AGP / Gradle | 8.13.2 / 8.14.3 |
| Salida | `app/build/outputs/apk/debug/app-debug.apk` |

---

## 7. Vistas previas

- `preview/preview-lokko.png` — bóveda día + pantalla "App bloqueada" (como la foto de referencia)
- `preview/preview-novedades.png` — 3 niveles de seguridad, patrón, 2 preguntas, iconos de camuflaje y permisos
- `preview/preview-lokko.html` y `preview/preview-novedades.html` — fuentes de esas láminas

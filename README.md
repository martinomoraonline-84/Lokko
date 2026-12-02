# Lokko 2.1 🐊

Bloqueo de aplicaciones para **Android 17 (API 37)** con estética **Liquid Glass**.

- 🔐 **3 niveles de seguridad**: clave de 6 números · patrón de dibujo · huella del teléfono
- ❓ **2 preguntas de seguridad** personalizables (elegir de la lista o crear las tuyas)
- 📧 **Correo de recuperación** confirmado con un código de 6 dígitos
- 🎭 **8 camuflajes** con su icono y nombre visible (sin cambiar el nombre del paquete)
- 🧊 Interfaz Liquid Glass con cocodrilo animado dibujado en Compose

## Documentación

| Documento | Contenido |
|-----------|-----------|
| [`ANDROID_17_SETUP.md`](ANDROID_17_SETUP.md) | Todos los permisos y ajustes que hay que activar en Android 17 |
| [`ESTRUCTURA_Y_GRAFICA.md`](ESTRUCTURA_Y_GRAFICA.md) | Arquitectura de módulos, paletas, medidas y gráficos |
| [`CLAUDE_CODE_BUILD.md`](CLAUDE_CODE_BUILD.md) | Notas de compilación |

## Anteprimas

| Archivo | Qué muestra |
|---------|-------------|
| [`preview/preview-lokko.png`](preview/preview-lokko.png) | Bóveda en modo día + pantalla "App bloqueada" nocturna |
| [`preview/preview-novedades.png`](preview/preview-novedades.png) | Niveles de seguridad, patrón, 2 preguntas, iconos de camuflaje y permisos |

## Compilar

Requisitos: **JDK 17+** y Android SDK con `android-37` y `build-tools 37.0.0`.

```bash
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

Instalar:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Después de instalar, activa los permisos de [`ANDROID_17_SETUP.md`](ANDROID_17_SETUP.md).

## Estructura

```
app/src/main/
├── AndroidManifest.xml                 paquete com.lokko.applock (sin cambios) + alias de camuflaje
├── java/com/lokko/applock/
│   ├── MainActivity.kt                 enrutado + calculadora camuflada
│   ├── OnboardingScreen.kt             asistente de configuración
│   ├── AppGate.kt                      desbloqueo + recuperación
│   ├── VaultHome.kt                    Apps / Huella / Camuflaje / Permisos
│   ├── LokkoLocks.kt                   teclado, puntos, patrón, panel de bloqueo
│   ├── LokkoDesign.kt                  paletas, cristal, cocodrilo animado
│   ├── SecurityVault.kt                bóveda cifrada AES-256
│   ├── BiometricHelper.kt              huella (BiometricPrompt + Keystore)
│   ├── PermissionsHelper.kt            estado y ajustes de permisos
│   ├── CamouflageManager.kt            cambio de icono del launcher
│   ├── AppLockAccessibilityService.kt  detección de apps + sesión 60 s
│   ├── LockOverlayActivity.kt          pantalla "App bloqueada"
│   ├── RecoveryMailer.kt               código de confirmación por correo
│   ├── BootReceiver.kt                 reaplica camuflaje al reiniciar
│   └── SecretCodeReceiver.kt           *#*#1234#*#*
└── res/
    ├── drawable/                       8 iconos vectoriales de camuflaje
    ├── values/                         strings, colores, temas
    └── xml/                            accesibilidad y administrador
```

## Aviso sobre el correo

El envío real de correo necesita un backend (ver sección 6 de `ANDROID_17_SETUP.md`).
Sin backend, Lokko muestra el código en una vista previa del correo dentro de la app,
de modo que todo el flujo queda funcional y verificable en el dispositivo.

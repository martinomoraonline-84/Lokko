# Lokko 2.1 — Guía de activación en Android 17 (API 37)

Esta guía lista **todo** lo que hay que activar para que Lokko bloquee aplicaciones de verdad en Android 17,
y todo lo que debe quedar configurado dentro de la app.

---

## 1. Instalar el APK

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

O copia el `.apk` al teléfono y ábrelo (permitiendo "Instalar apps desconocidas" para esa fuente).

> El paquete es `com.lokko.applock` y el nombre del sistema es **Lokko**. Eso **no** cambia nunca:
> el camuflaje solo altera el icono/nombre del acceso directo del launcher.

---

## 2. Permisos que hay que activar (obligatorios)

| # | Permiso | Para qué sirve | Ruta en Android 17 |
|---|---------|----------------|--------------------|
| 1 | **Superposición de pantalla** (`SYSTEM_ALERT_WINDOW`) | Mostrar la pantalla "App bloqueada" encima de la app protegida | Ajustes → **Aplicaciones** → **Acceso especial** → **Superposición de otras apps** → **Lokko** → *Permitir* |
| 2 | **Servicio de accesibilidad** (`BIND_ACCESSIBILITY_SERVICE`) | Detectar qué app pasa a primer plano | Ajustes → **Accesibilidad** → **Aplicaciones descargadas** → **Lokko · Bloqueo de apps** → *Activar* → aceptar el aviso de "acceso completo" |
| 3 | **Acceso de uso** (`PACKAGE_USAGE_STATS`) | Refuerza la detección y evita huecos del bloqueo | Ajustes → **Aplicaciones** → **Acceso especial** → **Acceso de uso** → **Lokko** → *Permitir* |
| 4 | **Notificaciones** (`POST_NOTIFICATIONS`) | Aviso permanente del servicio de bloqueo | Ajustes → **Aplicaciones** → **Lokko** → **Notificaciones** → *Permitir* |
| 5 | **Batería sin restricciones** | Evita que Android duerma el servicio y deje de bloquear | Ajustes → **Batería** → **Optimización de batería** → **Lokko** → **Sin restricciones** |

Los 5 primeros también se abren directamente desde la pestaña **Permisos** de la app (botón "Activar" en cada fila).
La lista se actualiza en vivo cada 1,2 s al volver de Ajustes.

### Permisos opcionales pero recomendados

| Permiso | Para qué | Ruta |
|---------|----------|------|
| **Huella registrada** | Usar la huella como desbloqueo | Ajustes → **Seguridad** → **Huella digital** → registrar al menos una |
| **Administrador del dispositivo** | Impedir desinstalaciones accidentales | Ajustes → **Seguridad** → **Dispositivos de administración** → **Lokko** → Activar (o desde la pestaña Permisos) |
| **Autoarranque** (Xiaomi, Redmi, POCO, Samsung, Huawei, OPPO, vivo) | Que el servicio vuelva a activarse tras reiniciar | Ajustes del fabricante → **Batería** → **Arranque automático** → **Lokko** |
| **Aparecer encima / ventanas emergentes** en launchers del fabricante | Ver la pantalla de bloqueo sin parpadeo | Ajustes → Aplicaciones → Lokko → **Permitir ventanas emergentes** |

---

## 2b. Samsung (One UI) — pasos extra que arreglan "no bloquea nada"

En Samsung, además de lo anterior, One UI mata los servicios en segundo plano. Haz esto **en este orden**:

1. **Batería sin restricciones**
   Ajustes → Batería → **Límites de uso en segundo plano** → busca **Lokko** → ponlo en
   **Aplicaciones que nunca se ponen en reposo** (o desactiva "Poner en reposo").
   También: Ajustes → Aplicaciones → Lokko → **Batería** → **Sin restricciones**.

2. **Mantener abierta la app**
   Abre Lokko → pulsa el botón **Recientes** → toca el icono de la app (arriba del recuadro) →
   **Mantener abierta** (aparece un candado).

3. **Comprobar que el servicio está encendido**
   Ajustes → **Accesibilidad** → **Servicios instalados** → **Lokko · Bloqueo de apps** → debe estar
   **Activado**. Si One UI lo apaga solo, repite el paso 1 y 2.
   En la nueva versión Lokko muestra una **notificación permanente "Lokko está activo"**:
   si la ves, el servicio está corriendo.

4. **Reiniciar el teléfono** una vez después de conceder todo (Samsung reengancha el servicio).

5. **Probar**: activa WhatsApp en la pestaña Apps, sal de Lokko y abre WhatsApp → debe salir
   "App bloqueada · WhatsApp".

> El paquete de Lokko es `com.lokko.applock` y se llama **Lokko** en Ajustes. Si en
> Ajustes → Accesibilidad no aparece "Lokko · Bloqueo de apps", reinstala el APK
> (`adb install -r -d ~/Desktop/Lokko-4.2.apk`) y vuelve a activarlo.

---

## 3. Configuración dentro de la app (asistente guiado)

Al abrir Lokko por primera vez:

1. **Nivel de seguridad** — elige una de las 3 opciones:
   - **Clave de 6 números** (teclado numérico del teléfono)
   - **Patrón de dibujo** (3×3, mínimo 4 puntos)
   - **Huella del teléfono** (con clave o patrón de respaldo obligatorio)
2. **Clave / patrón — se pide DOS veces** (crear + repetir). Si no coinciden, vuelve a empezar.
3. **Huella** — activa y prueba el sensor (solo si quieres usarla también).
4. **2 preguntas de seguridad** — elige de las sugerencias o **escribe las tuyas**; deben ser exactamente **2**.
5. **Correo de recuperación** — se envía un **código de 6 dígitos** que hay que confirmar.
6. **Listo** → entra a la bóveda.

> **Sobre el correo:** Android no puede enviar correo por sí solo. Lokko funciona en dos modos:
> - **Modo local (por defecto):** el código se muestra en una vista previa del correo dentro de la app.
>   El correo queda confirmado en el dispositivo. Sirve para todo el flujo sin servidor.
> - **Modo backend:** si conectas un servicio de correo, el código se envía de verdad.
>   Ver sección 6.

---

## 4. Activar apps y camuflaje

1. Pestaña **Apps** → busca la app → activa el switch naranja. Se guarda al instante.
2. Pestaña **Camuflaje** → elige el icono con el que aparecerá Lokko en el launcher:

| Icono | Nombre visible | Nota |
|-------|----------------|------|
| 🐊 Cocodrilo | Lokko | Icono original |
| 🧮 Calculadora | Calculadora | Calculadora real: tu clave + `=` abre Lokko. `=` sin nada abre el desbloqueo normal |
| 📝 Notas | Notas | Bloc de notas |
| ⛅ Clima | Clima | App del tiempo |
| 🎵 Música | Música | Reproductor |
| 📅 Calendario | Calendario | Calendario |
| 🖼 Galería | Galería | Álbum |
| 🚫 Sin icono | — | Desaparece del launcher |

Si eliges **Sin icono**, abre Lokko marcando en el teléfono:

```
*#*#1234#*#*
```

También desde **Ajustes → Aplicaciones → Lokko**.

---

## 5. Probar que el bloqueo funciona

1. Activa **WhatsApp** (o cualquier app) en la pestaña Apps.
2. Sal de Lokko y abre WhatsApp.
3. Debe aparecer **"App bloqueada · WhatsApp · Liquid Glass noche"** con el teclado, el patrón o la huella.
4. Al desbloquear, vuelve a WhatsApp y permanece abierta **60 segundos** (sesión), luego pide de nuevo.
5. "Volver al inicio" cancela y te lleva al launcher.

Si no aparece:

- Verifica **Superposición** en la pestaña Permisos → debe salir en verde.
- Verifica **Accesibilidad** → debe salir en verde.
- Desactiva la optimización de batería y, en fabricantes con capa propia, permite el **autoarranque**.
- En algunos teléfonos hay que conceder además "Mostrar ventanas emergentes" a Lokko.

---

## 6. Enviar el código al correo de verdad (opcional)

`app/src/main/java/com/lokko/applock/RecoveryMailer.kt`:

```kotlin
const val BACKEND_BASE_URL = "https://tu-servicio.example.com/send"
```

Ese endpoint debe recibir un `POST` JSON con `{ "email": "...", "code": "123456" }`
y enviar el correo con tu proveedor (SMTP, Resend, SendGrid, Firebase Functions…).

**Nunca** pongas credenciales SMTP dentro del APK: cualquiera podría extraerlas.

Ejemplo mínimo (Cloudflare Worker + Resend):

```js
export default {
  async fetch(req, env) {
    const { email, code } = await req.json();
    const r = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${env.RESEND_KEY}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        from: "Lokko <seguridad@tudominio.com>",
        to: email,
        subject: "Lokko · confirma tu correo",
        html: `<h2>Tu código es ${code}</h2><p>Caduca en 10 minutos.</p>`,
      }),
    });
    return new Response(JSON.stringify({ ok: r.ok }), { status: r.status });
  },
};
```

---

## 7. Compilar

Requisitos: **JDK 17+**, Android SDK con **platform android-37** y **build-tools 37.0.0**.

```bash
# con el wrapper (recomendado)
./gradlew assembleDebug

# salida
app/build/outputs/apk/debug/app-debug.apk
```

Configuración del proyecto (`app/build.gradle.kts`):

- `compileSdk = 37` · `targetSdk = 37` · `minSdk = 26`
- `buildToolsVersion = "37.0.0"`
- Kotlin 2.1.21 · Compose BOM 2025.06.01 · AGP 8.13.2 · Gradle 8.14.3

Abre la carpeta en Android Studio (Ladybug o superior) y sincroniza si prefieres la IDE.

---

## 8. Resumen: todo lo que debe quedar activo

- [ ] Superposición de pantalla
- [ ] Accesibilidad (Lokko · Bloqueo de apps)
- [ ] Acceso de uso
- [ ] Notificaciones
- [ ] Batería sin restricciones
- [ ] (Opcional) Administrador del dispositivo
- [ ] (Opcional) Autoarranque del fabricante
- [ ] Huella registrada si eliges huella como método
- [ ] Clave de 6 / patrón configurados **dos veces** en el asistente
- [ ] 2 preguntas de seguridad con sus respuestas
- [ ] Correo de recuperación **confirmado** con el código
- [ ] Apps activadas en la pestaña Apps
- [ ] Icono de camuflaje elegido (o modo oculto + `*#*#1234#*#*`)

Con todo esto Lokko bloquea aplicaciones de forma real en Android 17.

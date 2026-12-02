# Conectar el correo real de Lokko con Firebase

## El problema que estás viendo

Ahora mismo Lokko está en **MODO PRUEBA**: el código de 6 dígitos se genera en el teléfono
y se muestra en pantalla. **No se envía ningún correo**, así que no es una verificación real.

Para que el código llegue de verdad a tu correo hace falta un pequeño **backend** que:
1. genere el código,
2. lo guarde (caducidad 10 min),
3. lo envíe por email,
4. lo valide cuando la app se lo pida.

Android **no puede** enviar correo por sí solo (no tiene SMTP), y **no se deben** meter
contraseñas de correo dentro del APK (cualquiera las podría extraer). Por eso se usa Firebase.

```
App Lokko ──HTTPS──► Cloud Function ──► Firestore (código hasheado)
                             └────────► Resend / SendGrid / Gmail (correo real)
```

---

## Requisitos

| Cosa | Detalle |
|------|---------|
| Cuenta Google | Gratis |
| Firebase | Plan **Blaze** (necesario para Cloud Functions). Tiene cuota gratuita: 2 M invocaciones/mes |
| Proyecto Firebase | Crear en https://console.firebase.google.com |
| Resend (recomendado) | https://resend.com · 100 correos/día gratis, sin tarjeta |
| Node.js + Firebase CLI | `npm i -g firebase-tools` |

> Alternativas a Resend: SendGrid, Mailgun, Amazon SES, o Gmail con contraseña de aplicación
> (nodemailer). El código de abajo usa Resend porque es el más simple.

---

## Paso 1 · Crear el proyecto Firebase

1. Ve a https://console.firebase.google.com → **Crear proyecto** → nombre `lokko` (o el que quieras).
2. En el menú izquierdo: **Compilación → Firestore Database → Crear base de datos**
   - Modo: **Producción**
   - Ubicación: la más cercana (p. ej. `southamerica-east1` o `us-central1`)
3. Activa el plan **Blaze** en ⚙️ → **Uso y facturación**.

> No necesitas `google-services.json` ni el SDK de Firebase en la app:
> Lokko habla con las funciones por **HTTPS normal**.

---

## Paso 2 · Preparar el proyecto local

```bash
mkdir lokko-backend && cd lokko-backend
firebase login
firebase init
#  ✅ Functions
#  ✅ Firestore
#  Lenguaje: JavaScript
#  ¿ESLint? No
#  ¿Instalar dependencias ahora? Sí
```

Estructura que debe quedar:

```
lokko-backend/
├── firebase.json
├── firestore.rules
└── functions/
    ├── index.js
    └── package.json
```

---

## Paso 3 · Obtener la API key de Resend

1. Regístrate en https://resend.com
2. **API Keys → Create API Key** → copia la clave (`re_xxxxxxxx`).
3. **Domains → Add Domain**: verifica tu dominio (te dan los registros DNS).
   - Para probar sin dominio propio puedes usar `onboarding@resend.dev` como remitente,
     pero solo te llegará al correo con el que te registraste.

---

## Paso 4 · Código del backend (`functions/index.js`)

Sustituye el contenido de `functions/index.js` por esto:

```js
const { onRequest } = require("firebase-functions/v2/https");
const { defineSecret } = require("firebase-functions/params");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const crypto = require("crypto");

initializeApp();
const db = getFirestore();

const RESEND_API_KEY = defineSecret("RESEND_API_KEY");

// Cambia esto por tu remitente verificado en Resend
const FROM = "Lokko Seguridad <seguridad@tudominio.com>";
// Opcional: si quieres que solo tu app pueda llamar
const APP_API_KEY = process.env.APP_API_KEY || "";

const MAX_ATTEMPTS = 6;
const TTL_MINUTES = 10;
const RESEND_COOLDOWN_SEC = 45;

function hashCode(email, code) {
  return crypto
    .createHash("sha256")
    .update("lokko:" + email.toLowerCase() + ":" + code)
    .digest("hex");
}

function json(res, status, body) {
  res.status(status).set("Content-Type", "application/json").send(JSON.stringify(body));
}

// POST /sendCode  { email }
exports.sendCode = onRequest(
  { secrets: [RESEND_API_KEY], cors: false },
  async (req, res) => {
    if (req.method !== "POST") return json(res, 405, { ok: false, error: "Método no permitido" });

    if (APP_API_KEY && req.get("x-api-key") !== APP_API_KEY) {
      return json(res, 401, { ok: false, error: "No autorizado" });
    }

    const email = String(req.body?.email || "").trim().toLowerCase();
    if (!/^[^@\s]+@[^@\s]+\.[a-z]{2,}$/i.test(email)) {
      return json(res, 400, { ok: false, error: "Correo no válido" });
    }

    const ref = db.collection("email_codes").doc(email);
    const snap = await ref.get();
    const now = Date.now();

    if (snap.exists) {
      const data = snap.data();
      const elapsed = (now - (data.lastSentAt?.toMillis?.() || 0)) / 1000;
      if (elapsed < RESEND_COOLDOWN_SEC) {
        return json(res, 429, {
          ok: false,
          error: `Espera ${Math.ceil(RESEND_COOLDOWN_SEC - elapsed)} s antes de reenviar`,
        });
      }
    }

    const code = String(Math.floor(100000 + Math.random() * 900000));
    const expiresAt = new Date(now + TTL_MINUTES * 60 * 1000);

    await ref.set(
      {
        hash: hashCode(email, code),
        expiresAt,
        lastSentAt: FieldValue.serverTimestamp(),
        attempts: 0,
      },
      { merge: true }
    );

    const resp = await fetch("https://api.resend.com/emails", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${RESEND_API_KEY.value()}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        from: FROM,
        to: [email],
        subject: "Lokko · tu código de confirmación",
        html: `
          <div style="font-family:-apple-system,Segoe UI,Roboto,sans-serif;background:#FFF8F2;padding:28px">
            <div style="max-width:420px;margin:auto;background:#fff;border-radius:20px;padding:26px;
                        box-shadow:0 8px 24px rgba(180,110,70,.15)">
              <h2 style="color:#4A2E20;margin:0 0 8px">Lokko · Seguridad</h2>
              <p style="color:#8C624C;margin:0 0 18px">Tu código de confirmación es:</p>
              <div style="font-size:34px;font-weight:800;letter-spacing:6px;color:#FF8A5C;text-align:center;
                          padding:14px;background:#FFF1E8;border-radius:14px">${code}</div>
              <p style="color:#8C624C;font-size:13px;margin:18px 0 0">
                Caduca en ${TTL_MINUTES} minutos. Si no fuiste tú, ignora este correo.
              </p>
            </div>
          </div>`,
      }),
    });

    if (!resp.ok) {
      const text = await resp.text();
      console.error("Resend error:", resp.status, text);
      return json(res, 502, { ok: false, error: "No se pudo enviar el correo" });
    }

    return json(res, 200, { ok: true });
  }
);

// POST /verifyCode  { email, code }
exports.verifyCode = onRequest(
  { cors: false },
  async (req, res) => {
    if (req.method !== "POST") return json(res, 405, { ok: false, error: "Método no permitido" });

    if (APP_API_KEY && req.get("x-api-key") !== APP_API_KEY) {
      return json(res, 401, { ok: false, error: "No autorizado" });
    }

    const email = String(req.body?.email || "").trim().toLowerCase();
    const code = String(req.body?.code || "").trim();

    if (!/^\d{6}$/.test(code)) return json(res, 400, { ok: false, error: "Código no válido" });

    const ref = db.collection("email_codes").doc(email);
    const snap = await ref.get();
    if (!snap.exists) return json(res, 400, { ok: false, error: "Pide un código nuevo" });

    const data = snap.data();

    if (data.expiresAt.toDate().getTime() < Date.now()) {
      await ref.delete();
      return json(res, 400, { ok: false, error: "El código ha caducado" });
    }
    if ((data.attempts || 0) >= MAX_ATTEMPTS) {
      await ref.delete();
      return json(res, 429, { ok: false, error: "Demasiados intentos. Pide otro código" });
    }
    if (data.hash !== hashCode(email, code)) {
      await ref.update({ attempts: FieldValue.increment(1) });
      return json(res, 400, { ok: false, error: "Código incorrecto" });
    }

    await ref.delete();
    return json(res, 200, { ok: true });
  }
);
```

### `.firebaserc`

```json
{
  "projects": { "default": "TU_PROJECT_ID" }
}
```

### `firestore.rules`

Los códigos **nunca** deben ser legibles desde la app. Solo el Admin SDK (las funciones) puede tocarlos:

```
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /{document=**} {
      allow read, write: if false;
    }
  }
}
```

---

## Paso 5 · Desplegar

```bash
cd lokko-backend
firebase functions:secrets:set RESEND_API_KEY    # pega re_xxxxxxxx
firebase deploy --only functions,firestore:rules
```

Al terminar te muestra las URLs:

```
Function URL (sendCode):   https://us-central1-TU_PROJECT.cloudfunctions.net/sendCode
Function URL (verifyCode): https://us-central1-TU_PROJECT.cloudfunctions.net/verifyCode
```

**La URL base** que necesitas es la parte común:

```
https://us-central1-TU_PROJECT.cloudfunctions.net
```

---

## Paso 6 · Probar el backend antes de tocar la app

```bash
# Enviar código
curl -X POST "https://us-central1-TU_PROJECT.cloudfunctions.net/sendCode" \
  -H "Content-Type: application/json" \
  -d '{"email":"tucorreo@gmail.com"}'
# → {"ok":true}

# Verificar (mira el correo para el código)
curl -X POST "https://us-central1-TU_PROJECT.cloudfunctions.net/verifyCode" \
  -H "Content-Type: application/json" \
  -d '{"email":"tucorreo@gmail.com","code":"123456"}'
# → {"ok":true}
```

Si ves `{"ok":true}` y te llega el correo, el backend funciona.

---

## Paso 7 · Conectar la app

Edita [`app/src/main/java/com/lokko/applock/MailerConfig.kt`](../app/src/main/java/com/lokko/applock/MailerConfig.kt):

```kotlin
object MailerConfig {
    const val BASE_URL = "https://us-central1-TU_PROJECT.cloudfunctions.net"
    const val API_KEY = ""   // opcional: solo si definiste APP_API_KEY
}
```

Y recompila:

```bash
./gradlew assembleDebug
adb install -r -d app/build/outputs/apk/debug/app-debug.apk
```

En cuanto `BASE_URL` no esté vacío, la app cambia sola de comportamiento:

| | MODO PRUEBA (URL vacía) | MODO REAL (URL puesta) |
|---|---|---|
| ¿Se envía correo? | ❌ No | ✅ Sí, por Resend |
| ¿Dónde se ve el código? | En pantalla | **Solo en tu correo** |
| ¿Verificación real? | ❌ | ✅ El servidor valida el hash |
| Texto en la app | "MODO PRUEBA · sin servidor de correo" | "Código enviado a tu correo" |

---

## Alternativa sin Firebase: Cloudflare Worker

Si no quieres Firebase, esto hace lo mismo y es gratis.

```js
// index.js — Cloudflare Worker
export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    if (req.method !== "POST") return new Response("Method not allowed", { status: 405 });

    const { email, code } = await req.json();
    const key = "code:" + email.toLowerCase();

    if (url.pathname === "/sendCode") {
      const newCode = String(Math.floor(100000 + Math.random() * 900000));
      await env.KV.put(key, newCode, { expirationTtl: 600 });

      const r = await fetch("https://api.resend.com/emails", {
        method: "POST",
        headers: {
          Authorization: `Bearer ${env.RESEND_KEY}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          from: "Lokko <seguridad@tudominio.com>",
          to: [email],
          subject: "Lokko · tu código",
          html: `<h2>Tu código es ${newCode}</h2><p>Caduca en 10 minutos.</p>`,
        }),
      });
      return new Response(JSON.stringify({ ok: r.ok }), {
        headers: { "Content-Type": "application/json" },
      });
    }

    if (url.pathname === "/verifyCode") {
      const stored = await env.KV.get(key);
      if (stored && stored === code) {
        await env.KV.delete(key);
        return new Response(JSON.stringify({ ok: true }), {
          headers: { "Content-Type": "application/json" },
        });
      }
      return new Response(JSON.stringify({ ok: false }), {
        headers: { "Content-Type": "application/json" },
      });
    }

    return new Response("Not found", { status: 404 });
  },
};
```

---

## Seguridad (importante)

- ✅ El código se genera en el **servidor**, nunca en el teléfono.
- ✅ Se guarda **hasheado** (SHA-256) con caducidad y contador de intentos.
- ✅ Firestore está cerrado al cliente (`allow read, write: if false`).
- ✅ La API key de Resend vive en **Secrets** de Firebase, nunca en el APK.
- ✅ Límite de reenvío (45 s) y máximo de 6 intentos.

---

## Coste

- Firebase Functions: cuota gratuita de **2 M invocaciones/mes** (Blaze).
- Firestore: 50 k lecturas / 20 k escrituras diarias gratis.
- Resend: **100 correos/día** gratis.

Para un bloqueador personal no vas a pagar nada.

---

## ⚠️ Errata frecuente en el correo

En la captura escribiste `martty84@gmail.comm` (**doble m**). Con ese correo el código
**nunca llegará**, aunque el backend funcione.

La app ahora avisa automáticamente:

```
⚠ ¿Quisiste escribir martty84@gmail.com? Así el código no llegará.
```

Corrige el correo antes de pulsar "Enviar código".

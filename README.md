![Vigía para Vocci: ¿tu anillo sigue grabando?](docs/banner.png)

# Vigía para Vocci · Ring Guard for Vocci

App de Android que te avisa, con una vibración en el móvil y en el reloj, si tu anillo Vocci se queda grabando. La hicimos en [GadgetLab](https://gadgetlab.ai) porque más de una vez dejamos el anillo grabando sin querer.

No es una app oficial de Vocci. Gratis, sin anuncios y sin permiso de Internet.

**[📲 Descárgala en Google Play](https://play.google.com/store/apps/details?id=ai.gadgetlab.vigia)**

> 📺 **¿No conoces el anillo Vocci?** Lo probamos a fondo y enseñamos esta app en [este vídeo](https://youtu.be/TalIl9egbE8) ([la Vigía empieza en el 11:15](https://youtu.be/TalIl9egbE8?t=675)).
>
> [![Anillo VOCCI: hablo con mis agentes de IA desde el anillo](https://img.youtube.com/vi/TalIl9egbE8/hqdefault.jpg)](https://youtu.be/TalIl9egbE8)

**Español** · [English](#english)

![La app vigilando y avisando](capturas/02-grabando-noche.png)

## Qué hace

- Mientras el anillo graba, el móvil vibra cada cierto tiempo (15 s, 30 s, 1 min o 2 min, a tu elección).
- El aviso llega también al reloj, si tu reloj enseña las notificaciones del móvil.
- Enseña cuánto tiempo lleva grabando, con un botón «Ya lo sé» para callar los avisos de esa grabación.
- Puedes dejar un margen antes del primer aviso, para las notas que grabas a propósito.

## Cómo lo sabe

La app de Vocci pone una notificación fija («Taking notes») mientras el anillo graba. La Vigía lee las notificaciones de Vocci, y solo las de Vocci, y avisa mientras esa siga ahí. No toca el anillo ni la cuenta de Vocci.

## Lo que pide y por qué

| Permiso | Para qué |
| --- | --- |
| Acceso a notificaciones | Saber cuándo Vocci dice que el anillo graba. Es el permiso delicado: Android deja leer todas las notificaciones, pero el código solo mira las del paquete de Vocci (`Vocci.kt`). |
| Mostrar notificaciones | El cronómetro y el aviso que llega al reloj. |
| Aparecer encima | Opcional. Para volver a abrir Vocci sola cuando se queda en segundo plano (ver «Límites»). |
| Vibrar y mantener el móvil despierto | Los avisos con la pantalla apagada. |

**No tiene permiso de Internet**: no puede enviar nada a ningún sitio. Solo guarda tus ajustes, en el móvil.

## Instalarla

### Desde Google Play (lo más fácil)

Está en Google Play como **Vigía para Vocci**: [instálala desde aquí](https://play.google.com/store/apps/details?id=ai.gadgetlab.vigia). Se actualiza sola, como cualquier app.

### Desde un ordenador, sin Play

> Si abres el APK desde el navegador del móvil, Google Play Protect **bloquea la instalación** («Aplicación bloqueada para proteger tu dispositivo»). Lo hace con cualquier app de fuera de Google Play que pida acceso a notificaciones. No es un fallo de la app ni de tu móvil. Por eso, sin Play, se instala desde un ordenador.

Lo más cómodo es pedírselo a tu agente. Copia y pega:

```text
Quiero instalar en mi móvil Android la app https://github.com/GadgetLabAI/vigia-vocci
Lee el código y dime si ves algo raro. Si está bien, descarga el APK de la última
versión, comprueba su huella SHA-256 con la publicada y guíame para activar la
depuración USB e instalarla con adb.
```

A mano:

1. Descarga el APK de la [última versión](https://github.com/GadgetLabAI/vigia-vocci/releases/latest) en el ordenador y comprueba su huella SHA-256 con la que publicamos allí.
2. En el móvil, activa las opciones de desarrollador y la depuración USB, y conéctalo por cable.
3. `adb install vigia-vocci-1.0.1.apk`
4. Al terminar puedes volver a apagar la depuración USB.

### Después, en el móvil

1. Abre la app y sigue los tres pasos de «Puesta en marcha».
2. Si Android dice que el acceso a notificaciones es un «ajuste restringido»: Ajustes → Aplicaciones → Vigía Vocci → los tres puntos de arriba → «Permitir ajustes restringidos», y vuelve a intentarlo.
3. En el reloj, activa las notificaciones de «Vigía Vocci» en la app del reloj.

Antes de instalarla, pide a tu agente que lea este código y te diga si ve algo raro. Son cinco archivos de Kotlin.

## Límites

- **Puedes cerrar la app.** Lo que vigila es un servicio que Android mantiene en marcha mientras tenga el acceso a notificaciones; no hace falta dejarla abierta ni anclarla.
- Funciona mientras el anillo esté conectado al móvil por Bluetooth. Si grabas lejos del móvil, no se entera.
- **Después de reiniciar el móvil, de actualizarse Vocci o de cerrarla, desbloquea el móvil una vez.** En ese estado Vocci sigue sincronizando, pero deja de decir cuándo graba. La Vigía te avisa una vez y, al desbloquear, abre Vocci sola unos segundos y te devuelve a la pantalla de inicio (si le diste «Aparecer encima»). A partir de ahí vuelve a funcionar con el móvil en el bolsillo.
- Depende de un texto de la app de Vocci. Si Vocci lo cambia, la app te lo dirá y habrá que actualizarla.
- Probada en un Samsung Galaxy S26 Ultra con Galaxy Watch 8. Android 8 o superior.

## Compilarla

```bash
cd android
./gradlew assembleDebug
```

Hace falta el SDK de Android (API 35) y JDK 17. La versión pública está firmada con la clave de GadgetLab; su huella es `3F:86:05:51:34:65:71:C1:E1:B1:32:F2:D9:79:97:BF:FD:2C:7E:1A:F8:26:42:72:F8:71:C1:2C:6B:68:5B:24`.

## Licencia

Código bajo licencia MIT. La tipografía Bricolage Grotesque va con su licencia OFL (`Bricolage-OFL.txt`).

---

## English

![Ring Guard for Vocci: is your ring still recording?](docs/banner-en.png)

An Android app that buzzes your phone and your watch while your Vocci ring keeps recording. Made by [GadgetLab](https://gadgetlab.ai). Not an official Vocci app. Free, no ads, no Internet permission. **[Get it on Google Play](https://play.google.com/store/apps/details?id=ai.gadgetlab.vigia)**.

- **How it works:** the Vocci app shows an ongoing “Taking notes” notification while the ring records. Ring Guard reads the Vocci notifications, and only those, and alerts you while that one is there.
- **Permissions:** notification access (to see the Vocci notification), notifications (timer and watch alert), “Appear on top” (optional, to reopen Vocci when it is left in the background), vibration and wake lock. No Internet permission, so it cannot send anything anywhere.
- **Install:** the easiest way is [Google Play](https://play.google.com/store/apps/details?id=ai.gadgetlab.vigia) (listed as “Vigía para Vocci”). Without Play: in many countries Google Play Protect blocks the APK when opened from the browser (“App blocked to protect your device”), because the app needs notification access. Install it from a computer instead: download the APK from [Releases](https://github.com/GadgetLabAI/vigia-vocci/releases/latest), check its SHA-256, enable USB debugging and run `adb install vigia-vocci-1.0.1.apk` (or ask your agent to do it with you). If Android says notification access is a restricted setting, open App info, tap the three dots and choose “Allow restricted settings”. On Samsung phones you may need to turn off Auto Blocker first.
- **Limits:** you can close the app, it keeps watching (Android keeps its service running). The ring must be connected to the phone. After restarting the phone, updating Vocci or closing it, unlock the phone once; from then on it works with the phone in your pocket.

# Ona · 0.1-dev

Client Android experimental, privat i no oficial per a 3Cat. Desenvolupat amb Kotlin, Jetpack Compose i AndroidX Media3.

## Compilació
JDK 17, Android SDK 35, Gradle 8.9. Obre el directori amb Android Studio o executa `gradle :app:assembleDebug :app:testDebugUnitTest`. APK: `app/build/outputs/apk/debug/app-debug.apk`. Android mínim: 8.0 (API 26). Encara no verificat en dispositiu físic.

## Prototip
- TV3 i Catalunya Ràdio, resolució HLS segons la resposta geogràfica oficial.
- Una sola instància d'ExoPlayer dins MediaSessionService; la UI es connecta amb MediaController.
- Àudio en segon pla, focus d'àudio, controls del sistema.
- Salts de 15/60 segons, barra temporal i tornar al directe quan el stream ho permet.
- PiP automàtic per vídeo si el dispositiu i els permisos ho permeten.
- Errors visibles i possibilitat de reintentar seleccionant el canal.
- Pendents: Chromecast real, catàleg, minireproductor entre pantalles, persistència, proves en dispositiu i verificació de manifests.

## Fonts i límits
La resolució s'inspira en el protocol públic documentat a https://github.com/streamlink/streamlink/blob/master/src/streamlink/plugins/tv3cat.py, amb implementació pròpia. La disponibilitat depèn de 3Cat: https://www.3cat.cat/atencio/com-veure-i-escoltar/. No s'allotja contingut ni s'eludeixen DRM, autenticació o restriccions territorials. API no oficial, pot canviar. La compatibilitat real dels streams i la durada DVR encara s'han de provar.

## Proves manuals
1. Obre Catalunya Ràdio, bloqueja el mòbil, torna a l'app: només una font d'àudio.
2. Canvia ràpidament entre TV3 i ràdio, i gira el dispositiu.
3. Prova salts i retorn al directe; si no hi ha finestra temporal, els controls han d'estar desactivats.
4. Durant TV3, prem Inici: comprova PiP; tanca'l i comprova l'estat de reproducció.
5. Desconnecta i recupera la xarxa; comprova que es mostren errors i que es pot reintentar.

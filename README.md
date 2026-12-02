# Ona · 0.3-dev

Client Android experimental, privat i no oficial per escoltar Catalunya Ràdio i veure TV3. Android 8.0 (API 26) o posterior.

## Instal·lació de l'APK de prova

Obre [Android debug a GitHub Actions](https://github.com/arnaujunquera/3cat-alternatiu/actions/workflows/android.yml) amb el compte que té accés al repositori. Entra a l'execució correcta de la versió que vols provar i descarrega l'artefacte **Ona-debug**. Extreu el ZIP, obre `app-debug.apk` al mòbil i autoritza la instal·lació des de l'aplicació amb què l'has obert si Android ho demana.

Descarrega [Ona 0.3-dev](https://github.com/arnaujunquera/3cat-alternatiu/actions/runs/46772793051/artifacts/15553086626). Si tens la 0.2-dev, desinstal·la-la abans d'instal·lar la nova versió perquè les signatures de depuració són diferents. Android esborra les dades locals de l'app en desinstal·lar-la.

La [compilació de la 0.3-dev](https://github.com/arnaujunquera/3cat-alternatiu/actions/runs/46772793051) correspon al commit `1366495`. El SHA-256 de l'APK és `52354dbfe12956fa4beefed556bd2bfc969bf0d78d3c71cd6c63f807f886f651`.

## Compilació i proves

Calen JDK 17, Android SDK 35 i Gradle 8.9. Des de l'arrel del projecte:

```sh
gradle :app:assembleDebug :app:testDebugUnitTest
```

L'APK signat per a depuració es genera a `app/build/outputs/apk/debug/app-debug.apk`. El workflow executa les proves abans de publicar l'artefacte. La [primera execució](https://github.com/arnaujunquera/3cat-alternatiu/actions/runs/46754021500) es va aturar amb el codi 127 perquè `sdkmanager` no era al PATH. El workflow ara l'invoca des de l'SDK del runner.

## Reproducció

- Tant a TV3 com a Catalunya Ràdio, el botó central alterna entre reproducció i pausa. Les dobles fletxes laterals retrocedeixen o avancen 15 segons. Són els mateixos controls a la pantalla completa de TV3.
- A Catalunya Ràdio, «Temporitzador» permet triar 1, 5, 15, 30, 45 o 60 minuts. Toca el compte enrere per canviar el termini o desactivar-lo. El servei pausa la ràdio al venciment encara que hagis sortit de l'app o apagat la pantalla. Canviar a TV3 cancel·la el temporitzador.
- A TV3, «Pantalla completa» obre el vídeo en horitzontal. Toca el vídeo per mostrar o amagar els controls. El botó de reduir o el gest Enrere recuperen la vista normal.
- Mentre TV3 es reprodueix, prem Inici o el botó de finestra flotant per obrir la imatge en imatge. Enrere des de la vista normal també obre la finestra. Android ha de permetre la imatge en imatge per a Ona.

La [compilació de la 0.2-dev](https://github.com/arnaujunquera/3cat-alternatiu/actions/runs/46769772243) correspon al commit `5f33c15`. SHA-256 de l'APK signat: `7118edb08407faa326cd209f5cca83896cdf9bb8432ac170777cbeb691e60cfa`. A l'emulador Android 15, prem Inici un cop acabat el gir a pantalla completa. En una prova, prémer-lo durant el gir va obrir l'escriptori sense activar el PiP.

- Un sol ExoPlayer dins de MediaSessionService gestiona el so, el focus d'àudio i els controls del sistema. La interfície i el PiP fan servir el mateix MediaController. La ràdio pot continuar amb la pantalla apagada.
- Els salts de ±15 segons i la barra fan servir la finestra que comunica Media3. «Tornar al directe» recupera la posició en directe que indica el reproductor.
- Les càrregues HLS admeten fins a 12 reintents consecutius amb espera progressiva davant de fallades recuperables. Els errors HTTP 401, 403 i 451 aturen el reintent de càrrega. Després d'un error persistent es pot tornar a seleccionar el canal.

## Fonts i comprovació dels directes

L'app consulta la [zona de l'oient](https://dinamics.ccma.cat/geo.json) i l'API pública que alimenta els directes de [TV3](https://www.3cat.cat/3cat/directes/tv3/) i [Catalunya Ràdio](https://www.3cat.cat/3cat/directes/catalunya-radio/). La petició és `https://api-media.ccma.cat/pvideo/media.jsp?media=video&versio=vast&idint=CANAL&profile=pc_3cat&desplacament=0`, on CANAL és `tv3` o `cr`.

El selector segueix l'ordre de zones del [reproductor de 3Cat](https://statics.3cat.cat/js/geoZoneHandler.min.js). Dins de Catalunya prioritza CATALUNYA, després ESPANYA i finalment TOTS. Des de la resta d'Espanya admet ESPANYA i TOTS. A la zona internacional només admet TOTS. Si el programa publica drets territorials, la zona de l'oient ha d'estar permesa. Només s'accepten fonts HLS amb HTTPS. L'app no allotja contingut ni obté claus DRM.

L'1 de desembre de 2026 la prova de xarxa des de CATALUNYA va obtenir els manifests mestres i les llistes de variants dels dos canals, i una lectura parcial HTTP 206 de cada segment de mostra. TV3 oferia vídeo H.264 i una pista catalana AAC. Catalunya Ràdio oferia AAC sota la zona TOTS. Les dues llistes mostraven 1.200 segments de 6 segons (2 hores de finestra en aquell moment). La disponibilitat i la finestra depenen de 3Cat.

## Resultats del primer APK

La [compilació de `14c7e07`](https://github.com/arnaujunquera/3cat-alternatiu/actions/runs/46765188481) va passar les 12 proves unitàries. L'[artefacte Ona-debug](https://github.com/arnaujunquera/3cat-alternatiu/actions/runs/46765188481/artifacts/15549897198) conté l'APK amb SHA-256 `ac04781dbb612eadfad54b66a715cb35d5d420ac6dd90c7568172bcb995dbd4e`. La signatura APK v2 es va verificar amb `apksigner`. Cada runner genera una clau de depuració i Android pot rebutjar una actualització d'una altra compilació si la signatura és diferent.

A l'emulador Android 15 (API 35), l'APK es va instal·lar i MediaSession va arribar a PLAYING amb tots dos directes. Catalunya Ràdio va seguir reproduint-se amb la pantalla apagada. TV3 va entrar en PiP en prémer Inici. Android va registrar una sola pista d'àudio activa d'Ona en aquestes comprovacions. Després de retrocedir 60 segons, la interfície mostrava el diferit respecte del punt de directe de Media3. En prémer «Tornar al directe» va tornar a mostrar «En directe».

Durant les proves, una interrupció controlada del transport va fer passar TV3 de PLAYING a BUFFERING. En restablir-lo va tornar a PLAYING sense intervenció. Com que el DNS de l'emulador no resolia els dominis, les connexions HTTPS reals de l'emulador van passar per un túnel local al mateix ordinador, amb validació TLS a Android i la mateixa sortida territorial. La prova física en un telèfon i l'escolta pels altaveus continuen pendents.

## Proves al mòbil

1. Reprodueix Catalunya Ràdio, bloqueja el mòbil i torna a l'app. Comprova que continua una sola emissió i que els controls del sistema permeten pausar-la.
2. Alterna ràpidament entre TV3 i ràdio i gira el dispositiu. Comprova que sents només el canal seleccionat.
3. Prova els dos salts, la barra i el retorn al directe. Sense finestra temporal els salts i la barra han de quedar desactivats.
4. Durant TV3, prem Inici i comprova el PiP si està autoritzat al dispositiu.
5. Talla breument la connexió i recupera-la. Prova també una interrupció llarga i torna a seleccionar el canal si s'esgoten els reintents.

## Millores pendents

- [ ] **Signatura estable dels APK.** Permetre que Android actualitzi Ona conservant les dades de l'app.
- [ ] **Controls del directe.** A TV i ràdio, quan la reproducció sigui al punt de directe, mostrar un únic indicador «En directe» sense acció i desactivar «Avança 15 segons». Quan la reproducció quedi en diferit, l'indicador passarà a ser el botó «Tornar al directe» i es recuperarà l'avanç, limitat al punt de directe.
- [ ] **Més canals en directe.** Afegir un selector «Més canals» i permetre triar quins apareixen a l'inici.
- [ ] **Chromecast.** Enviar TV o ràdio al televisor, controlar la reproducció des del mòbil i evitar l'àudio duplicat en connectar o desconnectar.
- [ ] **Icones de l’aplicació.** Crear una icona adaptativa pròpia d’Ona per a la pantalla d’inici i el calaix d’aplicacions d’Android.
- [ ] **Reescriure el README.** Obrir amb una descripció breu d’Ona, l’enllaç a l’APK vigent i els passos per instal·lar-lo o actualitzar-lo. Resumir les funcions disponibles, conservar les instruccions de compilació i proves, i retirar els detalls obsolets de les primeres compilacions.

Per a més endavant queden el catàleg de sèries i pòdcasts, el cercador, els favorits del catàleg, l'historial i el minireproductor entre pantalles.

# Ona · 0.4.0

Client Android experimental, privat i no oficial per escoltar Catalunya Ràdio i veure TV3. Android 8.0 (API 26) o posterior.

## Instal·lació de l'APK de prova

Descarrega [Ona 0.4.0](https://github.com/arnaujunquera/3cat-alternatiu/actions/runs/46839123983/artifacts/15584545182) amb el compte que té accés al repositori. Extreu el ZIP, obre `Ona.apk` al mòbil i autoritza la instal·lació des de l'aplicació amb què l'has obert si Android ho demana. Les versions posteriors es publiquen a [Android APK a GitHub Actions](https://github.com/arnaujunquera/3cat-alternatiu/actions/workflows/android.yml) amb el nom d'artefacte **Ona-Android**.

Si tens una versió anterior amb signatura de depuració (com la 0.3-dev distribuïda), cal desinstal·lar-la una vegada abans d'instal·lar la 0.4.0. Android esborra les dades locals en aquest pas. A partir de la 0.4.0, obre l'APK nou i tria **Actualitza**. La icona d'Ona té quatre barres corall sobre fons fosc i admet el color del tema als llançadors compatibles.

## Compilació i proves

Calen JDK 17, Android SDK 35 i Gradle 8.9. Des de l'arrel del projecte:

```sh
gradle :app:assembleDebug :app:testDebugUnitTest
```

La compilació local de depuració genera `app/build/outputs/apk/debug/app-debug.apk` amb la clau local del desenvolupador. Per distribuir una versió, incrementa `versionCode` a `app/build.gradle.kts`. A `main`, el workflow compila i prova la variant `release`, alinea l'APK i el signa amb `apksigner`. Només publica l'artefacte si el certificat coincideix amb l'empremta SHA-256 prevista.

El paquet és `cat.ona.player`. L'empremta SHA-256 del certificat de distribució és `d11feb8ba8b15d864539e04abab251a923d35a4b871dc7cace7dcf2bebc9f17e`. Per recuperar la signatura, restaura els secrets d'Actions `ONA_KEYSTORE_BASE64` (el PKCS#12 original codificat en Base64, àlies `ona`) i `ONA_KEYSTORE_PASSWORD` (la seva contrasenya).

A Android 15 s'ha comprovat l'actualització entre dues compilacions independents amb aquesta clau, del `versionCode` 3 al 4. Android ha conservat un fitxer de dades de l'app i la preferència de finestra flotant.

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

La [compilació de `14c7e07`](https://github.com/arnaujunquera/3cat-alternatiu/actions/runs/46765188481) va passar les 12 proves unitàries. L'[artefacte Ona-debug](https://github.com/arnaujunquera/3cat-alternatiu/actions/runs/46765188481/artifacts/15549897198) conté l'APK amb SHA-256 `ac04781dbb612eadfad54b66a715cb35d5d420ac6dd90c7568172bcb995dbd4e`. La signatura APK v2 es va verificar amb `apksigner`. A les primeres compilacions, cada runner generava una clau de depuració diferent.

A l'emulador Android 15 (API 35), l'APK es va instal·lar i MediaSession va arribar a PLAYING amb tots dos directes. Catalunya Ràdio va seguir reproduint-se amb la pantalla apagada. TV3 va entrar en PiP en prémer Inici. Android va registrar una sola pista d'àudio activa d'Ona en aquestes comprovacions. Després de retrocedir 60 segons, la interfície mostrava el diferit respecte del punt de directe de Media3. En prémer «Tornar al directe» va tornar a mostrar «En directe».

Durant les proves, una interrupció controlada del transport va fer passar TV3 de PLAYING a BUFFERING. En restablir-lo va tornar a PLAYING sense intervenció. Com que el DNS de l'emulador no resolia els dominis, les connexions HTTPS reals de l'emulador van passar per un túnel local al mateix ordinador, amb validació TLS a Android i la mateixa sortida territorial. La prova física en un telèfon i l'escolta pels altaveus continuen pendents.

## Proves al mòbil

1. Reprodueix Catalunya Ràdio, bloqueja el mòbil i torna a l'app. Comprova que continua una sola emissió i que els controls del sistema permeten pausar-la.
2. Alterna ràpidament entre TV3 i ràdio i gira el dispositiu. Comprova que sents només el canal seleccionat.
3. Prova els dos salts, la barra i el retorn al directe. Sense finestra temporal els salts i la barra han de quedar desactivats.
4. Durant TV3, prem Inici i comprova el PiP si està autoritzat al dispositiu.
5. Talla breument la connexió i recupera-la. Prova també una interrupció llarga i torna a seleccionar el canal si s'esgoten els reintents.

## Millores pendents

- [ ] **Controls del directe.** A TV i ràdio, amagar «Tornar al directe» i desactivar «Avança 15 segons» quan la reproducció sigui al punt de directe. En diferit, mostrar «Tornar al directe» i habilitar l’avanç de 15 segons fins al punt de directe.
- [ ] **Corregir el comptador «En diferit».** Durant la reproducció, el retard mostrat passa de −22:45 a −22:40, torna a −22:45 i repeteix el cicle. A velocitat normal i sense pauses ni salts, el comptador ha de reflectir la distància real al directe i mantenir-se estable mentre aquesta distància es mantingui.
- [ ] **Programa en emissió.** Valorar mostrar el nom del programa que s'està emetent a cada canal de TV o ràdio i actualitzar-lo quan canviï, segons la informació disponible de 3Cat.
- [ ] **Més canals en directe.** Afegir un selector «Més canals» i permetre triar quins apareixen a l'inici.
- [ ] **Chromecast.** Enviar TV o ràdio al televisor, controlar la reproducció des del mòbil i evitar l'àudio duplicat en connectar o desconnectar.
- [ ] **Reescriure el README.** Obrir amb una descripció breu d’Ona, l’enllaç a l’APK vigent i els passos per instal·lar-lo o actualitzar-lo. Resumir les funcions disponibles, conservar les instruccions de compilació i proves, i retirar els detalls obsolets de les primeres compilacions.

Per a més endavant queden el catàleg de sèries i pòdcasts, el cercador, els favorits del catàleg, l'historial i el minireproductor entre pantalles.

# Ona

Ona és una aplicació privada i no oficial per seguir els directes i els continguts a la carta de 3Cat a Android 8 o posterior i a iOS 16 o posterior.

**[Descarrega Ona 0.7.1 per a Android](https://github.com/arnaujunquera/3cat-alternatiu/releases/download/v0.7.1/Ona.apk)** amb el compte que té accés al repositori. Obre l’APK al mòbil i, si Android ho demana, permet la instal·lació des de l’aplicació amb què l’has obert. Si tens la 0.4.0 o posterior, tria **Actualitza**. Les versions antigues amb signatura de depuració requereixen desinstal·lar-les primer, cosa que esborra les dades locals.

## Escoltar i mirar

- Toca un canal per començar. A **Més canals**, toca el nom per reproduir-lo o marca la casella per tenir-lo a l’inici. TV3 i Catalunya Ràdio hi apareixen d’entrada. També hi trobaràs 3CatInfo, Esport3, SX3, 33, iCat, Catalunya Música i Catalunya Informació.
- **Ara en antena** mostra el programa que 3Cat anuncia en aquell moment, també quan escoltes en diferit. La informació s’actualitza cada minut mentre la pantalla d’Ona és visible.
- Quan hi ha una finestra temporal disponible, pots arrossegar la barra o fer salts de 15 segons. En diferit apareix **Tornar al directe**. En arribar al directe desapareix i el salt endavant queda desactivat.
- La ràdio continua amb la pantalla apagada. **Temporitzador** permet pausar-la al cap d’1, 5, 15, 30, 45 o 60 minuts. En canviar a televisió es cancel·la.
- Durant el vídeo al mòbil, toca la icona de pantalla completa o prem Inici per obrir la finestra flotant. Android ha de permetre la imatge en imatge per a Ona.
- Per enviar un directe a un **Chromecast**, connecta el mòbil i el receptor a la mateixa xarxa i obre el selector Cast de la capçalera. En transferir una emissió s’obre el directe al receptor. En desconnectar, prem reproduir per continuar al mòbil. El receptor ha de poder accedir al directe des de la seva ubicació.

## Catàleg i represa

A **Cerca al catàleg**, tria televisió o ràdio i pòdcasts. Hi trobaràs els últims episodis i podràs cercar per títol o per programa. Les miniatures i el nom del programa ajuden a identificar cada contingut. Si 3Cat només indica el canal, Ona el mostra amb l’etiqueta «Canal». Toca un programa per llegir-ne la sinopsi i veure’n els episodis i **Més resultats** per continuar explorant.

**Continua** mostra primer el contingut més recent que has deixat a mitges. Toca’l per reprendre’l. El progrés es desa en aquest dispositiu i els episodis acabats desapareixen de la llista.

Ona utilitza les fonts HTTPS que publica 3Cat per a la zona de l’oient. La programació, els drets i la finestra de diferit depenen del canal. Els favorits del catàleg, l’historial complet i el minireproductor entre pantalles queden per a més endavant.

## Pausa i controls d’Android

En pausar una emissió, Ona desa el canal i l’instant de la retransmissió al mòbil. Si Android tanca el procés, obre Ona i toca **Reprèn**. Si l’instant ha sortit de la finestra de diferit, la reproducció comença al directe. La sessió multimèdia publica una caràtula de ràdio o televisió i admet la represa des dels controls compatibles. La visibilitat de la fitxa i de Fluid Cloud depèn del sistema i del fabricant.

## iPhone i iPad

La versió nativa per a iOS 16 o posterior és a `ios/`. Inclou els nou canals, selecció de canals a l’inici, directe i diferit, temporitzador de ràdio, controls del sistema, vídeo en pantalla completa, imatge en imatge i AirPlay.

En un Mac amb Xcode i XcodeGen, executa `cd ios && xcodegen generate && open Ona.xcodeproj`. Per instal·lar-la al teu iPhone, tria el teu equip a **Signing & Capabilities**, assigna un identificador disponible i executa l’esquema Ona al dispositiu. [Ona iOS a GitHub Actions](https://github.com/arnaujunquera/3cat-alternatiu/actions/workflows/ios.yml) genera una app per al simulador i comprova la compilació per a dispositiu sense signar.

## Compilació i proves

Amb JDK 17, Android SDK 35 i Gradle 8.9, executa des de l’arrel del projecte

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
```

L’APK de depuració es genera a `app/build/outputs/apk/debug/app-debug.apk`. Per provar Cast d’extrem a extrem cal un receptor compatible i Google Play Services al mòbil.

A cada canvi de `main`, [Android APK](https://github.com/arnaujunquera/3cat-alternatiu/actions/workflows/android.yml) executa les proves de release i publica l’artefacte **Ona-Android** amb l’APK signat. La clau de distribució del paquet `cat.ona.player` es configura amb els secrets `ONA_KEYSTORE_BASE64` (PKCS#12, àlies `ona`) i `ONA_KEYSTORE_PASSWORD`. El workflow verifica el certificat SHA-256 `d11feb8ba8b15d864539e04abab251a923d35a4b871dc7cace7dcf2bebc9f17e` abans de publicar l’artefacte.

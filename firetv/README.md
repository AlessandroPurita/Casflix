# App Casflix per Fire TV

Prima bozza dell'app Android TV nativa: legge `GET /api/movies`, mostra le copertine e riproduce lo stream MKV del server Casflix con Media3. L'app resta intenzionalmente separata dal server Java per poterla sviluppare e installare come APK.

## Requisiti per compilare

- Android Studio installato sul PC.
- Android SDK Platform 35 (Android Studio può scaricarlo al primo avvio del progetto).
- JDK 17 o successivo; Android Studio include un runtime Java selezionabile in **Settings > Build, Execution, Deployment > Build Tools > Gradle > Gradle JDK**.
- Gradle 8.13 per generare il wrapper la prima volta. Android Gradle Plugin 8.13.2 richiede Gradle 8.13; la [guida ufficiale di Gradle](https://docs.gradle.org/current/userguide/installation.html) spiega come installarlo su Windows.

Apri la cartella `firetv` in Android Studio. Se manca il wrapper Gradle, scarica il [pacchetto binario Gradle 8.13](https://services.gradle.org/distributions/gradle-8.13-bin.zip), estrailo (per esempio in `C:\Gradle\gradle-8.13`) e rendi disponibile la cartella `bin` in PowerShell:

```powershell
$env:Path += ";C:\Gradle\gradle-8.13\bin"
```

Poi, da PowerShell nella cartella `firetv`, esegui una volta:

```powershell
gradle wrapper --gradle-version 8.13
```

Poi sincronizza il progetto in Android Studio oppure compila da PowerShell:

```powershell
.\gradlew.bat assembleDebug
```

L'APK di prova viene creato qui:

```text
firetv\app\build\outputs\apk\debug\app-debug.apk
```

## Collegare l'app a Casflix

1. Avvia il server Casflix sul PC o portatile che contiene la cartella dei film, sulla porta 8080.
2. Collega Fire TV e computer alla stessa rete domestica.
3. Sul computer esegui `ipconfig` e annota l'indirizzo IPv4 del computer, per esempio `192.168.1.25`.
4. Apri Casflix sulla TV e inserisci `http://192.168.1.25:8080`, sostituendo l'IP con quello del tuo computer.
5. Se Windows Firewall lo chiede, consenti Java sulle reti private di casa.

L'indirizzo viene salvato sull'app. La rete deve consentire ai dispositivi Wi-Fi di comunicare tra loro; alcune reti ospiti isolano i client.

## Installare l'APK sulla Fire TV con ADB

1. Installa Android Studio sul computer e, da **SDK Manager > SDK Tools**, installa **Android SDK Platform-Tools** (includono `adb`).
2. Sulla Fire TV apri **Impostazioni > La mia Fire TV > Opzioni sviluppatore**. Attiva **Debug ADB** e **Installa app sconosciute**. Se non vedi Opzioni sviluppatore, in **La mia Fire TV > Informazioni** seleziona il nome del dispositivo sette volte.
3. In **Impostazioni > La mia Fire TV > Informazioni > Rete**, annota l'IP della Fire TV. Computer e TV devono essere sulla stessa rete.
4. In PowerShell, collegati alla TV usando il suo IP (Amazon documenta le porte da 5555 a 5585; 5555 è il valore tipico):

   ```powershell
   adb connect 192.168.1.40:5555
   adb devices
   ```

   Conferma la richiesta di debug che compare sul televisore.

5. Installa l'APK creato al passaggio precedente:

   ```powershell
   adb install -r ".\app\build\outputs\apk\debug\app-debug.apk"
   ```

   Esegui questo comando dalla cartella `firetv`; se l'APK è in un'altra cartella, usa il percorso completo. L'opzione `-r` reinstalla gli aggiornamenti conservando l'indirizzo Casflix salvato.

6. Avvia Casflix dalla sezione **Le tue app** della Fire TV. Alla prima apertura inserisci l'IP del computer seguito da `:8080`.

Se `adb` non viene riconosciuto, aggiungi la cartella `platform-tools` dell'SDK al `PATH`, oppure apri PowerShell direttamente in quella cartella e ripeti i comandi. Per disinstallare la bozza:

```powershell
adb uninstall it.casflix.firetv
```

## Stato della bozza

- Catalogo e copertine da `/api/movies` e `/api/movies/{id}/cover`.
- Griglia navigabile con le frecce e selezione del telecomando.
- Indirizzo del server configurabile dalla TV e conservato tra gli avvii.
- Riproduzione con Media3/ExoPlayer e supporto del contenitore Matroska. Il risultato dipende anche dai codec supportati dalla specifica Fire TV; va verificato con i film reali.
- Il server Casflix usa HTTP senza autenticazione: mantienilo sulla rete domestica fidata e non esporre la porta 8080 su Internet.

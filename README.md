# Casflix

Casflix sta diventando un sistema autonomo e modulare per importare, catalogare e riprodurre la propria raccolta video. La cartella dei film e il catalogo appartengono a Casflix; non è richiesta l'installazione di Jellyfin.

## Architettura

Per un'applicazione multimediale domestica, conviene separare le responsabilità e far dipendere l'interfaccia dalle funzioni offerte dal sistema, non dai dettagli dei programmi o del tipo di archivio scelti.

Una struttura di riferimento può essere divisa così:

- **Dominio**: modelli e regole proprie della raccolta, senza dipendenze da interfacce grafiche, server o strumenti esterni.
- **Applicazione**: operazioni dell'utente, come importare un disco, registrare un film o consultare la libreria.
- **Porte**: interfacce che descrivono ciò di cui l'applicazione ha bisogno, per esempio un catalogo, un motore di conversione o un servizio di metadati.
- **Adattatori**: implementazioni concrete delle porte, come archivio su file, database, HandBrake, FFmpeg o server HTTP.
- **Client**: interfacce desktop, browser e app per dispositivi TV; ciascuna usa le stesse operazioni esposte dall'applicazione o dall'API.

```mermaid
flowchart LR
    Desktop[Interfaccia di importazione] --> UseCases[Operazioni dell'applicazione]
    Tv[Browser o app TV] --> Api[API del server]
    Api --> UseCases
    UseCases --> Domain[Modelli e regole]
    UseCases --> Ports[Interfacce: catalogo e conversione]
    CatalogAdapter[Adattatore catalogo: file o database] -. implementa .-> Ports
    EncoderAdapter[Adattatore conversione: HandBrake o altro] -. implementa .-> Ports
    CatalogAdapter --> Storage[(Video e metadati)]
```

Il punto di avvio collega le interfacce agli adattatori scelti. Così, cambiare da un archivio su file a un database o da un motore di conversione a un altro non richiede di riscrivere i flussi dell'interfaccia. È utile mantenere il catalogo come fonte dei metadati e dei percorsi dei video; il server può poi esporre la libreria ai client senza assumere il ruolo di convertitore.

### Come si applica a Casflix

- `casflix.domain`: modello condiviso `Movie`.
- `casflix.catalog`: porta `MovieCatalog` e adattatore `FileMovieCatalog`, che sceglie i percorsi e salva i metadati accanto ai video.
- `casflix.transcoding`: porta `VideoTranscoder` e adattatore `HandBrakeCliTranscoder`; i comandi specifici di HandBrake restano nell'adattatore.
- `casflix.ui`: interfaccia desktop per selezionare il DVD e avviare l'importazione.
- `casflix.server`: server HTTP locale, pagina web, API del catalogo e streaming con supporto alle richieste Range.
- `casflix.application`: punto di avvio dell'interfaccia desktop, che collega le implementazioni attuali.

Casflix implementa già l'importazione, il catalogo su file e il server locale. Il client Fire TV nativo è ancora da realizzare; la riproduzione MKV nella pagina web dipende dal supporto del browser o del dispositivo. Il server non transcodifica i video.

## Funzioni attuali

- Elenca le unità disponibili e controlla se HandBrake riesce a leggere il DVD.
- Propone l'etichetta del disco come titolo, quando disponibile; il campo resta modificabile.
- Converte la traccia principale in MKV con video H.264, audio AAC e tracce italiane/inglesi quando presenti.
- Organizza i file in cartelle per titolo e anno e non sovrascrive i video esistenti.
- Registra titolo, anno e percorso in un file `.casflix.properties` accanto a ciascun video. Il catalogo può essere sostituito in futuro con un database senza cambiare il modulo di conversione.

Casflix non rimuove né aggira protezioni anticopia. HandBrake non riesce a leggere molti DVD protetti; l'applicazione non include strumenti per bypassarle.

Il progetto è distribuito con licenza MIT; consulta [LICENSE](LICENSE) per le condizioni di riuso e modifica.

Il DVD potrebbe non contenere il titolo commerciale: l'etichetta del volume può essere vuota, generica o diversa dal titolo del film. In quel caso inserisci il titolo a mano.

## Requisiti

- Windows 10 o successivo.
- Java 17 o successivo.
- HandBrakeCLI installato sul PC.
- Lettore DVD collegato al PC.
- Una cartella su disco con spazio sufficiente per l'archivio Casflix.

HandBrakeCLI è disponibile dalla [pagina ufficiale di HandBrake](https://handbrake.fr/downloads2.php). Casflix non scarica né installa programmi automaticamente.

## Avvio dal sorgente

Da PowerShell, nella cartella del progetto, compila tutti i moduli:

```powershell
New-Item -ItemType Directory -Force out
$javaFiles = Get-ChildItem -Path src -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac --add-modules jdk.httpserver -encoding UTF-8 -d out $javaFiles
java --add-modules jdk.httpserver -cp out casflix.application.CasflixApplication
```

Se HandBrakeCLI non viene trovato automaticamente, seleziona `HandBrakeCLI.exe` nell'interfaccia.

## Avvio del server sul portatile

Il portatile deve avere Java 17 o successivo. Compila il progetto su questo PC e copia la cartella `out` sul portatile, oppure copia il progetto e compila lì. Poi avvia PowerShell nella cartella che contiene `out` ed esegui:

```powershell
java --add-modules jdk.httpserver -cp out casflix.server.CasflixServer --library "D:\Casflix\Film" --port 8080
```

La cartella indicata con `--library` deve contenere i video e i relativi file `.casflix.properties`. Per importare nuovi DVD dal PC, puoi usare una cartella condivisa di Windows come archivio Casflix e selezionarla anche nell'app desktop.

Dal portatile la pagina si apre su `http://localhost:8080`. Per raggiungerla da un altro dispositivo della rete, trova l'indirizzo IPv4 del portatile con `ipconfig` e apri `http://INDIRIZZO-IP:8080`, ad esempio `http://192.168.1.25:8080`. Se Windows Firewall chiede conferma, consenti l'accesso solo sulle reti private di casa.

Questa prima versione non ha autenticazione né TLS: usala solo sulla rete domestica fidata e non configurare l'inoltro della porta 8080 sul router. Per l'accesso da fuori casa si aggiungerà una VPN; non esporre direttamente il server su Internet.

## Fire TV Stick

La pagina del server permette di verificare che la TV raggiunga il catalogo. La riproduzione dei file MKV nel browser può non funzionare; il passo successivo sarà un'app Fire TV Casflix che usa l'API e il lettore video nativo del dispositivo. Per l'accesso da remoto servirà una VPN.

## Limiti attuali

- La conversione seleziona la traccia principale; alcuni dischi possono richiedere una scelta diversa.
- Il catalogo salva titolo e anno inseriti dall'utente, ma non scarica copertine o altri metadati.
- L'applicazione è ancora un prototipo avviato dal sorgente, non un installer Windows.

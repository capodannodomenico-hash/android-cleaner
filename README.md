# Android Cleaner

App Android per liberare spazio: trova file temporanei, miniature, cartelle vuote, APK scaricati,
file duplicati e file grandi, e li elimina **solo dopo la tua conferma**. Mostra anche le app
installate ordinate per spazio occupato o per ultimo utilizzo, con scorciatoia per disinstallarle
o aprirne le informazioni (da lì si svuota la cache). Include una sezione **Pulizia WhatsApp** (WhatsApp e WhatsApp Business): mostra i media ricevuti e inviati
per tipo (immagini, video, note vocali, documenti, GIF, sticker…), con filtro per età dei file, gli stati già visti
e i vecchi backup locali delle chat (il più recente resta). I messaggi non vengono mai toccati.
Tema chiaro, scuro o come il sistema.

Requisiti del telefono: **Android 11 o successivo**.

## Come ottenere l'APK (senza installare nulla sul computer)

L'APK viene compilato da GitHub, gratis, in circa 5-10 minuti.

### 1. Crea un account GitHub
Vai su https://github.com e registrati (gratuito), se non ne hai già uno.

### 2. Carica questo progetto su GitHub (scegli UNA delle due strade)

**Strada A - con lo script (più comoda su Linux)**
1. Installa la GitHub CLI: `sudo pacman -S github-cli` (Arch) oppure `sudo apt install gh` (Debian/Ubuntu).
2. Nella cartella del progetto esegui: `./pubblica-su-github.sh`
   (la prima volta ti chiede di accedere a GitHub: segui le istruzioni a schermo).

**Strada B - dal sito**
1. Su GitHub: **+** in alto a destra > **New repository**. Nome: `android-cleaner`, tipo **Public**, poi **Create repository**.
2. Clicca **uploading an existing file**.
3. Apri la cartella del progetto nel file manager, mostra i file nascosti (Ctrl+H) e **trascina nella pagina tutto il contenuto**,
   compresa la cartella `.github` (senza di essa l'APK non viene compilato).
4. Clicca **Commit changes**.

### 3. Aspetta la compilazione
Nel repository apri la scheda **Actions**: parte da sola il lavoro "Compila APK" (pallino giallo = in corso, spunta verde = fatto).
Se non parte, scegli "Compila APK" nell'elenco a sinistra e premi **Run workflow**.

### 4. Scarica l'APK
Nella pagina principale del repository, nella colonna a destra, apri **Releases > Android Cleaner (ultima versione)**
e tocca **AndroidCleaner.apk**. Puoi farlo direttamente dal browser del telefono.
(In alternativa: Actions > ultima esecuzione > Artifacts > AndroidCleaner-apk, che è uno ZIP con dentro l'APK.)

### 5. Installa sul telefono
Apri l'APK scaricato. Android chiederà di consentire l'installazione di app da questa fonte: accetta.
Alla prima apertura dell'app concedi il permesso **Accesso a tutti i file** (serve per cercare i file da pulire).
Per le dimensioni e l'ultimo uso delle app, dentro "App installate" concedi anche **Accesso ai dati di utilizzo**.

Ogni modifica caricata nel repository ricompila l'APK da sola.

## Cosa NON può fare (limiti di Android)
- Svuotare la cache delle altre app o "liberare RAM": Android non lo permette alle app normali.
  Il pulsante **Cache altre app** apre la schermata di sistema dove farlo a mano.
- Accedere alle cartelle `Android/data` e `Android/obb`: sono protette e vengono ignorate.

## Compilare in locale con Android Studio (facoltativo)
Apri la cartella con Android Studio e scegli *Build > Build APK(s)*. Il progetto usa **Gradle 8.9**
(indicato in `gradle/wrapper/gradle-wrapper.properties`): non usare Gradle 9.x, è incompatibile con il plugin Android.
Se Android Studio segnala un errore su "InternalProblems" o "Gradle 9", vai in
*File > Settings > Build, Execution, Deployment > Build Tools > Gradle* e imposta
**Use Gradle from: 'gradle-wrapper.properties' file**, poi *File > Sync Project with Gradle Files*.
L'APK finito è in `app/build/outputs/apk/debug/`.

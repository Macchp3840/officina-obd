<p align="center"><img src="docs/icon.svg" width="96" alt=""></p>

<h1 align="center">Officina</h1>

<p align="center"><b>La tua auto tiene un diario. Officina te lo legge.</b><br>
Guasti spiegati a parole, strumenti dal vivo e il carburante consumato davvero in ogni viaggio, con un adattatore Bluetooth economico.<br>
Niente pubblicità, niente account, niente abbonamento, nemmeno l'accesso a Internet.</p>

<p align="center"><a href="README.md">English</a> · <b>Italiano</b></p>

<p align="center">
  <a href="https://github.com/Macchp3840/officina-obd/releases/latest"><b>Scarica l'APK</b></a> ·
  <a href="docs/veicoli.md"><b>Funziona con la mia auto?</b></a>
</p>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screens/it-dark.webp">
  <img src="docs/screens/it-light.webp" alt="Quattro schermate: strumenti dal vivo, guasti spiegati, un viaggio con il suo consumo, controlli per la revisione">
</picture>

<p align="center"><sub>Schermate vere dell'app, con i dati di un'auto simulata.</sub></p>

## Che cosa fa

| | |
|---|---|
| **Dal vivo** | Giri, velocità e i dati che scegli tu: temperature, batteria, consumo istantaneo, turbo e altri. Ognuno ha la sua spiegazione: che cos'è e, dove serve, quali valori sono normali. Ci sono solo quelli che la tua auto fornisce. |
| **Guasti** | Motore ed emissioni: confermati e in attesa, con la spiegazione e i dati del motore salvati quando è comparso il guasto. 9.341 codici in inglese, 8.271 anche in italiano. Su molte Renault e Dacia chiede i guasti anche ad ABS, airbag, servosterzo, luci, cruscotto e climatizzatore. |
| **Cancella guasti** | Spegne la spia motore, solo a motore spento e auto ferma, dopo averti detto che cosa perdi. Non tocca ABS, airbag e altre centraline. |
| **Viaggi** | Litri consumati da A a B, l/100 km, quota di viaggio in Eco, grafici. Si esportano in un file per il foglio di calcolo. |
| **Revisione** | Spia motore, guasti e prove che la centralina deve ancora finire, spiegate una per una, prima di andare al centro revisioni. |
| **Tasto Eco** | Lo segni con un tocco, oppure fai una prova guidata che cerca il segnale, così l'app segue il tasto da sola. Se sbagli, si corregge anche a viaggio finito. |

Parla italiano e inglese, e segue il tema chiaro o scuro del telefono.

## Funziona con la mia auto?

Officina conosce una delle "lingue" usate sulla presa di diagnosi: il **CAN a 500 kb/s**.

| | Europa (UE e Regno Unito) | Stati Uniti |
|---|---|---|
| **Probabilmente sì** | Benzina o diesel, Euro 6: tutte le auto nuove da settembre 2015 | Dal 2008 al 2022 |
| **Forse** | Benzina dal 2001, diesel dal 2004 | Dal 2003 al 2007, dal 2023 al 2026 |
| **No** | Auto più vecchie, elettriche | Prima del 2003, dal 2027, elettriche |

Sono date ricavate dalla legge: per ora l'app è stata provata su una sola auto vera. **[Come capirlo in 5 minuti](docs/veicoli.md#3-come-capirlo-in-5-minuti)** spiega dov'è la presa, quali contatti guardare, dove cercare il tuo modello e che cosa significa ogni messaggio dell'app.

**Servono anche** un telefono Android (versione 8 o successiva) e un adattatore ELM327 con **Bluetooth classico**. Quelli solo Bluetooth LE, Wi-Fi o USB non funzionano. Per iPhone l'app non esiste. [Come sceglierlo e riconoscere un clone scadente](docs/veicoli.md#5-scegliere-ladattatore).

## Per cominciare

1. Scarica l'APK dalla pagina [Releases](https://github.com/Macchp3840/officina-obd/releases/latest) e aprilo sul telefono. Android chiede di permettere l'installazione: è normale per le app fuori dal Play Store.
2. Parcheggia. Inserisci l'adattatore nella presa di diagnosi e accendi il quadro.
3. Abbina l'adattatore nelle impostazioni Bluetooth del telefono. Il PIN di solito è `1234` o `0000`.
4. Apri Officina e scegli l'adattatore.
5. **Stacca l'adattatore quando hai finito.** Consuma la batteria anche ad auto spenta, e molti accettano chiunque sia vicino.

Non guardare il telefono mentre guidi. Premi "Registra viaggio" prima di partire: la registrazione continua a schermo spento.

## Sicurezza: che cosa dice alla tua auto

Un'auto non è un giocattolo, quindi l'app ha un breve elenco di comandi permessi e si rifiuta di mandare altro. Questo è tutto ciò che può arrivare all'auto. Gli unici altri comandi iniziano con `AT` e regolano l'adattatore. L'elenco si può controllare in [`Elm327.kt`](app/src/main/java/it/officina/Elm327.kt):

| Richiesta | Che cosa fa | Cambia qualcosa nell'auto? |
|---|---|---|
| `01` | Valori dal vivo e prove della centralina | No |
| `02` | Dati del motore salvati con un guasto | No |
| `03`, `07` | Guasti confermati e in attesa | No |
| `09 02` | Numero di telaio, usato solo per riconoscere la marca. Mai mostrato, mai salvato | No |
| `22 2809` | Gasolio iniettato. Chiesto solo ai diesel Renault e a quelli che non dichiarano il telaio | No |
| `22 2401` | Pressione del turbo. Chiesta agli stessi diesel | No |
| `19 02 AF` | Guasti di ABS, airbag, servosterzo, luci, cruscotto e climatizzatore. Solo su Renault e Dacia, oppure se l'auto non dichiara il telaio ma risponde a una delle due letture qui sopra. Solo se lo chiedi tu, ad auto ferma e motore spento. Una domanda a testa, senza aprire una sessione di diagnosi | No |
| Ascolto | Prova Eco, e poi il tasto Eco se la prova lo trova: sente quello che le centraline si dicono già da sole | No |
| **`04`** | **Cancella i guasti** | **Sì**, solo se confermi tu |

- **Non scrive mai impostazioni**, non azzera i tagliandi e non forza la rigenerazione del FAP.
- **La cancellazione è protetta.** L'app legge prima giri e velocità. Se uno dei due non è zero, o non si riesce a leggere, non cancella.
- **Cancellare non ripara.** Se il guasto c'è ancora, torna. In più perdi i dati del motore salvati, e le prove della centralina ripartono da zero.
- **Un valore manca di proposito: il carico motore.** La sua richiesta è `01 04`. Se un adattatore scadente perdesse il primo byte, all'auto potrebbe arrivare `04`, cioè cancella i guasti. Nessuno strumento vale questo rischio, quindi l'app non può chiederlo.
- **Lascia dormire l'auto.** Si scollega dopo 2 minuti di silenzio, o 10 minuti a motore spento.

Un'app OBD mostra quello che l'auto dichiara. Non sostituisce un meccanico, e non sa se freni, gomme e sterzo sono consumati.

## Come si calcola il consumo

In quest'ordine, secondo quello che offre la tua auto:

1. **L'auto lo dichiara** (`01 5E`): l'app usa quel valore.
2. **Diesel Renault 1.5 dCi (K9K), telaio che inizia con VF1 o non dichiarato:** gasolio iniettato a ogni colpo × giri.
3. **Benzina:** stimato dall'aria che entra nel motore, se l'auto la dichiara.
4. **Altri diesel:** nessun numero. La stima dall'aria sarebbe sbagliata, perché un diesel lavora con un eccesso d'aria variabile.

I calcoli sono provati, la precisione su strada no: nessuno li ha ancora confrontati con la pompa di benzina. Per confrontare Eco acceso e spento, fai la stessa strada nei due modi. Un viaggio in autostrada e uno in città non dimostrano niente.

## Privacy

- L'app **non ha il permesso di usare Internet**, quindi non può mandare niente a nessuno.
- I viaggi sono salvati sul telefono ed esclusi dal backup di Google. L'app non li manda da nessuna parte: li esporti tu, se vuoi.
- Non chiede la posizione e non la registra.
- "Cerca sul web", sui codici senza spiegazione nella tua lingua, passa il codice del guasto all'app di ricerca o al browser.

## Compilarla da soli

Servono JDK 17 e l'SDK Android 36.

```sh
./gradlew testDebugUnitTest   # test, con auto e adattatore simulati
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

| File | Contenuto |
|---|---|
| `Elm327.kt` | Parla con l'adattatore e contiene l'elenco dei comandi permessi |
| `Obd.kt` | Sensori, guasti, cancellazione, controlli per la revisione, consumo |
| `Eco.kt` | Prova guidata per il tasto Eco |
| `ObdService.kt` | Collegamento, registrazione e scollegamento automatico |
| `Trips.kt` | File dei viaggi e litri consumati |
| `FakeCar.kt` (test) | L'auto simulata, con guasti e capricci. Non è dentro l'app |

Kotlin e Jetpack Compose, nessuna libreria di terzi. I commenti nel codice sono in italiano.

## Dai una mano

La cosa più utile è una segnalazione: **[ha funzionato con la tua auto?](https://github.com/Macchp3840/officina-obd/issues/new/choose)** Un "no" aiuta quanto un "sì". Non scrivere telaio e targa.

## Crediti e licenza

Officina è software libero con licenza [GNU GPL 3.0](LICENSE): usala, studiala, modificala e, se distribuisci la tua versione, lasciala aperta. Non c'è alcuna garanzia.

- Codici di guasto: [dtc-database](https://github.com/Wal33D/dtc-database) di Wal33D, MIT. La traduzione italiana è fatta per questo progetto.
- Lettura di consumo e turbo sul 1.5 dCi: [k9k_pids](https://github.com/MeganeClubUkraine/k9k_pids) di Megane Club Ukraine, MIT.
- Indirizzi delle altre centraline Renault e Dacia: [ddt4all](https://github.com/cedricp/ddt4all), GPL 3.0.
- Carattere: [B612](https://github.com/polarsys/b612), disegnato per gli schermi delle cabine di pilotaggio, SIL OFL 1.1.

L'idea di cercare il tasto Eco tra i messaggi dell'auto viene da [CanZE](https://github.com/fesch/CanZE).

I testi di queste licenze sono anche nell'app, in "Informazioni e licenze". ELM327 è un marchio di Elm Electronics, Renault di Renault. Questo progetto non ha legami con loro.

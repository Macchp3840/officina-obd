# Quali auto funzionano, e come capirlo

[English version](vehicles.md)

**Finora Officina è stata provata su una sola auto vera.** Questa pagina dice quali auto *dovrebbero* funzionare, in base alla legge e a quello che l'app sa fare. Non è un elenco di auto provate. Se la provi, [raccontaci com'è andata](#6-dicci-se-la-tua-auto-funziona-o-no).

## 1. Risposta breve

In Europa conta l'anno in cui l'auto è stata venduta nuova, negli Stati Uniti l'anno del modello. Conta il mercato per cui l'auto è stata costruita, non dove si trova adesso.

| | Europa (UE e Regno Unito) | Stati Uniti |
|---|---|---|
| **Probabilmente sì** | Benzina o diesel, Euro 6: tutte le auto nuove da settembre 2015, alcune dal 2014 | Benzina o diesel, dal 2008 al 2022 |
| **Forse** | Benzina dal 2001 e diesel dal 2004, prima dell'Euro 6 | Dal 2003 al 2007, e dal 2023 al 2026 |
| **No, o quasi certamente no** | Benzina prima del 2001, diesel prima del 2004, tutte le elettriche | Prima del 2003, dal 2027 in poi, tutte le elettriche |

Un'ibrida con motore a benzina o diesel segue le stesse righe, ma sulle ibride ricaricabili siamo meno sicuri. Per gli altri paesi non abbiamo controllato la legge: vai alla [sezione 3](#3-come-capirlo-in-5-minuti).

Servono anche:

- un telefono Android, versione 8 o successiva. Per iPhone l'app non esiste;
- un adattatore con **Bluetooth classico**. Quelli solo Bluetooth LE, Wi-Fi o USB non funzionano.

### Con che cosa sa parlare l'app

Sulla presa di diagnosi le auto parlano "lingue" diverse. Officina ne conosce una: il **CAN a 500 kb/s** (ISO 15765-4), con indirizzi corti (11 bit) o lunghi (29 bit).

Non conosce il CAN a 250 kb/s, la K-Line (ISO 9141-2 e KWP2000), il J1850 e i dati propri delle auto elettriche.

### Che cosa vedrai

| Funzione | Quando c'è |
|---|---|
| Guasti del motore, dati dal vivo, prove per la revisione | Sulle auto compatibili. Ogni auto decide quali valori dichiarare |
| Guasti di ABS, airbag, servosterzo e altro | Solo Renault e Dacia con indirizzi a 11 bit: telaio che inizia con VF1 o UU1, oppure telaio non dichiarato e motore 1.5 dCi (K9K). Alcune centraline possono non rispondere. È una novità della 0.10, per ora provata solo con un'auto simulata |
| Consumo, con qualsiasi carburante | Se l'auto lo dichiara (PID 5E) |
| Consumo, benzina | Altrimenti è stimato dall'aria che entra nel motore, se l'auto la dichiara (PID 10) |
| Consumo, diesel | Altrimenti solo sulle Renault con motore 1.5 dCi (K9K) e numero di telaio che inizia con VF1 o non è dichiarato. Sugli altri diesel non c'è |
| Prova guidata per il tasto Eco | Solo sulle auto con indirizzi a 11 bit |

## 2. Che cosa dice la legge

**Avere la presa OBD2 non vuol dire avere il CAN.** La legge ha chiesto prima la diagnosi, e solo anni dopo una lingua unica.

### Unione europea

Date in cui la diagnosi (chiamata EOBD) è diventata obbligatoria, per le auto con massa massima fino a 2.500 kg:

| Alimentazione | Modelli nuovi | Tutte le auto nuove |
|---|---|---|
| Benzina | 1° gennaio 2000 | 1° gennaio 2001 |
| Diesel, fino a 6 posti | 1° gennaio 2003 | 1° gennaio 2004 |
| GPL o metano | 1° gennaio 2003 | 1° gennaio 2004 |

Per auto più pesanti e furgoni l'obbligo è arrivato dopo, per gli ultimi il 1° gennaio 2007. Fonte: [direttiva 70/220/CEE, testo consolidato, allegato I, punto 8](https://eur-lex.europa.eu/legal-content/IT/TXT/HTML/?uri=CELEX:01970L0220-20070101).

E il CAN?

- La [direttiva del 1998](https://eur-lex.europa.eu/legal-content/IT/TXT/HTML/?uri=CELEX:31998L0069) che ha introdotto l'EOBD non lo nominava nemmeno.
- La direttiva 2002/80/CE l'ha aggiunto come **una delle quattro** lingue ammesse. Le altre sono ISO 9141-2, KWP2000 e J1850 ([testo consolidato, allegato XI, appendice 1, punto 6.5.3.1](https://eur-lex.europa.eu/legal-content/IT/TXT/HTML/?uri=CELEX:01970L0220-20070101)).
- È diventato **l'unica** per le auto omologate **Euro 6** ([regolamento 692/2008, allegato XI, appendice 1, punto 2.5](https://eur-lex.europa.eu/legal-content/IT/TXT/HTML/?uri=CELEX:32008R0692)). Per le auto l'Euro 6 vale dal 1° settembre 2014 per i modelli nuovi e dal 1° settembre 2015 per tutte le auto nuove ([regolamento 715/2007, articolo 10](https://eur-lex.europa.eu/legal-content/IT/TXT/HTML/?uri=CELEX:32007R0715)).
- La norma successiva, il regolamento 2017/1151, chiede ancora solo il CAN ([copia del Regno Unito, in inglese, allegato XI, punto 2.8](https://www.legislation.gov.uk/eur/2017/1151/annex/XI)).

Si legge spesso che in Europa il CAN è obbligatorio dal 2008. Nei testi di legge non l'abbiamo trovato: il 2008 è la data degli Stati Uniti.

### Stati Uniti

- **1996**: OBD2 su tutte le auto e i furgoni leggeri nuovi a benzina. In California, sui diesel dal 1997 ([California Air Resources Board](https://ww2.arb.ca.gov/resources/fact-sheets/board-diagnostic-ii-obd-ii-systems-fact-sheet)).
- **2003**: il CAN è ammesso per la prima volta. **2008**: il CAN è obbligatorio, a 500 kb/s ([norma della California, punto (g)(3.4)](https://ww2.arb.ca.gov/sites/default/files/barcu/regact/2021/obd2021/fro-obdii.pdf)). Anche la norma federale ammette solo il CAN dal 2008, per i veicoli sotto le 8.500 libbre, circa 3.850 kg ([40 CFR 86.1806-05](https://www.govinfo.gov/content/pkg/CFR-2012-title40-vol20/xml/CFR-2012-title40-vol20-sec86-1806-05.xml)).
- **Dal 2023 al 2026**: i costruttori possono passare a un modo nuovo di chiedere i dati, il SAE J1979-2. **Dal 2027** devono farlo ([stessa norma della California, punto (d)(9.2)](https://ww2.arb.ca.gov/sites/default/files/barcu/regact/2021/obd2021/fro-obdii.pdf)). Officina conosce solo quello vecchio, quindi queste auto possono restare mute anche se usano il CAN.

### Auto elettriche

Non hanno gas di scarico da controllare. Negli Stati Uniti sta arrivando per loro una [norma separata, SAE J1979-3](https://automotive.softing.com/service/automotive-blog/obd-in-zero-emission-vehicles.html), che Officina non conosce.

## 3. Come capirlo in 5 minuti

### Passo 1: la classe Euro (Europa)

Guarda la carta di circolazione. Il [campo V.9](https://eur-lex.europa.eu/legal-content/IT/TXT/HTML/?uri=CELEX:31999L0037) è la classe ambientale. Se dice Euro 6, sei nella riga "probabilmente sì". Il campo può essere vuoto, o riportare solo il numero di una direttiva.

### Passo 2: guarda la presa

È dentro l'auto, di solito sotto il volante vicino ai fusibili, oppure sotto il posacenere vicino al freno a mano. Negli Stati Uniti deve stare entro 61 cm dal volante, [salvo poche eccezioni](https://en.wikipedia.org/wiki/On-board_diagnostics#OBD-II_diagnostic_connector). Se non la trovi, [questa guida ha le foto per ogni modello](https://www.klavkarr.com/location-plug-connector-obd.php) (in inglese).

Spegni il quadro e guarda con una torcia. **Non infilare niente di metallo**: il contatto 16 è collegato alla batteria.

Con il lato largo in alto, le 16 posizioni sono numerate così:

```
 \  1   2   3   4   5   6   7   8  /
  \ 9  10  11  12  13  14  15  16 /
```

Alcune posizioni sono vuote. Guarda in quali c'è il contatto di metallo ([elenco dei contatti](https://www.klavkarr.com/obd-presentation.php)):

| Contatti di metallo | Lingua | Officina |
|---|---|---|
| 6 e 14, uno sopra l'altro | CAN | Forse sì |
| 7, a volte anche 15, ma non 6 e 14 | K-Line | No |
| 2, a volte anche 10, ma non 6 e 14 | J1850 | No |

**Questo metodo vale per il no, non per il sì.** Senza i contatti 6 e 14 sulla presa non c'è il CAN. Se invece ci sono, non sai ancora:

- se servono alla diagnosi: alcune auto senza CAN [usano i contatti 6 e 14 per altro](https://www.elmelectronics.com/wp-content/uploads/2016/07/ELM327DS.pdf) (pagina 88, in inglese);
- se la velocità è 500 o 250 kb/s;
- se l'auto usa il nuovo J1979-2.

### Passo 3: cerca il tuo modello

- [klavkarr](https://www.klavkarr.com/vehicle-list-compatible-obd2.php) (in inglese): scegli marca e modello. La pagina elenca le versioni provate dai loro clienti, con il "Protocol". Cerca **CAN 11bit 500kb** o **CAN 29bit 500kb**.
- [Gendan](https://www.gendan.co.uk/article_15.html) (in inglese): un elenco più breve, per marca, di auto vendute nel Regno Unito.

Tutti e due i siti vendono strumenti di diagnosi. "Compatibile" lì vuol dire compatibile con il *loro* strumento: a noi interessa solo il protocollo. Controlla che anno e motore siano i tuoi.

### Passo 4: prova con l'app

1. Parcheggia, spegni il motore e inserisci l'adattatore.
2. Accendi il quadro, senza avviare il motore.
3. Abbina l'adattatore nelle impostazioni Bluetooth del telefono. Il PIN di solito è 1234 o 0000.
4. Apri Officina, scegli l'adattatore e aspetta fino a due minuti.

| Che cosa dice l'app | Che cosa significa |
|---|---|
| **Auto collegata**, oppure **Collegata:** e la marca | Funziona. Avvia il motore e controlla che giri e temperatura abbiano senso |
| **L'auto non risponde, accendi il quadro** | L'adattatore va bene, l'auto tace. Controlla il quadro |
| **L'auto non rispondeva da due minuti: mi sono scollegato per non consumare la batteria.** | A quadro spento è normale. Se era acceso, l'auto probabilmente non è compatibile, o l'adattatore è difettoso |
| **Non riesco a parlare con la rete dell'auto. […] quest'auto usa una rete che Officina non conosce.** | Se il quadro era acceso, l'auto probabilmente usa K-Line, J1850 o un CAN a un'altra velocità. Non insistere. Può dipendere anche da un cattivo adattatore |
| **Collegamento non riuscito. […]** | Il problema è tra telefono e adattatore. Non dice niente sulla tua auto. Leggi il motivo tra parentesi |
| … *L'adattatore non risponde* oppure *L'adattatore non accetta il comando…* | L'adattatore è guasto, è un clone scadente o non è un ELM327 |
| … *L'adattatore si è riavviato* | Gli è mancata la corrente per un attimo. Può succedere quando si avvia il motore. Ricollegati |
| **Nessun dispositivo abbinato. […]** | Prima abbina l'adattatore nelle impostazioni del telefono |
| **Motore spento da dieci minuti: mi sono scollegato per non consumare la batteria.** | Normale |

Questi riguardano una sola funzione. L'auto è comunque compatibile:

| Dove | Che cosa dice l'app | Che cosa significa |
|---|---|---|
| Guasti | **Lettura incompleta** | Una centralina non ha risposto per intero. Leggi di nuovo |
| Guasti, Revisione | **Lettura non riuscita** | La risposta non è arrivata. Controlla il quadro e riprova |
| Guasti | **Non risponde** o **Non lo dice**, accanto a una centralina | Non è un guasto. Quella centralina manca sulla tua auto, o vuole uno strumento Renault |
| Guasti | **Questo adattatore non sa interrogare le altre centraline. Il motore si legge lo stesso.** | Il limite è dell'adattatore, non dell'auto |
| Revisione | **Prove non dichiarate** | L'auto non dice quali prove ha finito |
| Viaggi | **Quest'auto non dichiara il consumo** | Il consumo non si può né leggere né stimare |
| Dati da vedere | Sotto **Tasto Eco**, acceso, manca **Farlo riconoscere all'app** | L'auto usa indirizzi a 29 bit. La riga è nascosta anche mentre registri un viaggio |
| Prova Eco | **Non si può**, **Non trovato** o **Trovato, ma non basta** | Il tasto non si può riconoscere. Puoi sempre segnare l'Eco a mano |

## 4. Perché non c'è una tabella per marca

Perché ti porterebbe fuori strada. La marca non basta: contano anno, motore e mercato.

Per esempio, i clienti di klavkarr hanno trovato ISO 9141 sulla [Volkswagen Bora](https://www.klavkarr.com/compatible/volkswagen-borai-60000106) del 2001 e del 2002, e CAN 11bit 500kb sulla [Volkswagen Amarok](https://www.klavkarr.com/compatible/volkswagen-amarock-2h-60000101) dal 2010 in poi. Stessa marca, risposte opposte.

Non abbiamo trovato un elenco pubblico e ufficiale delle lingue per modello, solo elenchi di negozi. E con Officina è stata provata una sola auto. Quando arriveranno le segnalazioni, potremo fare una tabella di auto provate davvero.

## 5. Scegliere l'adattatore

Non abbiamo un elenco di adattatori provati, quindi non consigliamo un modello.

**Cerca:** ELM327, con **Bluetooth classico**, scritto anche Bluetooth 2.0, 2.1 o 3.0, oppure "per Android". Classico e LE sono [due modi diversi di comunicare](https://www.carscanner.info/choosing-obdii-adapter/), nonostante il nome. Uno che li ha tutti e due va bene. Uno "per iPhone" spesso è solo LE.

**Attenzione al prezzo.** Officina è pensata per adattatori da circa 10 euro, ma molti di quelli economici sono scadenti. L'autore di un'altra app OBD [sconsiglia quelli sotto i 10 dollari](https://www.carscanner.info/choosing-obdii-adapter/) (quella pagina ha link pubblicitari). Compra dove il reso è facile: da foto e descrizioni è [quasi impossibile riconoscere un falso](https://www.cnx-software.com/2022/08/27/beware-of-fake-elm327-obd-ii-bluetooth-adapters/).

### Come riconoscere un clone scadente

- **Dice "v1.5".** Elm Electronics, che ha creato l'ELM327, [non ha mai fatto una versione 1.5](https://en.wikipedia.org/wiki/ELM327). Può funzionare lo stesso. E anche "v2.1" non prova niente: sui cloni la versione è [solo un testo che chiunque può scrivere](https://www.carscanner.info/choosing-obdii-adapter/).
- **Officina dice che l'adattatore non accetta un comando**, non risponde o si riavvia spesso.
- **I valori spariscono e tornano**, o vedi spesso "Lettura incompleta".
- **Non va su un'auto che usa di sicuro il CAN.** È la prova più utile: provalo su un'altra auto.

L'app Android "ELM327 Identifier" controlla quali comandi accetta un adattatore. Aiuta, ma non è una prova: [un utente racconta](https://forum.forscan.org/viewtopic.php?p=16201) di un clone che l'aveva superata e che un altro programma rifiutava lo stesso.

### Staccalo quando hai finito

- **Chi è vicino potrebbe collegarsi.** Molti di questi adattatori [non hanno PIN, o ne hanno uno fisso, 1234 o 0000](https://www.pentestpartners.com/security-blog/obdeleven-vulnerability/), che non si può cambiare. È una [vulnerabilità nota](https://nvd.nist.gov/vuln/detail/CVE-2019-12797). In uno [studio su 77 adattatori senza fili](https://www.usenix.org/conference/usenixsecurity20/presentation/wen) venduti negli Stati Uniti nel 2019, circa l'85% non controllava chi si collegava.
- **Consuma la batteria anche ad auto spenta**, perché il contatto 16 ha sempre corrente. Un progetto ha misurato [circa 50 mA](https://clarity-phev.github.io/Battery-Capacity-Read/ELM_Adapter_Specifics.pdf) su un adattatore con il risparmio energetico disattivato: sono circa 8 Ah a settimana. Il tuo può consumare di più o di meno.

Officina si scollega da sola dopo due minuti di silenzio o dieci minuti a motore spento. L'adattatore però resta acceso: si spegne solo staccandolo.

## 6. Dicci se la tua auto funziona o no

Apri una segnalazione (*issue*) in questo progetto. Un "no" è utile quanto un "sì".

**Scrivi:**

- marca, modello, anno, motore e alimentazione, per esempio "1.6 benzina, 85 kW";
- il paese in cui l'auto è stata venduta nuova;
- il messaggio esatto dell'app, e se era acceso solo il quadro o anche il motore;
- che cosa funziona: Dal vivo, Guasti, Revisione, consumo, prova Eco;
- quali contatti ci sono tra 2, 6, 7, 10, 14 e 15, se hai guardato;
- l'adattatore: nome, versione che dichiara, prezzo indicativo, e se va su altre auto;
- versione di Officina e versione di Android.

**Non condividere:**

- **il numero di telaio (VIN).** Da solo è solo un numero, ma [diventa un dato personale](https://curia.europa.eu/jcms/upload/docs/application/pdf/2023-11/cp230168it.pdf) per chi può risalire al proprietario. Se serve, bastano i primi tre caratteri;
- **la targa**, o foto della carta di circolazione;
- **foto in cui si leggono.** Il numero di telaio spesso si vede anche dal parabrezza;
- **i viaggi esportati**, a meno che per te vada bene renderli pubblici. Non contengono la posizione, ma il nome del file ha data e ora, e dentro c'è la tua velocità.

---

Fonti aperte il 27 dicembre 2026. Se trovi un errore, segnalalo con il link alla fonte giusta.

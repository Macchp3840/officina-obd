"""Riscrive la colonna italiana di app/src/main/assets/codici.tsv (codice, italiano, inglese).

Uso: python3 -I tools/genera_codici.py app/src/main/assets/codici.tsv
La colonna inglese è la fonte e non cambia: viene dall'archivio wal33d/dtc-database, licenza MIT.
Traduce solo le frasi riconosciute per intero; le altre restano con la colonna italiana vuota.
Una descrizione è: componente + guasto + bancata/sensore. Nei componenti * sta per una lettera o un numero.
"""
import re, sys


def tabella(testo):
    return dict(r.split(" = ") for r in testo.strip().splitlines() if r.strip())


# Tipo di guasto, in coda alla descrizione. L'ordine conta: prima i più lunghi.
C = r"(?: Control)?(?: Signal)?(?: Voltage)? Circuit"
GUASTI = [
    (r"(?<=Circuit [A-Z])/Open", "circuito guasto o interrotto"),
    (r"(?<=Circuit [A-Z]) Open", "circuito interrotto"),
    (C + r" Stuck Closed", "blocco in posizione chiusa"),
    (C + r" Stuck Open", "blocco in posizione aperta"),
    (C + r" ?/ ?Open", "circuito guasto o interrotto"),
    (C + r" Range/Performance", "valore non plausibile"),
    (C + r" Performance/Stuck Off", "funzionamento anomalo o blocco in stato disattivo"),
    (C + r" Performance", "valore non plausibile"),
    (C + r" Intermittent/Erratic/High", "segnale irregolare o troppo alto"),
    (C + r" (?:Intermittent(?:/Erratic)?|Erratic)", "segnale intermittente"),
    (C + r" Open", "circuito interrotto"),
    (C + r" Stuck", "segnale bloccato"),
    (C + r" Electrical", "guasto elettrico"),
    (C + r" Low Voltage", "tensione troppo bassa"),
    (C + r" High Voltage", "tensione troppo alta"),
    (C + r" Low", "segnale elettrico troppo basso"),
    (C + r" High", "segnale elettrico troppo alto"),
    (C + r" No Signal", "nessun segnale"),
    (C + r" No Activity Detected", "nessuna attività rilevata"),
    (C + r" Slow Response", "risposta lenta"),
    (C + r" Stuck On", "blocco in stato attivo"),
    (C + r" Stuck Off", "blocco in stato disattivo"),
    (C + r" Shorted to Heater", "in corto con il circuito del riscaldatore"),
    (C + r" Shorted", "circuito in corto"),
    (C + r" Correlation", "segnali non coerenti tra loro"),
    (r" Control Circuit Driver Current/Temperature Too High", "corrente o temperatura dello stadio di comando troppo alta"),
    (r"(?: Control)? Driver Current/Temperature Too High", "corrente o temperatura dello stadio di comando troppo alta"),
    (r" Control Circuit Driver Performance", "funzionamento anomalo dello stadio di comando"),
    (C, "guasto nel circuito"),
    (r"(?: Control)?(?: Signal)? Range/Performance", "valore non plausibile"),
    (r"(?: Control)? Performance/Stuck Off", "funzionamento anomalo o blocco in stato disattivo"),
    (r"(?: Control)? Performance/Stuck Open", "funzionamento anomalo o blocco in posizione aperta"),
    (r"(?: Control)? Performance/Stuck Closed", "funzionamento anomalo o blocco in posizione chiusa"),
    (r"(?: Control)? Stuck On", "blocco in stato attivo"),
    (r"(?: Control)? Stuck Off", "blocco in stato disattivo"),
    # Nell'archivio "Stuck/Open" fa sempre coppia con "Stuck Closed": vuol dire "Stuck Open".
    (r"(?: Control)? Stuck[ /]Open", "blocco in posizione aperta"),
    (r"(?: Control)? Stuck Closed", "blocco in posizione chiusa"),
    (r"(?: Control)? Stuck/Stalled", "blocco o arresto"),
    (r"(?: Control)? Stuck", "blocco"),
    (r" Minimum/Maximum Stop Performance", "fine corsa minimo o massimo non corretto"),
    (r" Minimum Stop Performance", "fine corsa minimo non corretto"),
    (r" Maximum Stop Performance", "fine corsa massimo non corretto"),
    (r" Performance - Over Retarded", "troppo in ritardo"),
    (r" Performance - Over Advanced", "troppo in anticipo"),
    (r" Performance - Signal Biased/Stuck Low", "segnale falsato o fermo su un valore basso"),
    (r" Performance - Signal Biased/Stuck High", "segnale falsato o fermo su un valore alto"),
    (r" Performance - Stuck Low", "segnale fermo su un valore basso"),
    (r" Performance - Stuck High", "segnale fermo su un valore alto"),
    (r" Performance - Slow Response Low to High", "risposta lenta nel passaggio da basso ad alto"),
    (r" Performance - Slow Response High to Low", "risposta lenta nel passaggio da alto a basso"),
    (r" Performance - Sensing Element", "funzionamento anomalo dell'elemento sensibile"),
    (r" Delayed Response - High to Low", "risposta in ritardo nel passaggio da alto a basso"),
    (r" Mechanical Performance", "funzionamento meccanico anomalo"),
    (r" Timing Performance", "fase anomala"),
    (r" De-Energized Performance - Too Early", "spegnimento troppo presto"),
    (r" De-Energized Performance - Too Late", "spegnimento troppo tardi"),
    (r" Low Flow/Performance", "portata bassa o funzionamento anomalo"),
    (r"(?: Control)? Performance", "funzionamento anomalo"),
    (r" - Timing Over-Advanced or System Performance", "fase troppo anticipata o funzionamento anomalo del sistema"),
    (r"(?: -)? Timing Over-Advanced", "fase troppo anticipata"),
    (r"(?: -)? Timing Over-Retarded", "fase troppo ritardata"),
    (r" - Unable to Achieve Locked Position", "non raggiunge la posizione di blocco"),
    (r" Slow Response - Rich to Lean", "risposta lenta nel passaggio da ricco a magro"),
    (r" Slow Response - Lean to Rich", "risposta lenta nel passaggio da magro a ricco"),
    (r" Delayed Response - Rich to Lean", "risposta in ritardo nel passaggio da ricco a magro"),
    (r" Delayed Response - Lean to Rich", "risposta in ritardo nel passaggio da magro a ricco"),
    (r" Slow Response", "risposta lenta"),
    (r" Signal Biased/Stuck Lean", "segnale falsato o fermo sul magro"),
    (r" Signal Biased/Stuck Rich", "segnale falsato o fermo sul ricco"),
    (r" Out of Range During Deceleration", "valore fuori campo in decelerazione"),
    (r" Out of Range", "valore fuori campo"),
    (r" Exceeded Control Limits - Pressure Too Low", "limiti di regolazione superati, pressione troppo bassa"),
    (r" Exceeded Control Limits - Pressure Too High", "limiti di regolazione superati, pressione troppo alta"),
    (r" Exceeded Learning Limits - Too Low", "limiti di apprendimento superati, valore troppo basso"),
    (r" Exceeded Learning Limits - Too High", "limiti di apprendimento superati, valore troppo alto"),
    (r"(?: Control)? Exceeded Learning Limit", "limite di apprendimento superato"),
    (r" Offset Learning At Min Limit", "apprendimento della correzione al limite minimo"),
    (r" Offset Learning At Max Limit", "apprendimento della correzione al limite massimo"),
    (r" Offset Exceeded Learning Limit", "correzione oltre il limite di apprendimento"),
    (r" Offset Not Learned", "correzione non appresa"),
    (r" - Fuel Trim at Max Limit", "correzione carburante al limite massimo"),
    (r" - Fuel Trim at Min Limit", "correzione carburante al limite minimo"),
    (r" - Injector Restricted", "iniettore parzialmente ostruito"),
    (r" - Injector Leaking", "iniettore che perde"),
    (r" Above Knock/Combustion Vibration Sensor Threshold", "oltre la soglia del sensore di detonazione"),
    (r" Air-Fuel Ratio Imbalance - Adjustment At Limit During Balance", "miscela aria/carburante sbilanciata, correzione al limite"),
    (r" Air-Fuel Ratio Imbalance", "miscela aria/carburante sbilanciata"),
    (r" - Forced Engine Shutdown", "spegnimento forzato del motore"),
    (r" - Forced Limited Power", "potenza limitata"),
    (r" - Forced Limited RPM", "giri limitati"),
    (r" - Forced Idle", "minimo forzato"),
    (r" - Ice Blockage", "blocco per ghiaccio"),
    (r" - Idle Position Not Learned", "posizione di minimo non appresa"),
    (r" - (?:Sudden )?High Air Flow Detected", "rilevata portata d'aria alta"),
    (r" - (?:Sudden )?Low Air Flow Detected", "rilevata portata d'aria bassa"),
    (r" - Over Temperature", "surriscaldamento"),
    (r" Efficiency Below Threshold", "efficienza sotto la soglia"),
    (r" Incorrect Flow Detected", "flusso non corretto"),
    (r" High Air Flow", "portata d'aria alta"),
    (r" Exhaust Sample Error", "errore nel campione di gas di scarico"),
    (r" Regeneration Incomplete", "rigenerazione incompleta"),
    (r" Too Many Pulses", "troppi impulsi"),
    (r" Too Few Pulses", "impulsi insufficienti"),
    (r" No Pulses", "nessun impulso"),
    (r" Intermittent/Erratic Pulses", "impulsi intermittenti o irregolari"),
    (r"(?: Stuck)? Performance/Stuck Disengaged", "funzionamento anomalo o blocco in posizione disinnestata"),
    (r" Stuck Engaged", "blocco in posizione innestata"),
    (r" Engagement Fault", "guasto nell'innesto"),
    (r" Excessive Slippage", "slittamento eccessivo"),
    (r" Unrequested Movement", "movimento non richiesto"),
    (r" Calibration Not Learned/Programmed", "calibrazione non appresa o non programmata"),
    (r" Calibration Not Learned", "calibrazione non appresa"),
    (r" Hydraulic Leakage", "perdita idraulica"),
    (r" Voltage Correlation", "tensioni non coerenti tra loro"),
    (r" Data Incompatible", "dati non compatibili"),
    (r" Stuck Disengaged", "blocco in posizione disinnestata"),
    (r" Position Not Learned", "posizione non appresa"),
    (r" Not Learned", "apprendimento non eseguito"),
    (r" Position Control Error", "errore nel controllo della posizione"),
    (r" Adaptive Learning at Limit", "apprendimento adattativo al limite"),
    (r" Exceeding Learn Limit", "limite di apprendimento superato"),
    (r" Exceeded Limit", "limite superato"),
    (r" At Low Limit", "al limite minimo"),
    (r" At High Limit", "al limite massimo"),
    (r" Incorrect Component Installed", "montato un componente non corretto"),
    (r" Unexpected Mechanical Gear Disengagement", "disinnesto meccanico inatteso della marcia"),
    (r" Pressure Discharge Performance", "scarico della pressione anomalo"),
    (r" Pressure Charge Performance", "carico della pressione anomalo"),
    (r" Pressure Engagement Performance/Too Low", "pressione di innesto anomala o troppo bassa"),
    (r" Pressure Disengagement Performance/Too Low", "pressione di disinnesto anomala o troppo bassa"),
    (r" Pressure Engagement Too High", "pressione di innesto troppo alta"),
    (r" Pressure Disengagement Too High", "pressione di disinnesto troppo alta"),
    (r" Engagement Time Performance/Too Slow", "tempo di innesto anomalo o troppo lento"),
    (r" Engagement Time Too Fast", "innesto troppo rapido"),
    (r" Disengagement Time Performance/Too Slow", "tempo di disinnesto anomalo o troppo lento"),
    (r" Disengagement Time Too Fast", "disinnesto troppo rapido"),
    (r" Isolation Fault", "guasto di isolamento"),
    (r" Discharge Time Too Short", "tempo di scarica troppo breve"),
    (r" Discharge Time Too Long", "tempo di scarica troppo lungo"),
    (r" Precharge Time Too Short", "tempo di precarica troppo breve"),
    (r" Precharge Time Too Long", "tempo di precarica troppo lungo"),
    (r" Output Shorted", "uscita in corto circuito"),
    (r" Current Unstable", "corrente instabile"),
    (r" High Current", "corrente troppo alta"),
    (r" Overspeed - Dry Run", "velocità troppo alta, funzionamento a secco"),
    (r" Insufficient Air Flow", "flusso d'aria insufficiente"),
    (r" (?:Measurement|Sensor) System - Multiple Sensor Correlation", "più sensori non coerenti tra loro"),
    (r" System Voltage", "tensione dell'impianto elettrico anomala"),
    (r" Leak", "perdita"),
    (r" Missing Calibration", "calibrazione mancante"),
    (r" Memory Checksum Error", "errore di controllo della memoria"),
    (r"(?: -)? Mechanical", "guasto meccanico"),
    (r" Electrical", "guasto elettrico"),
    (r" Flow Insufficient Detected", "flusso insufficiente"),
    (r" Flow Excessive Detected", "flusso eccessivo"),
    (r" Overspeed/Air [Ii]n System", "velocità troppo alta o aria nel circuito"),
    (r" Overspeed", "velocità troppo alta"),
    (r" Underspeed", "velocità troppo bassa"),
    (r" Over ?[Tt]emperature(?: Condition)?", "surriscaldamento"),
    (r" Current Too Low", "corrente troppo bassa"),
    (r" Current Too High", "corrente troppo alta"),
    (r" Supply Voltage(?: Too)? Low", "tensione di alimentazione troppo bassa"),
    (r" Supply Voltage(?: Too)? High", "tensione di alimentazione troppo alta"),
    (r" Voltage(?: Too)? Low", "tensione troppo bassa"),
    (r" Voltage(?: Too)? High", "tensione troppo alta"),
    (r" Voltage Unstable", "tensione instabile"),
    (r" Higher Than Expected", "valore più alto del previsto"),
    (r" Lower Than Expected", "valore più basso del previsto"),
    (r" Correlation", "segnali non coerenti tra loro"),
    (r"(?: Control)? Intermittent(?:/Erratic)?", "guasto intermittente"),
    (r" Control", "guasto nel comando"),
]
# Come leggere "Low" e "High" da soli, secondo il componente.
ELETTRICI = ("Sensore ", "Attuatore wastegate", "Valvola pressione scarico")
GRANDEZZE = ("Pompa iniezione, dosaggio", "Pressione ", "Temperatura ", "Livello ", "Corrente ", "Tensione ", "Segnale ", "Portata ", "Consumo ", "Differenza ", "Variazione ", "Depressione ", "Potenza ", "Spessore ", "Stato di carica ")

COMPONENTI = {
    "Fuel Volume Regulator A": "Regolatore portata carburante",
    "Fuel Pressure Regulator A": "Regolatore pressione carburante",
    "Fuel Shutoff Valve A": "Valvola di arresto carburante",
    "Turbocharger/Supercharger Boost Control A": "Comando pressione turbo",
    "Turbocharger/Supercharger Boost Sensor A": "Sensore pressione turbo",
    "Turbocharger/Supercharger Boost Sensor B": "Sensore pressione turbo B",
    "Turbocharger/Supercharger Wastegate Actuator A": "Attuatore wastegate del turbo",
    "Turbocharger Boost Control Position Sensor A": "Sensore posizione attuatore turbo",
    "Ambient Air Temperature Sensor Circuit A": "Sensore temperatura esterna",
    "Intake Air Temperature Sensor 1": "Sensore temperatura aria aspirata",
    "Intake Air Temperature Sensor 2": "Sensore temperatura aria aspirata 2",
    "Mass or Volume Air Flow Sensor A": "Debimetro (misura dell'aria aspirata)",
    "Manifold Absolute Pressure/Barometric Pressure Sensor": "Sensore pressione collettore di aspirazione",
    "Barometric Pressure Sensor A": "Sensore pressione atmosferica",
    "Engine Coolant Temperature Sensor 1": "Sensore temperatura liquido di raffreddamento",
    "Engine Oil Temperature Sensor A": "Sensore temperatura olio motore",
    "Engine Oil Pressure Sensor/Switch A": "Sensore pressione olio motore",
    "Fuel Temperature Sensor A": "Sensore temperatura carburante",
    "Fuel Rail Pressure Sensor": "Sensore pressione rail",
    "Fuel Pump Secondary": "Pompa carburante, circuito secondario",
    "Fuel Pump Primary": "Pompa carburante, circuito primario",
    "Fuel Pump A": "Pompa carburante",
    "Injector": "Iniettori",
    "Crankshaft Position Sensor A": "Sensore giri (albero motore)",
    "Camshaft Position Sensor A": "Sensore di fase (albero a camme)",
    "Glow Plug/Heater Indicator": "Spia candelette",
    "Glow Plug Control Module 1": "Centralina candelette",
    "Glow Plug Control Module 1 to PCM Communication": "Comunicazione tra centralina candelette e centralina motore",
    "EGR A": "Valvola EGR",
    "EGR Sensor A": "Sensore posizione EGR",
    "EGR Sensor B": "Sensore posizione EGR B",
    "EGR Throttle Control Circuit A": "Farfalla di aspirazione (EGR)",
    "EGR Cooling Valve": "Valvola raffreddamento EGR",
    "Exhaust Pressure Sensor A": "Sensore pressione scarico",
    "Exhaust Gas Temperature Sensor": "Sensore temperatura gas di scarico",
    "Particulate Filter Pressure Sensor A": "Sensore pressione filtro antiparticolato (FAP)",
    "Vehicle Speed Sensor A": "Sensore velocità veicolo",
    "A/C Refrigerant Pressure Sensor A": "Sensore pressione gas climatizzatore",
    "A/C Clutch Relay": "Relè compressore climatizzatore",
    "Brake Switch A": "Interruttore pedale freno",
    "Brake Switch B": "Interruttore pedale freno B",
    "Clutch Switch Input": "Interruttore pedale frizione",
    "Starter Relay A": "Relè motorino di avviamento",
    "Generator": "Alternatore",
    "Generator Lamp/L Terminal": "Alternatore, circuito spia",
    "Generator Field/F Terminal": "Alternatore, circuito di eccitazione",
    "Sensor Reference Voltage A": "Alimentazione sensori A",
    "Sensor Reference Voltage B": "Alimentazione sensori B",
    "ECM/PCM Power Relay": "Relè alimentazione centralina motore",
    "ECM/PCM Power Relay Sense": "Relè alimentazione centralina motore, controllo",
    "Throttle Actuator Control": "Farfalla motorizzata",
    "Throttle Actuator A Control Motor": "Motorino farfalla",
    "Throttle Actuator A Control Throttle Body": "Corpo farfallato",
    "Fuel Injector Group A Supply Voltage": "Alimentazione iniettori, gruppo A",
    "Fuel Injector Group B Supply Voltage": "Alimentazione iniettori, gruppo B",
    "Coolant Pump A": "Pompa liquido di raffreddamento",
    "MIL": "Spia motore",
    "Immobilizer Lamp": "Spia immobilizer",
    "HO2S Heater": "Riscaldatore sonda lambda",
    "O2 Sensor": "Sonda lambda",
}
for n in range(1, 13):
    COMPONENTI[f"Cylinder {n} Injector A"] = COMPONENTI[f"Cylinder {n} Fuel Injector A"] = f"Iniettore cilindro {n}"

MODELLI = tabella("""
MAP = Pressione collettore di aspirazione
Manifold Absolute Pressure = Pressione collettore di aspirazione
Mass or Volume Air Flow = Portata aria aspirata
Intake Air Temperature = Temperatura aria aspirata
Ambient Air Temperature = Temperatura esterna
Fuel Temperature = Temperatura carburante
Engine Oil Temperature = Temperatura olio motore
Engine Coolant Temperature * = Temperatura liquido di raffreddamento {0}
Radiator Coolant Temperature = Temperatura liquido al radiatore
Charge Air Cooler Temperature = Temperatura intercooler
Turbocharger/Supercharger Inlet Pressure = Pressione ingresso turbo
Reductant Tank Temperature = Temperatura serbatoio riducente (AdBlue)
EGR Temperature = Temperatura EGR
Vehicle Speed = Velocità veicolo
Wheel Speed = Velocità ruote
Output Shaft Speed = Velocità albero uscita cambio
Brake Pressure Sensor = Sensore pressione freni
Brake Pedal Position Sensor = Sensore posizione pedale freno
Diesel Intake Air Flow * Control Motor Current = Corrente motorino regolatore aria di aspirazione (diesel) {0}
Diesel Intake Air Flow * Control System = Regolatore aria di aspirazione (diesel) {0}
Throttle Actuator Control System = Farfalla motorizzata
Turbocharger/Supercharger Boost Control * Temperature = Temperatura comando pressione turbo {0}
Turbocharger Boost Control * = Comando pressione turbo {0}
Fuel Injection System Fault = Guasto all'impianto di iniezione
Fuel Pump System Fault = Guasto alla pompa carburante
Low Fuel Pressure = Pressione carburante bassa
Fuel Injector Insufficient Flow = Portata iniettori insufficiente
Communication Fault = Guasto di comunicazione
TCM Request = Richiesta della centralina cambio
Unmetered Fuel = Carburante non dosato
Torque Management System = Gestione della coppia
Particulate Filter = Filtro antiparticolato (FAP)
Particulate Filter Restriction = Filtro antiparticolato (FAP) intasato
NOx Adsorber = Accumulatore NOx
SCR NOx Catalyst = Catalizzatore NOx (SCR)
SCR NOx Pre-Catalyst = Precatalizzatore NOx (SCR)
SCR NOx Catalyst Outlet Temperature = Temperatura uscita catalizzatore NOx (SCR)
Catalyst System = Catalizzatore
Catalyst * = Catalizzatore {0}
HC Adsorption Catalyst = Catalizzatore ad assorbimento HC
Charge Air Cooler = Intercooler
EGR Cooler * = Scambiatore EGR {0}
EGR Actuator * Control Processor = Processore di comando attuatore EGR {0}
EGR * Control Temperature = Temperatura comando valvola EGR {0}
EGR Cooler Coolant Pump Feedback = Segnale di ritorno pompa liquido scambiatore EGR
Fuel Heater Control Module Feedback = Segnale di ritorno centralina riscaldatore carburante
Glow Plug Sense = Candelette, controllo
Engine Oil = Olio motore
Fan = Ventola radiatore
Crankcase Pressure = Pressione basamento
Crankcase Ventilation Hose Connection Sensor = Sensore collegamento tubo ricircolo vapori olio
Generator Lamp = Spia alternatore
Generator Lamp/L-Terminal = Alternatore, circuito spia
Fuel Cap Lamp = Spia tappo carburante
Speed Control Lamp = Spia cruise control
Engine Hot Lamp Output = Spia temperatura motore
Reductant System Malfunction Lamp = Spia guasto riducente (AdBlue)
Throttle Actuator Control Lamp = Spia farfalla motorizzata
Stop-Start Mode Lamp = Spia Stop&Start
Economy Mode Lamp = Spia modalità Eco
Water in Fuel Lamp = Spia acqua nel carburante
Particulate Filter Regeneration Lamp = Spia rigenerazione filtro antiparticolato (FAP)
PTO Engaged Lamp = Spia presa di forza inserita
Upshift/Skip Shift Lamp = Spia salita/salto marcia
Idle Air = Regolazione aria del minimo
Intake Air Heater = Riscaldatore aria aspirata
Power Steering = Servosterzo
Starter Request = Richiesta di avviamento
Closed Throttle Position Switch = Interruttore farfalla chiusa
Stop-Start Status = Segnale di stato Stop&Start
Restraint Deployment = Segnale di attivazione sistemi di ritenuta
Engine Restart = Riavvio del motore
Cruise Control On Signal = Cruise control, comando ON
Cruise Control Off Signal = Cruise control, comando OFF
Cruise Control Resume Signal = Cruise control, comando RESUME
Cruise Control Set Signal = Cruise control, comando SET
Cruise Control Coast Signal = Cruise control, comando di rallentamento
Cruise Control Accelerate Signal = Cruise control, comando di accelerazione
Cruise Control Cancel Signal = Cruise control, comando CANCEL
Cruise Control Increase Distance Signal = Cruise control, comando aumento distanza
Cruise Control Decrease Distance Signal = Cruise control, comando riduzione distanza
Transmission Range Control Module System = Centralina selettore cambio
TCM Processor = Processore centralina cambio
PTO Control Module = Centralina presa di forza
Transmission Control System = Sistema di comando del cambio
Transmission Range Control Module Communication = Comunicazione con la centralina selettore cambio
Traction Control Input = Segnale controllo trazione
Reverse Input = Segnale retromarcia in ingresso
Reverse Output = Segnale retromarcia in uscita
Park Input = Segnale di parcheggio
Neutral Input = Segnale di folle
Park/Neutral Switch Output = Segnale parcheggio/folle in uscita
Hydraulic Pump Driver = Stadio di comando pompa idraulica
Auto Shift Manual Mode = Cambio automatico in modo manuale, selettore
Reductant/Regeneration Supply = Mandata riducente (AdBlue)/rigenerazione
O2 Sensor Positive Current = Corrente positiva sonda lambda
O2 Sensor Negative Current = Corrente negativa sonda lambda
O2 Sensor Pumping Current = Corrente di pompaggio sonda lambda
O2 Sensor Reference = Riferimento sonda lambda
Intake Air O2 Sensor Negative Current = Corrente negativa sonda ossigeno in aspirazione
Intake Air O2 Sensor Pumping Current = Corrente di pompaggio sonda ossigeno in aspirazione
Intake Air O2 Sensor Reference = Riferimento sonda ossigeno in aspirazione
NOx Sensor Calibration Memory = Memoria di calibrazione sensore NOx
NH3 Sensor Calibration Memory = Memoria di calibrazione sensore ammoniaca (NH3)
Particulate Matter Sensor Heater Resistance = Resistenza riscaldatore sensore particolato
EVAP System Leak Detection Pump Sense = Pompa di ricerca perdite vapori carburante (EVAP), controllo
Reductant Heater * Sense = Riscaldatore riducente (AdBlue) {0}, controllo
Vacuum Reservoir = Serbatoio depressione
Supercharger Disconnect Clutch = Frizione di distacco compressore volumetrico
Charge Air Cooler Coolant Pump * Control Module = Centralina pompa liquido intercooler {0}
Charge Air Cooler Outlet Temperature Sensor = Sensore temperatura uscita intercooler
Charge Air Cooler Outlet Pressure Sensor * = Sensore pressione uscita intercooler {0}
Air Inlet Pressure Sensor = Sensore pressione ingresso aria
Transmission Friction Element * Apply Time = Tempo di innesto elemento di attrito cambio {0}
Transmission Range Select Motor = Motorino selettore cambio
Park Pawl Motor = Motorino nottolino di parcheggio
Clutch * = Frizione {0}
Clutch * Motor = Motorino frizione {0}
Clutch * Motor Phase * = Motorino frizione {0}, fase {1}
Clutch * Temperature = Temperatura frizione {0}
Clutch Actuator Temperature = Temperatura attuatore frizione
Gear Shift Actuator Temperature = Temperatura attuatore innesto marce
Torque Converter Temperature = Temperatura convertitore di coppia
Engine Disconnect Clutch Temperature = Temperatura frizione di distacco motore
Electric/Auxiliary Transmission Fluid Pump * Pressure = Pressione pompa elettrica/ausiliaria olio cambio {0}
Electric/Auxiliary Transmission Fluid Pump * Motor = Motorino pompa elettrica/ausiliaria olio cambio {0}
Electric/Auxiliary Transmission Fluid Pump Control Valve = Valvola pompa elettrica/ausiliaria olio cambio
Electric/Auxiliary Transmission Fluid Pump Motor Phase * Current = Corrente fase {0} motorino pompa elettrica/ausiliaria olio cambio
Alternative Fuel Rail Pressure Regulator Inlet Pressure Sensor = Sensore pressione ingresso regolatore rail carburante alternativo
Alternative Fuel Rail Pressure Regulator Inlet Pressure = Pressione ingresso regolatore rail carburante alternativo
Alternative Fuel Hydraulic Pressure Sensor = Sensore pressione idraulica carburante alternativo
Alternative Fuel Hydraulic Pump Pressure Sensor = Sensore pressione pompa idraulica carburante alternativo
Alternative Fuel Return Line Valve = Valvola linea di ritorno carburante alternativo
Alternative Fuel Consumption = Consumo di carburante alternativo
Alternative Fuel Disable = Esclusione carburante alternativo
Battery Voltage = Tensione batteria
Accessory Power Relay = Relè alimentazione accessori
Ignition Input Accessory = Segnale commutatore di accensione, posizione accessori
Ignition Input Start = Segnale commutatore di accensione, posizione avviamento
Ignition Input Off = Segnale commutatore di accensione, posizione spento
Ignition Input On = Segnale commutatore di accensione, posizione marcia
Control Module * Disable = Disattivazione centralina {0}
Control Module * Disable Feedback = Segnale di ritorno disattivazione centralina {0}
Control Module Ground * = Massa centralina {0}
Control Module = Centralina
Control Module Improper Shutdown = Spegnimento irregolare della centralina
Control Module Improper Wake-up = Risveglio irregolare della centralina
Control Module Timer/Clock = Timer/orologio della centralina
Hybrid/EV Battery * = Batteria di trazione {0}
* Volt Power Module Current Sensor * = Sensore corrente {1} modulo di alimentazione {0} V
Motor Torque Sensor = Sensore coppia motore elettrico
Generator Torque Sensor = Sensore coppia generatore
Drive Motor * Coolant Pump = Pompa liquido motore elettrico {0}
Battery Charger Hybrid/EV Battery Output Voltage Sensor = Sensore tensione di uscita caricabatteria verso la batteria di trazione
Battery Charger Hybrid/EV Battery Output Current Sensor = Sensore corrente di uscita caricabatteria verso la batteria di trazione
Battery Charger * Volt Output Voltage Sensor = Sensore tensione di uscita {0} V caricabatteria
Battery Charger * Volt Output Current Sensor = Sensore corrente di uscita {0} V caricabatteria
Battery Charger * Enable = Abilitazione caricabatteria {0}
Throttle/Pedal Position Sensor/Switch * = Sensore posizione farfalla/acceleratore {0}
Throttle/Pedal Position Sensor * = Sensore posizione farfalla/acceleratore {0}
Throttle Position Sensor/Switch * = Sensore posizione farfalla {0}
Throttle Actuator * Control Motor = Motorino farfalla {0}
Throttle Actuator * Control Motor Current = Corrente motorino farfalla {0}
Throttle Actuator * Control Module = Centralina farfalla {0}
Throttle Actuator * Control System = Farfalla motorizzata {0}
Throttle Actuator * = Attuatore farfalla {0}
Throttle Actuator = Attuatore farfalla
Throttle Valve Intake Air Pressure Sensor = Sensore pressione aria alla farfalla
Throttle/Fuel Inhibit * = Blocco farfalla/carburante {0}
Fan * = Ventola radiatore {0}
Fan * Control Module = Centralina ventola radiatore {0}
Fan Speed Sensor = Sensore velocità ventola
Cylinder * = Cilindro {0}
Cylinder * Injector * = Iniettore {1} cilindro {0}
Cylinder * Fuel Injector * = Iniettore {1} cilindro {0}
Cylinder * Injector = Iniettore cilindro {0}
Cylinder * Glow Plug = Candeletta cilindro {0}
Cylinder * Pressure Sensor = Sensore pressione cilindro {0}
Cylinder * Pressure = Pressione nel cilindro {0}
Cylinder * Pressure Variation = Variazione di pressione nel cilindro {0}
Cylinder * Combustion = Combustione nel cilindro {0}
Cylinder * Ion Current Sense = Rilevamento corrente di ionizzazione cilindro {0}
Cylinder * Injection Timing = Fasatura iniezione cilindro {0}
Cylinder * Injection Pulse = Impulso di iniezione cilindro {0}
Cylinder * Exhaust Valve = Valvola di scarico cilindro {0}
Cylinder * Deactivation/Intake Valve = Disattivazione/valvola di aspirazione cilindro {0}
Cylinder * Intake Valve Lift = Alzata valvola di aspirazione cilindro {0}
Cylinder * Fuel Heater = Riscaldatore carburante cilindro {0}
Cylinder * Alternative Fuel Injector = Iniettore carburante alternativo cilindro {0}
Cylinder Head Temperature Sensor * = Sensore temperatura testata {0}
Deactivation/Intake Valve = Disattivazione cilindri/valvola di aspirazione
Deactivation/Exhaust Valve = Disattivazione cilindri/valvola di scarico
Injection Timing = Fasatura iniezione
Injection Pulse = Impulso di iniezione
Fuel Injection = Iniezione carburante
Fuel Injection Quantity * = Quantità di carburante iniettata {0}
Fuel Injector Group * Supply = Alimentazione iniettori, gruppo {0}
Fuel Injector Control Module = Centralina iniettori
Fuel Injector Driver = Stadio di comando iniettori
Injector * = Iniettore {0}
Air Assisted Injector = Iniettore assistito ad aria
Injector Control Pressure = Pressione di comando iniettori
Injector Control Pressure Sensor = Sensore pressione di comando iniettori
Injector Control Pressure Regulator = Regolatore pressione di comando iniettori
* Camshaft Position = Albero a camme {0}
* Camshaft Position Actuator * = Variatore di fase {1}, albero a camme {0}
* Camshaft Position Actuator = Variatore di fase, albero a camme {0}
* Camshaft Position Actuator Position Sensor * = Sensore {1} posizione variatore di fase, albero a camme {0}
* Camshaft Position Actuator Temperature Sensor = Sensore temperatura variatore di fase, albero a camme {0}
* Camshaft Profile Actuator * = Attuatore {1} profilo camme, albero a camme {0}
* Camshaft Profile Actuator Position Sensor * = Sensore {1} posizione attuatore profilo camme, albero a camme {0}
Intake Camshaft Actuator Park Lock = Blocco a riposo variatore di fase, albero a camme di aspirazione
Exhaust Camshaft Actuator Park Lock = Blocco a riposo variatore di fase, albero a camme di scarico
Camshaft * Position Signal Output = Segnale in uscita posizione albero a camme {0}
Camshaft Position Sensor * = Sensore di fase (albero a camme) {0}
Camshaft Profile System = Sistema profilo camme
Crankshaft Position Sensor * = Sensore giri (albero motore) {0}
Crankshaft Position Signal Output = Segnale in uscita posizione albero motore
Engine Position System = Sistema di rilevamento posizione motore
Intake Valve Control Solenoid = Elettrovalvola di comando valvole di aspirazione
Exhaust Valve Control Solenoid = Elettrovalvola di comando valvole di scarico
* Rocker Arm Actuator = Attuatore bilancieri {0}
* Rocker Arm Actuator System = Sistema attuatore bilancieri {0}
Knock/Combustion Vibration Sensor * = Sensore di detonazione {0}
Ignition * = Accensione {0}
Ignition Coil * Primary = Bobina di accensione {0}, circuito primario
Ignition Coil * Secondary = Bobina di accensione {0}, circuito secondario
Ignition Timing = Anticipo di accensione
Ignition/Distributor Engine Speed Input = Segnale giri da accensione/distributore
Ion Sense System = Sistema di rilevamento ionizzazione
Ion Sense Module = Modulo di rilevamento ionizzazione
Timing Reference High Resolution Signal * = Segnale di fase ad alta risoluzione {0}
Fuel Volume Regulator * = Regolatore portata carburante {0}
Fuel Volume Regulator = Regolatore portata carburante
Fuel Volume Regulator Solenoid = Elettrovalvola regolatore portata carburante
Fuel Pressure Regulator * = Regolatore pressione carburante {0}
Fuel Pressure Regulator * Solenoid = Elettrovalvola regolatore pressione carburante {0}
Fuel Pressure Relief = Scarico pressione carburante
Fuel Pressure Sensor * = Sensore pressione carburante {0}
Fuel Pressure = Pressione carburante
Fuel Rail/System Pressure = Pressione carburante nel rail
Fuel Temperature Sensor * = Sensore temperatura carburante {0}
Fuel Composition Sensor = Sensore composizione carburante
Fuel Shutoff Valve * = Valvola di arresto carburante {0}
Fuel Pump * = Pompa carburante {0}
Fuel Pump Module * = Modulo pompa carburante {0}
Fuel Pump Control Module * = Centralina pompa carburante {0}
Fuel Cooler Pump = Pompa raffreddamento carburante
Fuel Rail Heater = Riscaldatore rail carburante
Fuel Supply Heater = Riscaldatore mandata carburante
Fuel Fired Heater = Riscaldatore a combustione
Fuel Level Sensor * = Sensore livello carburante {0}
Fuel Mode Select Switch = Selettore tipo di carburante
Fuel Mode Indicator Lamp = Spia tipo di carburante
Fuel Cap Sensor/Switch = Sensore tappo carburante
Fuel Fill Door = Sportellino carburante
Fuel Fill Door Lock = Blocco sportellino carburante
Fuel Fill Door Unlock = Sblocco sportellino carburante
Fuel Fill Door Open Request Sensor/Switch = Richiesta di apertura sportellino carburante
Low Pressure Fuel System Pressure = Pressione carburante nel circuito di bassa pressione
Low Pressure Fuel System Sensor = Sensore circuito carburante di bassa pressione
Diesel Fuel Presence Sensor = Sensore presenza gasolio
Water in Fuel Sensor * = Sensore acqua nel carburante {0}
Injection Pump Fuel Metering Control * = Pompa iniezione, dosaggio carburante {0}
Alternative Fuel Rail Pressure Sensor = Sensore pressione rail carburante alternativo
Alternative Fuel Rail Temperature Sensor = Sensore temperatura rail carburante alternativo
Alternative Fuel Rail/System Pressure = Pressione rail carburante alternativo
Alternative Fuel Tank * Pressure Sensor = Sensore pressione serbatoio carburante alternativo {0}
Alternative Fuel Tank * Level Sensor = Sensore livello serbatoio carburante alternativo {0}
Alternative Fuel Tank Temperature Sensor = Sensore temperatura serbatoio carburante alternativo
Alternative Fuel Tank Shutoff Valve * = Valvola di arresto serbatoio carburante alternativo {0}
Alternative Fuel Tank Select Valve * = Valvola di selezione serbatoio carburante alternativo {0}
Alternative Fuel Temperature Sensor = Sensore temperatura carburante alternativo
Alternative Fuel Pump * = Pompa carburante alternativo {0}
Alternative Fuel Vaporizer * = Vaporizzatore carburante alternativo {0}
Alternative Fuel Vaporizer * Outlet Temperature Sensor = Sensore temperatura uscita vaporizzatore carburante alternativo {0}
Turbocharger/Supercharger Boost Control * = Comando pressione turbo {0}
Turbocharger/Supercharger Boost Control * Module = Modulo comando pressione turbo {0}
Turbocharger/Supercharger Boost Control * Position = Posizione attuatore turbo {0}
Turbocharger/Supercharger Boost Sensor * = Sensore pressione turbo {0}
Turbocharger/Supercharger Bypass Valve * = Valvola di bypass turbo {0}
Turbocharger/Supercharger Bypass Valve * Temperature = Temperatura valvola di bypass turbo {0}
Turbocharger/Supercharger Inlet Pressure Sensor * = Sensore pressione ingresso turbo {0}
Turbocharger/Supercharger Wastegate Actuator * = Attuatore wastegate del turbo {0}
Turbocharger/Supercharger Wastegate * = Wastegate del turbo {0}
Turbocharger/Supercharger Speed Sensor * = Sensore velocità turbo {0}
Turbocharger/Supercharger * Temperature Sensor = Sensore temperatura turbo {0}
Turbocharger Speed Sensor * = Sensore velocità turbo {0}
Turbocharger Boost Control Position Sensor * = Sensore posizione attuatore turbo {0}
Turbocharger Outlet Pressure Sensor * = Sensore pressione uscita turbo {0}
Turbocharger Interstage Pressure Sensor * = Sensore pressione tra gli stadi del turbo {0}
Turbocharger Compressor Outlet Valve = Valvola uscita compressore turbo
Turbocharger Compressor Outlet Switching Valve = Valvola di commutazione uscita compressore turbo
Turbocharger Compressor Outlet Temperature Sensor = Sensore temperatura uscita compressore turbo
Turbocharger Turbine Inlet Valve = Valvola ingresso turbina turbo
Wastegate Position Sensor * = Sensore posizione wastegate {0}
Charge Air Cooler Temperature Sensor = Sensore temperatura intercooler
Charge Air Cooler Bypass = Bypass intercooler
Charge Air Cooler Bypass Control * = Comando bypass intercooler {0}
Charge Air Cooler Coolant Pump * = Pompa liquido intercooler {0}
Charge Air Cooler Coolant Pump = Pompa liquido intercooler
Charge Air Cooler Coolant Temperature Sensor * = Sensore temperatura liquido intercooler {0}
Charge Air Cooler Cooling Fan = Ventola intercooler
Ambient Air Temperature Sensor Circuit * = Sensore temperatura esterna {0}
Intake Air Temperature Sensor * = Sensore temperatura aria aspirata {0}
Intake Air Heater * = Riscaldatore aria aspirata {0}
Intake Air Heater System = Sistema riscaldatore aria aspirata
Intake Air O2 Sensor = Sonda ossigeno in aspirazione
Intake Air O2 Sensor Heater = Riscaldatore sonda ossigeno in aspirazione
Intake Air O2 Sensor Pumping Current Trim = Correzione corrente di pompaggio sonda ossigeno in aspirazione
Mass or Volume Air Flow Sensor * = Debimetro (misura dell'aria aspirata) {0}
Manifold Absolute Pressure Sensor * = Sensore pressione collettore di aspirazione {0}
Barometric Pressure Sensor * = Sensore pressione atmosferica {0}
Barometric Pressure = Pressione atmosferica
Humidity Sensor = Sensore umidità
Air Cleaner Inlet = Ingresso filtro aria
Diesel Intake Air Flow * = Regolatore aria di aspirazione (diesel) {0}
Diesel Intake Air Flow = Regolatore aria di aspirazione (diesel)
Intake Manifold Runner = Condotti variabili del collettore di aspirazione
Intake Manifold Runner Control Actuator = Attuatore condotti variabili del collettore di aspirazione
Intake Manifold Tuning Valve = Valvola di accordo del collettore di aspirazione
Intake Manifold Tuning (IMT) Valve = Valvola di accordo del collettore di aspirazione
Idle Air Control System = Regolazione aria del minimo
Idle Control System = Regolazione del minimo
Engine Idle Speed Selector Sensor/Switch = Selettore regime del minimo
Engine Coolant Temperature Sensor * = Sensore temperatura liquido di raffreddamento {0}
Engine Coolant Temperature = Temperatura liquido di raffreddamento
Engine Coolant Pressure Sensor = Sensore pressione liquido di raffreddamento
Engine Coolant Level Sensor/Switch = Sensore livello liquido di raffreddamento
Engine Coolant Level = Livello liquido di raffreddamento
Engine Coolant Bypass Valve * = Valvola di bypass liquido di raffreddamento {0}
Engine Coolant Flow Control Valve = Valvola di regolazione flusso liquido di raffreddamento
Engine Coolant Heater * = Riscaldatore liquido di raffreddamento {0}
Engine Coolant Pump = Pompa liquido di raffreddamento
Engine Coolant Pump Clutch = Frizione pompa liquido di raffreddamento
Engine Coolant Pump Control Module = Centralina pompa liquido di raffreddamento
Engine Coolant Pump Control Module System = Centralina pompa liquido di raffreddamento
Coolant Pump * = Pompa liquido di raffreddamento {0}
Coolant Pump * Control Module = Centralina pompa liquido di raffreddamento {0}
Coolant Pump Speed Sensor = Sensore velocità pompa liquido di raffreddamento
Coolant Bypass Valve * = Valvola di bypass liquido {0}
Coolant Heater * = Riscaldatore liquido {0}
Coolant Degassing Valve = Valvola di degasaggio liquido di raffreddamento
Coolant Thermostat = Termostato
Auxiliary Thermostat * = Termostato ausiliario {0}
Radiator Coolant Temperature Sensor = Sensore temperatura liquido al radiatore
Thermostat Heater = Riscaldatore termostato
Active Grille Air Shutter * = Alette attive della griglia {0}
Active Grille Air Shutter Module * = Modulo alette attive della griglia {0}
Engine Oil Temperature Sensor * = Sensore temperatura olio motore {0}
Engine Oil Pressure Sensor/Switch * = Sensore pressione olio motore {0}
Engine Oil Pressure Sensor * = Sensore pressione olio motore {0}
Engine Oil Pressure = Pressione olio motore
Engine Oil Level Sensor = Sensore livello olio motore
Engine Oil Level = Livello olio motore
Engine Oil Quality Sensor = Sensore qualità olio motore
Engine Oil Bypass Valve = Valvola di bypass olio motore
Piston Cooling Oil = Olio di raffreddamento pistoni
Piston Cooling Oil Pressure = Pressione olio di raffreddamento pistoni
Crankcase Pressure Sensor * = Sensore pressione basamento {0}
Crankcase Pressure Sensor = Sensore pressione basamento
Crankcase Temperature Sensor = Sensore temperatura basamento
Crankcase Ventilation System = Sistema di ricircolo vapori olio
PCV Heater * = Riscaldatore ricircolo vapori olio (PCV) {0}
PCV Regulator Valve = Valvola di ricircolo vapori olio (PCV)
Engine Mount * = Supporto motore attivo {0}
Engine Speed Input = Segnale giri motore
Engine RPM Output = Segnale giri motore in uscita
Engine Hood Switch = Interruttore cofano motore
Engine Disconnect Clutch = Frizione di distacco motore
Engine Disconnect Clutch Actuator = Attuatore frizione di distacco motore
Engine Disconnect Clutch Pressure Sensor = Sensore pressione frizione di distacco motore
Engine Sound Control * = Controllo suono motore {0}
Glow Plug Control Module * = Centralina candelette {0}
Glow Plug Control Module * to PCM Communication = Comunicazione tra centralina candelette {0} e centralina motore
Glow Plug Control Driver = Stadio di comando candelette
EGR * = Valvola EGR {0}
EGR * Control Position = Posizione valvola EGR {0}
EGR Vent = Sfiato EGR
EGR Sensor * = Sensore posizione EGR {0}
EGR Temperature Sensor * = Sensore temperatura EGR {0}
EGR Throttle Control Circuit * = Farfalla di aspirazione (EGR) {0}
EGR Cooler Bypass = Bypass scambiatore EGR
EGR Cooler Coolant Pump = Pompa liquido scambiatore EGR
Exhaust Pressure Sensor * = Sensore pressione scarico {0}
Exhaust Pressure Control Valve * = Valvola pressione scarico {0}
Exhaust Pressure = Pressione di scarico
Exhaust Pressure Regulator Vent Solenoid = Elettrovalvola di sfiato regolatore pressione scarico
Exhaust Flow Control Valve * = Valvola di regolazione flusso scarico {0}
Exhaust Flow Control Valve * Position = Posizione valvola di regolazione flusso scarico {0}
Exhaust Heat Exchanger Exhaust Bypass Valve * = Valvola di bypass scambiatore di calore allo scarico {0}
Exhaust Heat Exchanger Bypass Valve Actuator * = Attuatore bypass scambiatore di calore allo scarico {0}
Exhaust Gas Temperature = Temperatura gas di scarico
Exhaust Gas Temperature Sensor * = Sensore temperatura gas di scarico {0}
Engine Exhaust Temperature = Temperatura di scarico motore
Exhaust Brake Input = Segnale freno motore allo scarico
Exhaust Aftertreatment Fuel Injector * = Iniettore carburante per post-trattamento scarico {0}
Exhaust Aftertreatment Fuel Supply = Mandata carburante per post-trattamento scarico
Exhaust Aftertreatment Fuel Pressure Sensor = Sensore pressione carburante per post-trattamento scarico
Exhaust Aftertreatment Fuel Air Purge Valve = Valvola di spurgo aria carburante per post-trattamento scarico
Exhaust Aftertreatment Glow Plug = Candeletta per post-trattamento scarico
Exhaust Aftertreatment Power Relay = Relè post-trattamento scarico
Particulate Filter Pressure Sensor * = Sensore pressione filtro antiparticolato (FAP) {0}
Particulate Filter Differential Pressure = Differenza di pressione nel filtro antiparticolato (FAP)
Particulate Matter Sensor = Sensore particolato
Particulate Matter Sensor * = Sensore particolato {0}
Particulate Matter Sensor Heater = Riscaldatore sensore particolato
Particulate Matter Sensor Temperature = Temperatura sensore particolato
Particulate Matter Sensor Processor = Processore sensore particolato
Regeneration Control Switch = Interruttore rigenerazione
Catalyst Temperature Sensor = Sensore temperatura catalizzatore
Catalyst Temperature = Temperatura catalizzatore
Catalyst Heater = Riscaldatore catalizzatore
Catalyst Heater Control Module = Centralina riscaldatore catalizzatore
SCR NOx Catalyst Inlet Temperature = Temperatura ingresso catalizzatore NOx (SCR)
NOx Sensor = Sensore NOx
NOx Sensor * = Sensore NOx {0}
NOx Sensor Heater = Riscaldatore sensore NOx
NOx Sensor Heater Sense = Riscaldatore sensore NOx, controllo
NOx Sensor Heater Resistance = Resistenza riscaldatore sensore NOx
NOx Sensor Processor = Processore sensore NOx
NH3 Sensor = Sensore ammoniaca (NH3)
NH3 Sensor Heater = Riscaldatore sensore ammoniaca (NH3)
NH3 Sensor Processor = Processore sensore ammoniaca (NH3)
O2 Sensor Heater = Riscaldatore sonda lambda
HO2S Heater Resistance = Resistenza riscaldatore sonda lambda
O2 Sensor Reference Voltage = Tensione di riferimento sonda lambda
O2 Sensor Pumping Current Trim = Correzione corrente di pompaggio sonda lambda
O2 Sensor Negative Voltage = Tensione negativa sonda lambda
AIR System * = Aria secondaria {0}
AIR System = Aria secondaria
AIR System Pump = Pompa aria secondaria
AIR System Control * = Comando aria secondaria {0}
AIR System Switching Valve * = Valvola aria secondaria {0}
AIR System Switching Valve = Valvola aria secondaria
AIR System Air Flow/Pressure Sensor = Sensore portata/pressione aria secondaria
EVAP System = Vapori carburante (EVAP)
EVAP System Purge Control Valve * = Valvola di recupero vapori carburante (EVAP) {0}
EVAP System Purge Pump = Pompa di recupero vapori carburante (EVAP)
EVAP System Vent Valve = Valvola di sfiato vapori carburante (EVAP)
EVAP System Vent = Sfiato vapori carburante (EVAP)
EVAP System Switching Valve = Valvola di commutazione vapori carburante (EVAP)
EVAP System Pressure Sensor/Switch * = Sensore pressione vapori carburante (EVAP) {0}
EVAP System Leak Detection Pump = Pompa di ricerca perdite vapori carburante (EVAP)
EVAP System Leak Detection Pump Heater = Riscaldatore pompa di ricerca perdite vapori carburante (EVAP)
EVAP System Leak Detection Pump Pressure Sensor = Sensore pressione pompa di ricerca perdite vapori carburante (EVAP)
EVAP System Leak Detection Pump Switching Valve = Valvola pompa di ricerca perdite vapori carburante (EVAP)
EVAP System Purge Line = Linea di recupero vapori carburante (EVAP)
EVAP System High Load Purge Line * = Linea di recupero vapori carburante (EVAP) ad alto carico {0}
EVAP System Monitoring Processor = Processore di controllo vapori carburante (EVAP)
EVAP Purge Flow Sensor = Sensore flusso di recupero vapori carburante (EVAP)
EVAP Fuel Vapor Temperature Sensor = Sensore temperatura vapori carburante (EVAP)
Refueling Vapor Control Valve = Valvola vapori di rifornimento
Reductant System = Sistema riducente (AdBlue)
Reductant Pump * = Pompa riducente (AdBlue) {0}
Reductant Pump = Pompa riducente (AdBlue)
Reductant Pump Motor = Motorino pompa riducente (AdBlue)
Reductant Heater * = Riscaldatore riducente (AdBlue) {0}
Reductant Heater Relay = Relè riscaldatore riducente (AdBlue)
Reductant Heater Control Module = Centralina riscaldatore riducente (AdBlue)
Reductant Heater Driver = Stadio di comando riscaldatore riducente (AdBlue)
Reductant Heater Coolant Control Valve = Valvola liquido riscaldatore riducente (AdBlue)
Reductant Tank Heater = Riscaldatore serbatoio riducente (AdBlue)
Reductant Tank Temperature Sensor * = Sensore temperatura serbatoio riducente (AdBlue) {0}
Reductant Tank Cap Switch = Interruttore tappo serbatoio riducente (AdBlue)
Reductant Level Sensor * = Sensore livello riducente (AdBlue) {0}
Reductant Level = Livello riducente (AdBlue)
Reductant Pressure Sensor = Sensore pressione riducente (AdBlue)
Reductant Pressure = Pressione riducente (AdBlue)
Reductant Temperature Sensor * = Sensore temperatura riducente (AdBlue) {0}
Reductant Temperature = Temperatura riducente (AdBlue)
Reductant Consumption = Consumo di riducente (AdBlue)
Reductant Quality Sensor = Sensore qualità riducente (AdBlue)
Reductant Quality Module = Modulo qualità riducente (AdBlue)
Reductant Quality = Qualità del riducente (AdBlue)
Reductant Control Module = Centralina riducente (AdBlue)
Reductant Control Module Power Relay/Relays = Relè alimentazione centralina riducente (AdBlue)
Reductant Control Module Internal Temperature Sensor = Sensore temperatura interna centralina riducente (AdBlue)
Reductant Purge Control Valve * = Valvola di spurgo riducente (AdBlue) {0}
Reductant Metering Unit * = Unità di dosaggio riducente (AdBlue) {0}
Reductant Metering Unit Heater = Riscaldatore unità di dosaggio riducente (AdBlue)
Reductant Metering Unit Temperature Sensor = Sensore temperatura unità di dosaggio riducente (AdBlue)
Reductant Injection Air Pump = Pompa aria iniezione riducente (AdBlue)
Reductant Injection Air Pressure = Pressione aria iniezione riducente (AdBlue)
Reductant Injection Air Pressure Sensor * = Sensore pressione aria iniezione riducente (AdBlue) {0}
Reductant Injection Air Pressure Control Valve = Valvola pressione aria iniezione riducente (AdBlue)
Battery * State of Charge = Stato di carica batteria {0}
Battery Temperature Sensor = Sensore temperatura batteria
Battery Monitor Module = Modulo di controllo batteria
Battery Monitor Module Temperature = Temperatura modulo di controllo batteria
Battery Monitor Module Current Monitoring = Modulo di controllo batteria, misura della corrente
Battery Monitor Module Temperature Monitoring = Modulo di controllo batteria, misura della temperatura
Battery Monitor Module Voltage Monitoring = Modulo di controllo batteria, misura della tensione
Generator * = Alternatore {0}
Generator System = Sistema di ricarica (alternatore)
Generator Voltage Sense Circuit * = Alternatore, misura della tensione {0}
Charging System = Impianto di ricarica
Sensor Reference Voltage * = Alimentazione sensori {0}
Sensor Power Supply * = Alimentazione sensori {0}
Actuator Supply Voltage * = Alimentazione attuatori {0}
Starter Relay * = Relè motorino di avviamento {0}
Starter Disable = Blocco motorino di avviamento
Engine Starter = Motorino di avviamento
Ignition Switch = Commutatore di accensione
Ignition Switch Run Position = Commutatore di accensione, posizione marcia
Ignition Switch On/Start Position = Commutatore di accensione, posizione marcia/avviamento
Ignition Switch Accessory Position = Commutatore di accensione, posizione accessori
Stop-Start Mode Switch = Interruttore Stop&Start
Economy Mode Switch = Interruttore modalità Eco
Driver Mode Select Switch * = Selettore modalità di guida {0}
Vehicle Speed Sensor * = Sensore velocità veicolo {0}
Power Steering Pressure Sensor/Switch = Sensore pressione servosterzo
A/C Refrigerant Pressure Sensor * = Sensore pressione gas climatizzatore {0}
A/C Refrigerant Temperature Sensor * = Sensore temperatura gas climatizzatore {0}
A/C Evaporator Temperature Sensor = Sensore temperatura evaporatore climatizzatore
A/C Refrigerant Distribution Valve * = Valvola di distribuzione gas climatizzatore {0}
A/C Refrigerant Distribution Valve Actuator * = Attuatore valvola di distribuzione gas climatizzatore {0}
A/C Refrigerant Expansion Valve Actuator = Attuatore valvola di espansione climatizzatore
A/C Request * = Richiesta climatizzatore {0}
A/C Clutch = Frizione compressore climatizzatore
A/C Power Supply Relay = Relè alimentazione climatizzatore
Variable A/C Compressor = Compressore climatizzatore a cilindrata variabile
Brake Switch * = Interruttore pedale freno {0}
Brake Pedal Switch * = Interruttore pedale freno {0}
Brake Pedal Position Sensor * = Sensore posizione pedale freno {0}
Brake Pressure Sensor * = Sensore pressione freni {0}
Brake Assist Vacuum = Depressione servofreno
Brake Booster Pressure Sensor = Sensore pressione servofreno
Park Brake Sensor/Switch = Sensore freno di stazionamento
Park Brake Switch = Interruttore freno di stazionamento
Vacuum Pump Control Circuit * = Pompa a depressione {0}
Vacuum Reservoir Pressure Sensor = Sensore pressione serbatoio depressione
Clutch Pedal Switch * = Interruttore pedale frizione {0}
Clutch Pedal Position Sensor * = Sensore posizione pedale frizione {0}
Clutch Position Sensor * = Sensore posizione frizione {0}
Clutch Actuator = Attuatore frizione
Clutch * Actuator = Attuatore frizione {0}
Clutch * Pressure Sensor = Sensore pressione frizione {0}
Clutch * Pump Motor = Motorino pompa frizione {0}
Cruise Control Multi-Function Input * = Comandi cruise control {0}
Cruise Control Input = Ingresso cruise control
Cruise Control Servo = Attuatore cruise control
Cruise Control Vacuum = Cruise control, comando a depressione
Cruise Control Vent = Cruise control, sfiato
Control Module Internal Temperature Sensor * = Sensore temperatura interna centralina {0}
Control Module Internal Temperature * = Temperatura interna centralina {0}
Control Module Input Power * = Alimentazione centralina {0}
Control Module Wake-up = Segnale di risveglio centralina
Control Module Cooling Fan = Ventola di raffreddamento centralina
ECM/PCM Power Input = Alimentazione centralina motore
ECM/PCM Engine Off Timer = Timer a motore spento della centralina motore
Rough Road Sensor * = Sensore strada sconnessa {0}
Torque Management Request Input Signal * = Segnale di richiesta gestione coppia {0}
Torque Management Feedback Signal * = Segnale di ritorno gestione coppia {0}
PTO = Presa di forza
PTO Enable Switch = Interruttore presa di forza
PTO Speed Selector Sensor/Switch * = Selettore velocità presa di forza {0}
Throttle Position Output = Segnale in uscita posizione farfalla
TCM Power Input = Alimentazione centralina cambio
TCM Power Relay = Relè alimentazione centralina cambio
TCM Power Relay Sense = Relè alimentazione centralina cambio, controllo
TCM Communication = Comunicazione con la centralina cambio
TCM Engine Speed Output = Segnale giri motore dalla centralina cambio
Transmission Control System MIL Request = Richiesta di accensione spia motore dalla centralina cambio
Transmission = Cambio
Transmission Fluid Temperature Sensor * = Sensore temperatura olio cambio {0}
Transmission Fluid Pressure Sensor/Switch * = Sensore pressione olio cambio {0}
Transmission Fluid Pressure = Pressione olio cambio
Transmission Fluid Level Sensor = Sensore livello olio cambio
Transmission Fluid Level = Livello olio cambio
Transmission Fluid Cooler = Radiatore olio cambio
Transmission Fluid Thermostat = Termostato olio cambio
Transmission Range Sensor * = Sensore posizione selettore cambio {0}
Transmission Range Control * = Comando selettore cambio {0}
Transmission Mode Switch * = Interruttore modalità cambio {0}
Transmission Friction Element * = Elemento di attrito cambio {0}
Transmission Friction Element * Temperature = Temperatura elemento di attrito cambio {0}
Transmission Park Position Sensor/Switch * = Sensore posizione di parcheggio cambio {0}
Pressure Control Solenoid * = Elettrovalvola di pressione cambio {0}
Shift Solenoid * = Elettrovalvola di cambiata {0}
Shift Timing Solenoid * = Elettrovalvola tempi di cambiata {0}
Upshift/Skip Shift Solenoid = Elettrovalvola di salita/salto marcia
Shift Fork * = Forcella cambio {0}
Shift Fork * Position = Posizione forcella cambio {0}
Shift Fork * Actuator = Attuatore forcella cambio {0}
Shift Motor = Motorino di cambiata
Shift Motor Phase * = Motorino di cambiata, fase {0}
Input/Turbine Shaft Speed Sensor * = Sensore velocità albero ingresso cambio/turbina {0}
Intermediate Shaft Speed Sensor * = Sensore velocità albero intermedio cambio {0}
Output Shaft Speed Sensor = Sensore velocità albero uscita cambio
Torque Converter Clutch = Frizione convertitore di coppia
Torque Converter Clutch Pressure Control Solenoid = Elettrovalvola pressione frizione convertitore di coppia
Gear Lever * = Leva del cambio {0}
Gear Lever Position Sensor * = Sensore posizione leva del cambio {0}
Neutral Position Sensor * = Sensore folle {0}
Reverse Inhibit = Blocco retromarcia
Gate Select Position Circuit * = Posizione di selezione marcia {0}
Gate Select Actuator = Attuatore di selezione marcia
Gear Shift Position Circuit * = Posizione di innesto marcia {0}
Gear Shift Lock Solenoid/Actuator Control Circuit * = Blocco leva del cambio {0}
Gear Shift Forward Actuator = Attuatore innesto marce avanti
Gear Shift Reverse Actuator = Attuatore innesto retromarcia
Gear Shift Control Module * = Centralina innesto marce {0}
Gear Shift Control Module * Communication = Comunicazione con la centralina innesto marce {0}
Gear Selection Actuator = Attuatore di selezione marcia
Park/Neutral Switch Input = Segnale parcheggio/folle
Drive Switch Input = Segnale posizione D
Upshift Switch = Comando salita marcia
Downshift Switch = Comando scalata marcia
Up and Down Shift Switch = Comando salita/scalata marcia
Kick Down Switch = Interruttore kick-down
Park Pawl Position Sensor * = Sensore posizione nottolino di parcheggio {0}
Park Lock/Pawl Actuator = Attuatore nottolino di parcheggio
Hydraulic Pressure Sensor = Sensore pressione idraulica
Hydraulic Oil Temperature Sensor = Sensore temperatura olio idraulico
Hydraulic Pump Relay/Control = Relè/comando pompa idraulica
Hydraulic Pump = Pompa idraulica
Hydraulic Accumulator Solenoid = Elettrovalvola accumulatore idraulico
Four Wheel Drive (4WD) Switch = Interruttore trazione integrale (4WD)
Four Wheel Drive (4WD) Low Switch = Interruttore ridotte (4WD)
Electric/Auxiliary Transmission Fluid Pump * = Pompa elettrica/ausiliaria olio cambio {0}
Electric/Auxiliary Transmission Fluid Pump * Motor Supply = Alimentazione motorino pompa elettrica/ausiliaria olio cambio {0}
Electric/Auxiliary Transmission Fluid Pump * Motor Current = Corrente motorino pompa elettrica/ausiliaria olio cambio {0}
Hybrid/EV Battery Voltage Sense * = Misura tensione batteria di trazione {0}
Hybrid/EV Battery Pack Voltage Sense * = Misura tensione pacco batteria di trazione {0}
Hybrid/EV Battery Temperature Sensor * = Sensore temperatura batteria di trazione {0}
Hybrid/EV Battery Cell Balancing Circuit * = Bilanciamento celle batteria di trazione {0}
Hybrid/EV Battery * Voltage = Tensione batteria di trazione {0}
Hybrid/EV Battery System Voltage = Tensione batteria di trazione
Hybrid/EV Battery System Current = Corrente batteria di trazione
Hybrid/EV Battery System = Sistema batteria di trazione
Hybrid/EV Battery Pack Temperature = Temperatura pacco batteria di trazione
Hybrid/EV Battery Pack State of Charge = Stato di carica pacco batteria di trazione
Hybrid/EV Battery Pack Cooling Fan * = Ventola di raffreddamento batteria di trazione {0}
Hybrid/EV Battery Pack Cooling Fan * Sense = Ventola di raffreddamento batteria di trazione {0}, controllo
Hybrid/EV Battery Pack Current Sensor * = Sensore corrente batteria di trazione {0}
Hybrid/EV Battery Pack Air Temperature Sensor * = Sensore temperatura aria batteria di trazione {0}
Hybrid/EV Battery Pack Coolant Temperature Sensor * = Sensore temperatura liquido batteria di trazione {0}
Hybrid/EV Battery Pack Coolant Control Valve * = Valvola liquido batteria di trazione {0}
Hybrid/EV Battery Pack Coolant Control Valve = Valvola liquido batteria di trazione
Hybrid/EV Battery Pack Coolant Pump * = Pompa liquido batteria di trazione {0}
Hybrid/EV Battery Pack Coolant Heater * = Riscaldatore liquido batteria di trazione {0}
Hybrid/EV Battery Pack * = Pacco batteria di trazione {0}
Hybrid/EV Battery Positive Contactor = Contattore positivo batteria di trazione
Hybrid/EV Battery Negative Contactor = Contattore negativo batteria di trazione
Hybrid/EV Battery Precharge Contactor = Contattore di precarica batteria di trazione
Hybrid/EV Battery Precharge Contactor * = Contattore di precarica batteria di trazione {0}
Hybrid/EV Battery Voltage Isolation Sensor = Sensore isolamento batteria di trazione
Hybrid/EV Electronics Coolant Temperature Sensor * = Sensore temperatura liquido elettronica di trazione {0}
Hybrid/EV Electronics Coolant Pump * = Pompa liquido elettronica di trazione {0}
High Voltage System Interlock Circuit * = Circuito di sicurezza alta tensione (interlock) {0}
High Voltage Service Disconnect = Sezionatore di servizio alta tensione
High Voltage Fuse * = Fusibile alta tensione {0}
Drive Motor * = Motore elettrico {0}
Drive Motor * Phase * Current Sensor = Sensore corrente fase {1}, motore elettrico {0}
Drive Motor * Phase * Current = Corrente fase {1}, motore elettrico {0}
Drive Motor * Current = Corrente motore elettrico {0}
Drive Motor * Current Sensor = Sensore corrente motore elettrico {0}
Drive Motor * Phase * = Motore elettrico {0}, fase {1}
Drive Motor * Position Sensor = Sensore posizione motore elettrico {0}
Drive Motor * Position Sensor Circuit * = Sensore posizione motore elettrico {0}, circuito {1}
Drive Motor * Temperature Sensor = Sensore temperatura motore elettrico {0}
Drive Motor * Temperature Sensor * = Sensore temperatura {1} motore elettrico {0}
Drive Motor * Coolant Temperature Sensor = Sensore temperatura liquido motore elettrico {0}
Drive Motor * Inverter = Inverter motore elettrico {0}
Drive Motor * Inverter Power Supply = Alimentazione inverter motore elettrico {0}
Drive Motor * Inverter Voltage Sensor * = Sensore tensione {1} inverter motore elettrico {0}
Drive Motor * Inverter Phase * = Inverter motore elettrico {0}, fase {1}
Drive Motor * Control Module = Centralina motore elettrico {0}
Drive Motor Inverter Temperature Sensor * = Sensore temperatura inverter motore elettrico {0}
Motor Electronics Coolant Pump * = Pompa liquido elettronica motore {0}
Motor Electronics Coolant Pump * Control Module = Centralina pompa liquido elettronica motore {0}
Motor Electronics Coolant Temperature Sensor * = Sensore temperatura liquido elettronica motore {0}
Generator Phase * Current = Corrente fase {0} del generatore
Generator Phase * Current Sensor = Sensore corrente fase {0} del generatore
Generator Position Sensor Circuit * = Sensore posizione generatore, circuito {0}
Generator Position Sensor = Sensore posizione generatore
Generator Temperature Sensor = Sensore temperatura generatore
Generator Current Sensor = Sensore corrente generatore
Generator Inverter = Inverter generatore
Generator Inverter Temperature Sensor * = Sensore temperatura inverter generatore {0}
DC/DC Converter * = Convertitore DC/DC {0}
DC/DC Converter Temperature Sensor * = Sensore temperatura convertitore DC/DC {0}
DC/DC Converter Voltage Sensor * = Sensore tensione convertitore DC/DC {0}
DC/DC Converter Current Sensor * = Sensore corrente convertitore DC/DC {0}
Battery Charger = Caricabatteria di bordo
Battery Charger Input = Ingresso caricabatteria di bordo
Battery Charger * Input Voltage Sensor = Sensore tensione di ingresso caricabatteria {0}
Battery Charger * Input Voltage Sensor * = Sensore {1} tensione di ingresso caricabatteria {0}
Battery Charger * Input Current Sensor = Sensore corrente di ingresso caricabatteria {0}
Battery Charger Coupler Temperature Sensor * = Sensore temperatura presa di ricarica {0}
Battery Charger Coupler Lock = Blocco presa di ricarica
Battery Charger Coupler Unlock = Sblocco presa di ricarica
Battery Charging System Positive Contactor * = Contattore positivo di ricarica {0}
Battery Charging System Negative Contactor * = Contattore negativo di ricarica {0}
Battery Charging System Precharge Contactor = Contattore di precarica del sistema di ricarica
Charge Port Door * = Sportellino di ricarica {0}
Charge Port Door * Open Request Switch = Interruttore di apertura sportellino di ricarica {0}
Charge Port Door * Unlock = Sblocco sportellino di ricarica {0}
Proximity Detection Circuit * = Rilevamento connettore di ricarica (proximity) {0}
A/C Compressor Motor Phase * Current Sensor = Sensore corrente fase {0} motore compressore climatizzatore
A/C Compressor Motor Phase * Current = Corrente fase {0} motore compressore climatizzatore
A/C Compressor Motor Voltage Sensor * = Sensore tensione motore compressore climatizzatore {0}
A/C Compressor Motor Current Sensor = Sensore corrente motore compressore climatizzatore
A/C Compressor Control Module Internal Temperature Sensor * = Sensore temperatura interna centralina compressore climatizzatore {0}
Starter/Generator Phase * Current = Corrente fase {0} motogeneratore di avviamento
Starter/Generator Phase * Current Sensor = Sensore corrente fase {0} motogeneratore di avviamento
Left Front Wheel Speed Sensor * = Sensore giri ruota anteriore sinistra {0}
Right Front Wheel Speed Sensor * = Sensore giri ruota anteriore destra {0}
Left Rear Wheel Speed Sensor * = Sensore giri ruota posteriore sinistra {0}
Right Rear Wheel Speed Sensor * = Sensore giri ruota posteriore destra {0}
ABS Pump Motor = Motorino pompa ABS
Steering Wheel Angle Sensor = Sensore angolo volante
Steering Wheel Position Sensor = Sensore posizione volante
Longitudinal Acceleration Sensor = Sensore accelerazione longitudinale
Left Park Brake Actuator = Attuatore freno di stazionamento sinistro
Right Park Brake Actuator = Attuatore freno di stazionamento destro
Brake Booster Solenoid = Elettrovalvola servofreno
Brake Booster Temperature Sensor * = Sensore temperatura servofreno {0}
Vacuum Sensor * = Sensore di depressione {0}
Wheel Speed Sensors = Sensori giri ruota
Left Front Wheel Speed Sensor = Sensore giri ruota anteriore sinistra
Right Front Wheel Speed Sensor = Sensore giri ruota anteriore destra
Left Rear Wheel Speed Sensor = Sensore giri ruota posteriore sinistra
Right Rear Wheel Speed Sensor = Sensore giri ruota posteriore destra
Rear Wheel Speed Sensor = Sensore giri ruota posteriore
Wheel Speed Sensor Generic = Sensore giri ruota (generico)
Brake Booster = Servofreno
Brake Booster Travel Sensor = Sensore corsa servofreno
Brake Booster Pressure Sensor Power Supply = Alimentazione sensore pressione servofreno
Brake Booster Temperature Sensor Circuit * = Sensore temperatura servofreno {0}
Brake Booster Motor * = Motorino servofreno {0}
Brake Booster Motor * Phase * = Motorino servofreno {0}, fase {1}
Brake Booster Motor * Phase * Current = Corrente fase {1}, motorino servofreno {0}
Brake Booster Motor * Current Sensor = Sensore corrente motorino servofreno {0}
Brake Booster Internal Power Driver = Stadio di potenza interno servofreno
Brake Booster Control Module = Centralina servofreno
4WD/AWD Clutch * = Frizione trazione integrale {0}
4WD/AWD Clutch * Actuator = Attuatore frizione trazione integrale {0}
4WD/AWD Clutch * Temperature = Temperatura frizione trazione integrale {0}
Clutch = Frizione
Drive Motor * Clutch = Frizione motore elettrico {0}
Drive Motor * Clutch Actuator = Attuatore frizione motore elettrico {0}
Drive Motor * Clutch Enable = Abilitazione frizione motore elettrico {0}
Drive Motor * Clutch Pawl Position = Posizione nottolino frizione motore elettrico {0}
Fuel Injector Group * Supply Sense = Alimentazione iniettori, gruppo {0}, controllo
Reductant Injection Valve = Valvola iniezione riducente (AdBlue)
SCR NOx Pre- Catalyst = Precatalizzatore NOx (SCR)
Turbocharger * Boost Control Position = Posizione attuatore turbo {0}
Turbocharger/Supercharger Boost Control Module * = Modulo comando pressione turbo {0}
Turbocharger/Supercharger Bypass Valve * Position = Posizione valvola di bypass turbo {0}
Turbocharger Turbine Inlet Valve Motor Driver = Stadio di comando motorino valvola ingresso turbina turbo
Intake Air Pressure = Pressione aria aspirata
Throttle Actuator * Control Module Processor = Processore centralina farfalla {0}
Exhaust Aftertreatment System * = Post-trattamento scarico {0}
Control Module Power Off Timer = Timer di spegnimento centralina
ECM/PCM Power Input Signal = Segnale di alimentazione in ingresso centralina motore
Fuel Level Output = Uscita livello carburante
Battery Isolation/Voltage Stabilization = Isolamento batteria/stabilizzazione della tensione
Electrical System Voltage Stabilizer Control Module = Centralina stabilizzatore di tensione dell'impianto elettrico
Auxiliary Ignition Switch On/Start Position = Commutatore di accensione ausiliario, posizione marcia/avviamento
Starter/Generator = Motogeneratore di avviamento
Starter/Generator Control Module = Centralina motogeneratore di avviamento
Starter/Generator Excitation Current = Corrente di eccitazione motogeneratore di avviamento
Belt Integrated Starter Generator Belt Tensioner = Tendicinghia del motogeneratore di avviamento a cinghia
Generator Control Module = Centralina generatore
Generator Position = Posizione generatore
Hybrid Generator = Generatore ibrido
Generator Phase * = Generatore, fase {0}
Generator Inverter Power Supply * = Alimentazione inverter generatore {0}
Battery Energy Control Module * = Centralina energia batteria {0}
Hybrid/EV Battery Power Off = Spegnimento batteria di trazione
Hybrid/EV Battery Disable = Disattivazione batteria di trazione
Hybrid/EV Battery Pack Air Flow System = Ventilazione batteria di trazione
Hybrid/EV Battery Pack Air Flow Valve * = Valvola aria batteria di trazione {0}
Hybrid/EV Battery Pack Sensor Module = Modulo sensori batteria di trazione
Hybrid/EV Battery Pack Voltage Variation = Variazione di tensione batteria di trazione
Hybrid/EV Battery Pack Cooling Fan = Ventola di raffreddamento batteria di trazione
Hybrid/EV Battery Pack Cooling Fan Enable = Abilitazione ventola di raffreddamento batteria di trazione
Hybrid/EV Battery Pack Heater = Riscaldatore batteria di trazione
Hybrid/EV Battery Pack Cell Voltage = Tensione celle batteria di trazione
Hybrid/EV Battery Pack * Cell Thickness = Spessore celle pacco batteria di trazione {0}
Hybrid/EV Battery Pack * Cell Thickness Sensor = Sensore spessore celle pacco batteria di trazione {0}
Hybrid/EV Battery Cell Balancing = Bilanciamento celle batteria di trazione
Hybrid/EV Battery Cooling System * = Raffreddamento batteria di trazione {0}
Hybrid/EV Battery Coolant Pump = Pompa liquido batteria di trazione
Hybrid/EV Battery Coolant Level Sensor = Sensore livello liquido batteria di trazione
Hybrid/EV Battery Charging Voltage = Tensione di carica batteria di trazione
Hybrid/EV Battery Discharging Voltage = Tensione di scarica batteria di trazione
Hybrid/EV Battery Charging Current = Corrente di carica batteria di trazione
Hybrid/EV Battery Discharging Current = Corrente di scarica batteria di trazione
Hybrid/EV Battery Temperature = Temperatura batteria di trazione
Hybrid/EV Battery Voltage = Tensione batteria di trazione
Hybrid/EV Battery System Discharge = Scarica sistema batteria di trazione
Hybrid/EV Battery System Precharge Current = Corrente di precarica sistema batteria di trazione
Hybrid/EV Battery Precharge Contactor Control Circuit * = Contattore di precarica batteria di trazione {0}
Hybrid/EV Battery Contactor Control = Comando contattore batteria di trazione
Hybrid/EV Battery Interface Control Module * = Centralina interfaccia batteria di trazione {0}
Hybrid/EV Battery Inductive Charger = Caricabatteria a induzione
Hybrid/EV Battery Inductive Charger Input = Ingresso caricabatteria a induzione
Hybrid/EV Battery Inductive Charger Output Voltage = Tensione di uscita caricabatteria a induzione
Hybrid/EV Battery Inductive Charger Control Module Processor = Processore centralina caricabatteria a induzione
Hybrid/EV Battery Inductive Charger High Voltage Interlock = Circuito di sicurezza alta tensione (interlock) caricabatteria a induzione
Hybrid/EV Battery Inductive Charging System High Voltage Interlock = Circuito di sicurezza alta tensione (interlock) ricarica a induzione
Battery Charging System = Sistema di ricarica batteria
Battery Charging System * High Voltage Interlock = Circuito di sicurezza alta tensione (interlock) sistema di ricarica {0}
Battery Charging Output Voltage = Tensione di uscita ricarica batteria
Battery Charging Mode Switch = Selettore modalità di ricarica batteria
Battery Charge Mode = Modalità di ricarica batteria
Battery Charger * = Caricabatteria {0}
Battery Charger System = Sistema caricabatteria
Battery Charger Hybrid/EV System = Caricabatteria, lato batteria di trazione
Battery Charger * Input = Ingresso caricabatteria {0}
Battery Charger * Output Voltage = Tensione di uscita caricabatteria {0}
Battery Charger * Output Current = Corrente di uscita caricabatteria {0}
Battery Charger * Volt Output Power = Potenza di uscita {0} V caricabatteria
Battery Charger Hybrid/EV Battery Output Power = Potenza di uscita caricabatteria verso la batteria di trazione
Battery Charger * Temperature = Temperatura caricabatteria {0}
Battery Charger * Cooling System = Raffreddamento caricabatteria {0}
Battery Charger Coolant Control Valve = Valvola liquido caricabatteria
Battery Charger * Fuse = Fusibile caricabatteria {0}
Battery Charger Control Module * = Centralina caricabatteria {0}
Battery Charger Control Module * Processor = Processore centralina caricabatteria {0}
Battery Charger * Module = Modulo caricabatteria {0}
Battery Charger * Module Forced Shutdown Voltage = Tensione di spegnimento forzato modulo caricabatteria {0}
Battery Charger * Internal Power Supply = Alimentazione interna caricabatteria {0}
Battery Charger * Charge Sequence Signal * = Segnale {1} sequenza di ricarica, caricabatteria {0}
Battery Charger * Coupler Lock = Blocco presa di ricarica {0}
Battery Charger Coupler Temperature * = Temperatura presa di ricarica {0}
Battery Charger Coupler Status Indicator Control Circuit * = Spia di stato presa di ricarica {0}
Charging Start Switch = Interruttore di avvio ricarica
""")

# Centraline nominate nei codici di rete, con l'articolo. "la centralina ..." si scrive "C ...".
MODULI = tabella("""
Battery Energy Control Module = C energia batteria
A/C Control Module = C climatizzatore
Battery Isolation/Voltage Stabilization Control Module = C isolamento batteria/stabilizzazione della tensione
Hybrid/EV Battery Coolant Pump = la pompa liquido batteria di trazione
Drive Motor * Clutch Actuator = l'attuatore frizione motore elettrico {0}
ECM/PCM = C motore
ECM/PCM * = C motore {0}
TCM = C del cambio
Transmission Control Module = C del cambio
Transfer Case Control Module = C del ripartitore di coppia
Gear Shift Control Module * = C innesto marce {0}
Cruise Control Module = C cruise control
Fuel Injector Control Module = C iniettori
Glow Plug Control Module * = C candelette {0}
Throttle Actuator * Control Module = C farfalla {0}
Throttle Actuator Control Module = C farfalla
Alternative Fuel Control Module = C carburante alternativo
Fuel Pump Control Module = C pompa carburante
Fuel Pump Control Module * = C pompa carburante {0}
Exhaust Gas Recirculation Control Module * = C EGR {0}
Turbocharger/Supercharger Control Module * = C turbo {0}
Turbocharger/Supercharger Boost Control * = il comando pressione turbo {0}
Reductant Control Module = C riducente (AdBlue)
Reductant Heater Control Module = C riscaldatore riducente (AdBlue)
Reductant Quality Module = il modulo qualità riducente (AdBlue)
Air Conditioning Control Module = C climatizzatore
HVAC Control Module = C climatizzazione
HVAC Control Module - Rear = C climatizzazione posteriore
Drive Motor Control Module = C motore elettrico
Drive Motor Control Module * = C motore elettrico {0}
Battery Energy Control Module * = C energia batteria {0}
Battery Monitor Module = il modulo di controllo batteria
Battery Management Control Module = C gestione batteria
Battery Charger Control Module * = C caricabatteria {0}
Four-Wheel Drive Clutch Control Module = C frizione trazione integrale
All Wheel Drive Control Module = C trazione integrale
Coolant Temperature Control Module = C temperatura liquido di raffreddamento
Engine Coolant Pump Control Module = C pompa liquido di raffreddamento
PTO Control Module = C presa di forza
Fuel Additive Control Module = C additivo carburante
Fuel Cell Control Module = C celle a combustibile
Fuel Heater Control Module = C riscaldatore carburante
Catalyst Heater Control Module = C riscaldatore catalizzatore
Exhaust Gas Sensor Module * = il modulo sensore gas di scarico {0}
Rocker Arm Control Module * = C bilancieri {0}
Camshaft Position Control Module = C variatore di fase
Starter / Generator Control Module = C motogeneratore di avviamento
Generator * Control Module = C alternatore {0}
Anti-Lock Brake System (ABS) Control Module = C ABS
Anti-Lock Brake System (ABS) Control Module * = C ABS {0}
Vehicle Dynamics Control Module = C dinamica del veicolo
Yaw Rate Sensor Module = il modulo sensore di imbardata
Lateral Acceleration Sensor Module = il modulo sensore accelerazione laterale
Multi-axis Acceleration Sensor Module * = il modulo sensore accelerazione multiasse {0}
Steering Angle Sensor Module = il modulo sensore angolo di sterzo
Tire Pressure Monitor Module = il modulo pressione pneumatici
Park Brake Control Module = C freno di stazionamento
Brake System Control Module * = C impianto freni {0}
Electronic Brake Booster Control Module * = C servofreno elettronico {0}
Brake Booster Control = il comando servofreno
Trailer Brake Control Module = C freno rimorchio
Chassis Control Module * = C telaio {0}
Suspension Control Module * = C sospensioni {0}
Active Roll Control Module = C antirollio attivo
Active Vibration Control Module = C vibrazioni attive
Steering Effort Control Module = C sforzo volante
Steering Column Control Module = C piantone sterzo
Column Lock Module = il modulo bloccasterzo
Power Steering Control Module = C servosterzo
Power Steering Control Module * = C servosterzo {0}
Power Steering Control Module - Rear = C sterzo posteriore
Differential Control Module - Front = C differenziale anteriore
Differential Control Module - Rear = C differenziale posteriore
Accelerator Pedal Module = il modulo pedale acceleratore
Pedestrian Alert Control Module = C avviso pedoni
Body Control Module = C abitacolo
Body Control Module * = C abitacolo {0}
Serial Data Gateway Module * = il modulo gateway {0}
Mirror Control Module * = C specchietti {0}
Restraints Control Module = C airbag
Side Restraints Control Module - Left = C airbag laterale sinistra
Side Restraints Control Module - Right = C airbag laterale destra
Restraints Occupant Classification System Module = il modulo riconoscimento occupante
Restraints System Sensor * = il sensore airbag {0}
Seat Belt Pretensioner Module * = il modulo pretensionatore cintura {0}
Instrument Panel Cluster (IPC) Control Module = il quadro strumenti
Instrument Panel Cluster Control Module = il quadro strumenti
Instrument Panel Control Module = C cruscotto
Information Center * = il display informazioni {0}
Head Up Display = l'head-up display
Parking Assist Control Module * = C assistenza al parcheggio {0}
Automated Driving System Control Module * = C guida automatica {0}
Automated Driving System Interface Module * = il modulo interfaccia guida automatica {0}
Audible Alert Control Module = C avvisi acustici
Compass Module = il modulo bussola
Navigation Display Module = il display navigatore
Navigation Control Module = C navigatore
Global Positioning System Module = il modulo GPS
Auxiliary Heater Control Module = C riscaldatore ausiliario
Vehicle Immobilizer Control Module = C immobilizer
Vehicle Security Control Module = C antifurto
Sunroof Control Module = C tetto apribile
Moveable Roof Control Module * = C tetto mobile {0}
Folding Top Control Module = C capote
A/C Compressor Control Module = C compressore climatizzatore
Automatic Lighting Control Module = C luci automatiche
Headlamp Control Module * = C fari {0}
Headlamp Leveling Control Module * = C livellamento fari {0}
Lighting Control Module - Front = C luci anteriori
Lighting Control Module - Rear * = C luci posteriori {0}
Lighting Driver Control Module * = C pilotaggio luci {0}
Interior Lighting Control Module * = C luci interne {0}
Radio = la radio
Radio Transceiver = il ricetrasmettitore radio
Antenna Control Module = C antenna
Audio Amplifier * = l'amplificatore audio {0}
Digital Disc Player/Changer Module * = il lettore/caricatore dischi {0}
Digital Audio Control Module * = C audio digitale {0}
Television = il televisore
Personal Computer = il computer
Entertainment Control Module - Front = C intrattenimento anteriore
Entertainment Control Module - Rear * = C intrattenimento posteriore {0}
Telephone Control Module = C telefono
Telematic Control Module = C telematica
Speech Recognition Module = il modulo riconoscimento vocale
Door Control Module * = C porta {0}
Door Switch * = l'interruttore porta {0}
Door Window Motor * = il motorino alzacristallo {0}
Rear Gate Module = il modulo portellone
Rain Sensing Module = il modulo sensore pioggia
Seat Control Module * = C sedile {0}
Seat Control Switch Module * = il modulo comandi sedile {0}
Heated Steering Wheel Module = il modulo volante riscaldato
Wireless Accessory Charging Module * = il modulo ricarica senza fili {0}
Remote Function Actuation Module = il modulo telecomando
Remote Start Module = il modulo avviamento a distanza
Side Obstacle Detection Control Module * = C rilevamento ostacoli laterali {0}
Front Distance Range Sensor - Single Sensor or Center = il sensore di distanza anteriore, unico o centrale
Front Distance Range Sensor - Left = il sensore di distanza anteriore sinistro
Front Distance Range Sensor - Right = il sensore di distanza anteriore destro
Front Radar Module * = il radar anteriore {0}
Rear Radar Module * = il radar posteriore {0}
Camera Module - Rear = la telecamera posteriore
Image Processing Module * = il modulo elaborazione immagini {0}
Image Processing Sensor * = il sensore elaborazione immagini {0}
Driver Monitoring System Module = il modulo controllo conducente
Night Vision Control Module = C visione notturna
Switch Input Module * = il modulo ingresso interruttori {0}
Tachograph Module = il tachigrafo
Haptic Control Module = C comandi aptici
Running Board Control Module * = C pedane {0}
Active Grille Air Shutter Module * = il modulo alette attive della griglia {0}
Transmission Fluid Pump Module * = il modulo pompa olio cambio {0}
Transmission Range Control Module = C selettore cambio
Park Lock/Pawl Control Module = C nottolino di parcheggio
DC/DC Converter Control Module * = C convertitore DC/DC {0}
DC/AC Converter Control Module * = C convertitore DC/AC {0}
AC/DC Converter Control Module * = C convertitore AC/DC {0}
AC/AC Converter Control Module = C convertitore AC/AC
Hybrid/EV Powertrain Control Module = C propulsione ibrida/elettrica
Hybrid/EV Battery Interface Control Module * = C interfaccia batteria di trazione {0}
Hybrid/EV Battery Pack Sensor Module = il modulo sensori batteria di trazione
Hybrid/EV Battery Inductive Charging Module = il modulo ricarica a induzione
Hybrid/EV Battery Inductive Charger Control Module = C ricarica a induzione
Off-Board Charger Control Module = C caricatore esterno
Ion Sense Module = il modulo di rilevamento ionizzazione
Evaporative Emission System Leak Detection Control Module = C ricerca perdite vapori carburante (EVAP)
Vehicle Thermal Management Control Module = C gestione termica del veicolo
""")
ARTICOLI = {"Sensore": "il ", "Valvola": "la ", "Attuatore": "l'", "Pompa": "la ", "Ventola": "la ", "Debimetro": "il ", "Riscaldatore": "il ", "Frizione": "la "}

# Frasi con numeri o lettere che non seguono lo schema componente + guasto; {0}, {1}... sono i gruppi.
SCHEMI = [
    (r"Cylinder (\d+) Misfire Detected", "Mancata combustione nel cilindro {0}"),
    (r"Cylinder (\d+) Contribution/Balance", "Cilindro {0}: contributo/bilanciamento irregolare"),
    (r"Cylinder (\d+) Glow Plug Incorrect", "Candeletta cilindro {0}: non corretta"),
    (r"Crankshaft Position - Camshaft Position Correlation Bank (\d) Sensor ([AB])", "Albero motore e albero a camme non in fase, sensore {1} (distribuzione, bancata {0})"),
    (r"O2 Sensor Signals Swapped Bank (\d) Sensor (\d) ?/ ?Bank (\d) Sensor (\d)", "Sonde lambda con segnali scambiati: bancata {0} sensore {1} e bancata {2} sensore {3}"),
    (r"Fan (\d) Control Module Overtemperature", "Centralina ventola radiatore {0}: surriscaldamento"),
    (r"Turbocharger/Supercharger ([A-Z]) Turbine Overspeed", "Turbo {0}: velocità della turbina eccessiva"),
    (r"Turbocharger/Supercharger ([A-Z]) Overboost Condition", "Turbo {0}: pressione troppo alta"),
    (r"Turbocharger/Supercharger ([A-Z]) Underboost Condition", "Turbo {0}: pressione troppo bassa"),
    (r"System Too Lean Bank (\d)", "Miscela troppo magra (bancata {0})"),
    (r"System Too Rich Bank (\d)", "Miscela troppo ricca (bancata {0})"),
    (r"System Too Lean at Idle Bank (\d)", "Miscela troppo magra al minimo (bancata {0})"),
    (r"System Too Rich at Idle Bank (\d)", "Miscela troppo ricca al minimo (bancata {0})"),
    (r"System Too Lean Off Idle Bank (\d)", "Miscela troppo magra fuori dal minimo (bancata {0})"),
    (r"System Too Rich Off Idle Bank (\d)", "Miscela troppo ricca fuori dal minimo (bancata {0})"),
    (r"System Too Lean at Higher Load Bank (\d)", "Miscela troppo magra ad alto carico (bancata {0})"),
    (r"System Too Rich at Higher Load Bank (\d)", "Miscela troppo ricca ad alto carico (bancata {0})"),
    (r"Post Catalyst Fuel Trim System Too Lean Bank (\d)", "Correzione carburante dopo il catalizzatore: miscela troppo magra (bancata {0})"),
    (r"Post Catalyst Fuel Trim System Too Rich Bank (\d)", "Correzione carburante dopo il catalizzatore: miscela troppo ricca (bancata {0})"),
    (r"Bank (\d) Air-Fuel Ratio Imbalance", "Miscela aria/carburante sbilanciata (bancata {0})"),
    (r"EGR ([B-Z]) Flow", "Valvola EGR {0}: flusso anomalo"),
    (r"Fuel Rail Pressure Too Low - Engine Cranking Bank (\d)", "Pressione carburante nel rail troppo bassa durante l'avviamento (bancata {0})"),
    (r"Particulate Filter Deteriorated/Missing Substrate Bank (\d)", "Filtro antiparticolato (FAP): substrato deteriorato o mancante (bancata {0})"),
    (r"Particulate Filter Restriction - Ash Accumulation Bank (\d)", "Filtro antiparticolato (FAP) intasato: accumulo di cenere (bancata {0})"),
    (r"Particulate Filter Restriction - Soot Accumulation Bank (\d)", "Filtro antiparticolato (FAP) intasato: troppa fuliggine (bancata {0})"),
    (r"Particulate Filter Restriction - Soot Accumulation Too High Bank (\d)", "Filtro antiparticolato (FAP) intasato: accumulo di fuliggine troppo alto (bancata {0})"),
    (r"Particulate Filter ([A-Z]) Incorrect", "Filtro antiparticolato (FAP) {0}: non corretto"),
    (r"Exhaust Temperature Too Low For Particulate Filter Regeneration Bank (\d)", "Temperatura di scarico troppo bassa per la rigenerazione del filtro antiparticolato (FAP) (bancata {0})"),
    (r"Exhaust Temperature Too High For Particulate Filter Regeneration Bank (\d)", "Temperatura di scarico troppo alta per la rigenerazione del filtro antiparticolato (FAP) (bancata {0})"),
    (r"Air Flow Restriction/Air Leak Between Air Filter and MAF Bank (\d)", "Passaggio d'aria ostruito o perdita d'aria tra filtro aria e debimetro (bancata {0})"),
    (r"SCR NOx Catalyst Efficiency Below Threshold Bank (\d) Catalyst (\d)", "Catalizzatore NOx (SCR) {1} (bancata {0}): efficienza sotto la soglia"),
    (r"Crankcase Ventilation System - Hose ([A-Z]) Disconnected", "Sistema di ricircolo vapori olio: tubo {0} scollegato"),
    (r"Hybrid/EV Battery Voltage/Drive Motor ([A-Z]) Inverter Voltage Correlation", "Tensione batteria di trazione e tensione inverter motore elettrico {0} non coerenti tra loro"),
    (r"Fuel Trim Bank (\d)", "Correzione carburante anomala (bancata {0})"),
    (r"Catalyst System Efficiency Below Threshold Bank (\d)", "Catalizzatore: efficienza sotto la soglia (bancata {0})"),
    (r"Warm Up Catalyst Efficiency Below Threshold Bank (\d)", "Precatalizzatore: efficienza sotto la soglia (bancata {0})"),
    (r"Heated Catalyst Efficiency Below Threshold Bank (\d)", "Catalizzatore riscaldato: efficienza sotto la soglia (bancata {0})"),
    (r"Heated Catalyst Temperature Below Threshold Bank (\d)", "Catalizzatore riscaldato: temperatura sotto la soglia (bancata {0})"),
    (r"AIR System Insufficient Flow Bank (\d)", "Aria secondaria: flusso insufficiente (bancata {0})"),
    (r"Gear (\d+) Incorrect Ratio", "Cambio: rapporto non corretto in {0}ª marcia"),
    (r"Stuck in Gear (\d+)", "Cambio bloccato in {0}ª marcia"),
    (r"Unable [Tt]o Engage Gear (\d+)", "Cambio: la {0}ª marcia non si innesta"),
    (r"(\d)-(\d) Shift", "Cambio: guasto nel passaggio dalla {0}ª alla {1}ª marcia"),
    (r"Excessive Clutch ([A-Z]) Slippage", "Frizione {0}: slittamento eccessivo"),
    (r"Transmission Friction Element ([A-Z]) Slip Detected", "Elemento di attrito cambio {0}: slittamento rilevato"),
    (r"Incorrect Shift [Ff]rom Gear (\d+)", "Cambio: passaggio non corretto dalla {0}ª marcia"),
    (r"Water in Fuel Condition - Sensor ([A-Z])", "Acqua nel carburante rilevata dal sensore {0}"),
    (r"Shift Fork ([A-Z]) Position Sensor Incorrect Neutral Position Indicated", "Sensore posizione forcella cambio {0}: indica una posizione di folle non corretta"),
    (r"Control Module Communication Bus ([A-Z]) Off", "Rete di comunicazione {0} tra centraline spenta"),
    (r"NOx Sensor ([A-Z]) Received Invalid Data From ECM/PCM", "Sensore NOx {0}: dati non validi ricevuti dalla centralina motore"),
    (r"Hybrid/EV Battery Pack (\w+) Deterioration", "Pacco batteria di trazione {0}: deterioramento"),
]
RETI = {"High Speed CAN": "Rete CAN ad alta velocità", "Medium Speed CAN": "Rete CAN a media velocità", "Low Speed CAN": "Rete CAN a bassa velocità"}
LINEA = {"Open": "interrotta", "Low": "livello troppo basso", "High": "livello troppo alto"}

# Funzioni controllate dalla centralina al proprio interno: "Internal Control Module X Performance".
INTERNI = tabella("""
Monitoring Processor = processore di sorveglianza
A/D Processing = conversione dei segnali analogici
Main Processor = processore principale
Accelerator Pedal Position = posizione pedale acceleratore
Throttle Position = posizione farfalla
Coolant Temperature = temperatura liquido di raffreddamento
Torque = coppia
Torque Calculation = calcolo della coppia
Engine RPM = giri motore
Engine Air Mass = massa d'aria del motore
Brake Signal = segnale freno
Throttle Actuator Controller = comando attuatore farfalla
Fuel Injector Control = comando iniettori
Vehicle Speed = velocità veicolo
Ignition Coil Control = comando bobine di accensione
Transmission Range Sensor = sensore posizione selettore cambio
Clutch Pedal = pedale frizione
Hybrid/EV Battery Monitor = sorveglianza batteria di trazione
""")
# Regolazioni ad anello chiuso, per i tempi di ingresso e i limiti raggiunti.
ANELLI = tabella("""
Fuel Pressure = pressione carburante
Air/Fuel Ratio = rapporto aria/carburante
EGR = EGR
Turbocharger * Boost = pressione turbo {0}
Cylinder Balance = bilanciamento cilindri
Reductant Injection = iniezione riducente (AdBlue)
Particulate Filter Regeneration = rigenerazione filtro antiparticolato (FAP)
NOx Adsorber = accumulatore NOx
""")
LIMITI = tabella("""
System Too Rich = miscela troppo ricca
System Too Lean = miscela troppo magra
Pressure Too High = pressione troppo alta
Pressure Too Low = pressione troppo bassa
Flow Too High = flusso troppo alto
Flow Too Low = flusso troppo basso
Temperature Too High = temperatura troppo alta
Temperature Too Low = temperatura troppo bassa
Too High = valore troppo alto
""")

# Frasi intere, legate al singolo codice.
FRASI = {
    "P0487": "Farfalla di aspirazione (EGR): circuito guasto o interrotto",
    "P052F": "Centralina candelette: tensione dell'impianto elettrico anomala",
    "P226B": "Turbo: pressione troppo alta, causa meccanica",
    "P2CB6": "Turbo B: funzionamento anomalo del sistema di sovralimentazione",
    "P2CB7": "Turbo B: pressione non rilevata, causa meccanica",
    "P2CB8": "Turbo B: pressione troppo alta, causa meccanica",
    "P2D2F": "Turbo (avviamento a freddo): pressione troppo bassa",
    "P2D30": "Turbo (avviamento a freddo): pressione troppo alta",
    "P2289": "Pressione di comando iniettori troppo alta a motore spento",
    "P2291": "Pressione di comando iniettori troppo bassa durante l'avviamento",
    "P2292": "Pressione di comando iniettori irregolare",
    "P2E83": "Pressione carburante nel rail anomala a motore spento",
    "P2A40": "Carburante alternativo: rilevata una perdita dagli iniettori verso il rail",
    "P214B": "Catalizzatore NOx (SCR): temperatura in ingresso troppo alta durante la rigenerazione del filtro antiparticolato (FAP)",
    "P214D": "Catalizzatore NOx (SCR): temperatura in uscita troppo alta durante la rigenerazione del filtro antiparticolato (FAP)",
    "P2B9B": "Condizioni del veicolo non adatte alla rigenerazione del sensore particolato",
    "P2CA4": "Sensori pressione filtro antiparticolato (FAP) A e B: segnali scambiati",
    "P2D1C": "Rapporto tra EGR A e B (avviamento a freddo): funzionamento anomalo",
    "P034A": "Sensore giri (albero motore): posizione di partenza dell'albero motore non corretta",
    "P034B": "Sensore giri (albero motore): verso di rotazione dell'albero motore non corretto",
    "P0A0F": "Il motore non si è avviato",
    "P0E4E": "Il motore non ha girato all'avviamento",
    "P2D58": "Generatore B: funzionamento meccanico anomalo",
    "P2EB7": "Sostituire la batteria a 12 V",
    "P2502": "Impianto di ricarica: tensione anomala",
    "P20CA": "Pressione aria iniezione riducente (AdBlue): perdita",
    "C003F": "Sensori giri ruota: versi di rotazione non coerenti tra loro",
    "P0A80": "Sostituire il pacco batteria di trazione",
    "P0AA6": "Batteria di trazione: guasto di isolamento del sistema",
    "P0AFE": "Tensione del sistema batteria di trazione troppo bassa per l'elevazione della tensione",
    "P0D90": "Ingresso caricabatteria di bordo: frequenza non corretta",
    "P0E71": "Coppia erogata dal generatore anomala",
    "P0E74": "Batteria di trazione: guasto di isolamento interno",
    "P2C85": "Batteria di trazione: guasto di isolamento esterno",
    "P2C86": "Batteria di trazione: avviso di isolamento interno",
    "P2C87": "Batteria di trazione: avviso di isolamento esterno",
    "P2C88": "Batteria di trazione: avviso di isolamento del sistema",
    "P0EF0": "Sblocco presa di ricarica disattivato: alta tensione presente",
    "P2D39": "Distacco forzato della batteria di trazione",
    "P2DFC": "Rilevata una perdita di liquido batteria di trazione",
    "P007F": "Sensori temperatura intercooler: bancata 1 e bancata 2 non coerenti tra loro",
    "P00B9": "Pressione carburante nel circuito di bassa pressione troppo bassa, con temperatura esterna bassa",
    "P00BC": "Debimetro (misura dell'aria aspirata): valore non plausibile, portata d'aria troppo bassa",
    "P00BD": "Debimetro (misura dell'aria aspirata): valore non plausibile, portata d'aria troppo alta",
    "P00BE": "Debimetro B: valore non plausibile, portata d'aria troppo bassa",
    "P00BF": "Debimetro B: valore non plausibile, portata d'aria troppo alta",
    "P0483": "Ventola radiatore: controllo di plausibilità",
    "P054E": "Regolazione del minimo: quantità di carburante più bassa del previsto",
    "P054F": "Regolazione del minimo: quantità di carburante più alta del previsto",
    "P05CB": "Hardware del veicolo non compatibile",
    "P06B8": "Centralina: errore della memoria non volatile (NVRAM)",
    "P2073": "Pressione collettore/debimetro non coerente con la farfalla al minimo",
    "P2074": "Pressione collettore/debimetro non coerente con la farfalla ad alto carico",
    "P211A": "Farfalla motorizzata B bloccata aperta",
    "P211B": "Farfalla motorizzata B bloccata chiusa",
    "P2585": "Accensione della spia di avviso richiesta dalla centralina additivo carburante",
    "P25B2": "Sensore livello carburante A o B bloccato",
    "P2B57": "Pressione olio motore bassa: comando albero a camme disattivato",
    "P2BA6": "NOx oltre il limite: funzionamento anomalo del catalizzatore NOx (SCR)",
    "P2C79": "Accumulatore NOx: limite di zolfo superato",
    "P2D1D": "Impianto riducente (AdBlue): rilevata una perdita piccola",
    "P2D1E": "Impianto riducente (AdBlue): rilevata una perdita grande",
    "P0148": "Errore nella mandata del carburante",
    "P0A3B": "Generatore A: surriscaldamento",
    "P2D59": "Generatore B: surriscaldamento",
    "P2D57": "Generatore B: valore non plausibile",
    "P0168": "Temperatura carburante troppo alta",
    "P0169": "Composizione del carburante non corretta",
    "P00B7": "Flusso del liquido di raffreddamento basso o anomalo",
    "P00FE": "Linea vapori del serbatoio carburante (EVAP) ristretta o ostruita",
    "P0215": "Elettrovalvola di arresto motore",
    "P018F": "Valvola di sovrapressione dell'impianto carburante: interventi frequenti",
    "P0297": "Velocità del veicolo eccessiva",
    "P0313": "Mancata combustione rilevata con poco carburante",
    "P0314": "Mancata combustione su un solo cilindro (non specificato)",
    "P0315": "Variazione del sistema di posizione albero motore non appresa",
    "P0316": "Mancata combustione rilevata all'avviamento (primi 1000 giri)",
    "P0363": "Mancata combustione rilevata: alimentazione carburante disattivata",
    "P032F": "Il motore a combustione produce una coppia insufficiente",
    "P033F": "Persa la sincronizzazione tra albero motore e albero a camme",
    "P0350": "Bobina di accensione, primario/secondario: circuito guasto o interrotto",
    "P0441": "Vapori carburante (EVAP): flusso di recupero non corretto",
    "P0442": "Vapori carburante (EVAP): rilevata una perdita piccola",
    "P0455": "Vapori carburante (EVAP): rilevata una perdita grande",
    "P0456": "Vapori carburante (EVAP): rilevata una perdita molto piccola",
    "P0457": "Vapori carburante (EVAP): rilevata una perdita (tappo carburante lento o assente)",
    "P0485": "Ventola radiatore: circuito di alimentazione/massa",
    "P0484": "Ventola radiatore: corrente troppo alta nel circuito",
    "P0496": "Vapori carburante (EVAP): flusso di recupero alto",
    "P0497": "Vapori carburante (EVAP): flusso di recupero basso",
    "P04DB": "Sistema di ricircolo vapori olio scollegato",
    "P050D": "Avviamento a freddo: minimo irregolare",
    "P0513": "Chiave immobilizer non corretta",
    "P051F": "Filtro ricircolo vapori olio (PCV) intasato",
    "P0574": "Cruise control: velocità del veicolo troppo alta",
    "P05BB": "Sistemi di ritenuta attivati",
    "P062F": "Centralina: errore della memoria EEPROM",
    "P0614": "Centraline motore e cambio non compatibili",
    "P0630": "Numero di telaio (VIN) non programmato o non compatibile: centralina motore",
    "P0631": "Numero di telaio (VIN) non programmato o non compatibile: centralina cambio",
    "P0632": "Contachilometri non programmato: centralina motore",
    "P0633": "Chiave immobilizer non programmata: centralina motore",
    "P064F": "Rilevato software o calibrazione non autorizzati",
    "P072A": "Cambio bloccato in folle",
    "P072B": "Cambio bloccato in retromarcia",
    "P0730": "Cambio: rapporto non corretto",
    "P0736": "Cambio: rapporto non corretto in retromarcia",
    "P073D": "Cambio: la folle non si innesta",
    "P073E": "Cambio: la retromarcia non si innesta",
    "P0780": "Cambio: errore di cambiata",
    "P07E4": "Cambio: la posizione di parcheggio non si innesta",
    "P07E6": "Cambio bloccato in parcheggio",
    "P088A": "Filtro olio cambio deteriorato",
    "P088B": "Filtro olio cambio molto deteriorato",
    "P0893": "Cambio: più marce innestate insieme",
    "P0894": "Cambio: slittamento di un componente",
    "P0895": "Cambio: tempo di cambiata troppo breve",
    "P0896": "Cambio: tempo di cambiata troppo lungo",
    "P0897": "Olio cambio deteriorato",
    "P202D": "Perdita di riducente (AdBlue)",
    "P218F": "Riducente (AdBlue): nessun flusso rilevato",
    "P2181": "Impianto di raffreddamento: funzionamento anomalo",
    "P2281": "Perdita d'aria tra debimetro e corpo farfallato",
    "P2282": "Perdita d'aria tra corpo farfallato e valvole di aspirazione",
    "P2299": "Pedale freno e pedale acceleratore: posizioni incompatibili",
    "P240F": "EGR: risposta lenta",
    "P246B": "Condizioni del veicolo non adatte alla rigenerazione del filtro antiparticolato (FAP)",
    "P243C": "Filtro antiparticolato (FAP): frequenza di rigenerazione anomala",
    "P243D": "Filtro antiparticolato (FAP): durata della rigenerazione anomala",
    "P253F": "Olio motore deteriorato",
    "P25A3": "Cofano motore aperto",
    "P262A": "Iniettore: preiniezione non appresa",
    "P2672": "Pompa iniezione: scostamento della fasatura",
    "P2673": "Pompa iniezione: calibrazione della fasatura non appresa",
    "P2674": "Pompa iniezione: calibrazione del carburante non appresa",
    "P268A": "Iniettori: calibrazione non appresa o non programmata",
    "P268B": "Pompa carburante alta pressione: calibrazione non appresa o non programmata",
    "P2ADF": "Perdita d'aria nell'aspirazione",
    "P2BA7": "NOx oltre il limite: serbatoio del reagente vuoto",
    "P2BA8": "NOx oltre il limite: dosaggio del reagente interrotto",
    "P2BA9": "NOx oltre il limite: qualità del reagente insufficiente",
    "P2BAA": "NOx oltre il limite: consumo di reagente basso",
    "P2BAB": "NOx oltre il limite: flusso EGR non corretto",
    "P2BAC": "NOx oltre il limite: EGR disattivata",
    "P2BAD": "NOx oltre il limite: causa sconosciuta",
    "U0300": "Software delle centraline non compatibile",
    "U0400": "Dati non validi ricevuti",
    "U3002": "Numero di telaio (VIN)",
    "P0068": "Pressione collettore/debimetro non coerente con la farfalla",
    "P0069": "Pressione collettore non coerente con quella atmosferica",
    "P0049": "Turbo: velocità della turbina eccessiva",
    "P000F": "Valvola di sovrapressione dell'impianto carburante intervenuta",
    "P0087": "Pressione carburante nel rail troppo bassa",
    "P0088": "Pressione carburante nel rail troppo alta",
    "P0093": "Perdita di carburante rilevata: perdita grande",
    "P0094": "Perdita di carburante rilevata: perdita piccola",
    "P0125": "Temperatura motore insufficiente per la regolazione del carburante",
    "P0126": "Temperatura motore insufficiente per un funzionamento stabile",
    "P0127": "Temperatura dell'aria aspirata troppo alta",
    "P0128": "Termostato: il motore non raggiunge la temperatura giusta",
    "P0216": "Comando fasatura iniezione: guasto nel circuito",
    "P0217": "Motore surriscaldato",
    "P0219": "Fuorigiri del motore",
    "P0234": "Turbo: pressione troppo alta",
    "P0299": "Turbo: pressione troppo bassa",
    "P0243": "Attuatore wastegate del turbo: guasto",
    "P0251": "Pompa iniezione: dosaggio carburante",
    "P0252": "Pompa iniezione: dosaggio carburante non plausibile",
    "P0300": "Mancate combustioni su più cilindri",
    "P0380": "Candelette, circuito A: guasto",
    "P0382": "Candelette, circuito B: guasto",
    "P0400": "EGR: flusso anomalo",
    "P0401": "EGR: flusso insufficiente",
    "P0402": "EGR: flusso eccessivo",
    "P0475": "Valvola pressione scarico: guasto",
    "P0504": "Interruttori del pedale freno A e B non coerenti",
    "P0505": "Regolazione del minimo: guasto",
    "P0506": "Regime del minimo più basso del previsto",
    "P0507": "Regime del minimo più alto del previsto",
    "P0524": "Pressione olio motore troppo bassa",
    "P0534": "Climatizzatore: perdita di gas refrigerante",
    "P0560": "Tensione dell'impianto elettrico anomala",
    "P0561": "Tensione dell'impianto elettrico instabile",
    "P0562": "Tensione dell'impianto elettrico troppo bassa",
    "P0563": "Tensione dell'impianto elettrico troppo alta",
    "P0600": "Comunicazione seriale tra centraline: guasto",
    "P0601": "Centralina: errore di controllo della memoria",
    "P0602": "Centralina: errore di programmazione",
    "P0603": "Centralina: errore della memoria permanente (KAM)",
    "P0604": "Centralina: errore della memoria RAM",
    "P0605": "Centralina: errore della memoria ROM",
    "P0606": "Centralina: errore del processore",
    "P0607": "Centralina: funzionamento anomalo",
    "P0610": "Centralina: errore nelle opzioni del veicolo",
    "P0611": "Centralina iniettori: funzionamento anomalo",
    "P0700": "Cambio automatico: guasto segnalato dalla sua centralina",
    "P2002": "Filtro antiparticolato (FAP): efficienza sotto la soglia",
    "P2111": "Farfalla motorizzata bloccata aperta",
    "P2112": "Farfalla motorizzata bloccata chiusa",
    "P2135": "Sensori farfalla/acceleratore A e B non coerenti",
    "P2138": "Sensori farfalla/acceleratore D ed E non coerenti",
    "P2262": "Turbo: pressione non rilevata, causa meccanica",
    "P2263": "Turbo: funzionamento anomalo del sistema di sovralimentazione",
    "P2279": "Perdita d'aria nell'aspirazione",
    "P2413": "EGR: funzionamento anomalo del sistema",
    "P2457": "Scambiatore EGR: efficienza sotto la soglia",
    "P2458": "Filtro antiparticolato (FAP): durata della rigenerazione anomala",
    "P2459": "Filtro antiparticolato (FAP): frequenza di rigenerazione anomala",
    "P2463": "Filtro antiparticolato (FAP) intasato: troppa fuliggine",
    "P2503": "Impianto di ricarica: tensione bassa",
    "U0001": "Rete CAN ad alta velocità: guasto",
    "U0100": "Persa la comunicazione con la centralina motore",
    "U0121": "Persa la comunicazione con la centralina ABS",
    "U0131": "Persa la comunicazione con il servosterzo",
    "U0151": "Persa la comunicazione con la centralina airbag",
    "U0164": "Persa la comunicazione con il climatizzatore",
    "U0401": "Dati non validi ricevuti dalla centralina motore",
    "U0415": "Dati non validi ricevuti dalla centralina ABS",
}

VARIABILE = re.compile(r'"?(?<![\w/&-])([A-Z](?:-[A-Z]){2}|[A-Z]|\d+)(?![\w/&-])"?')


def minuscola(s):
    """Iniziale minuscola, tranne per sigle e marchi (EGR, NOx, AdBlue)."""
    return s[0].lower() + s[1:] if s[1:2].islower() and not s.startswith("AdBlue") else s


def modello(tab, nome):
    if nome in tab:
        return tab[nome]
    italiano = tab.get(VARIABILE.sub("*", nome))
    return italiano and italiano.format(*VARIABILE.findall(nome))


def componente(nome):
    trovato = COMPONENTI.get(nome) or modello(MODELLI, nome)
    if trovato:
        return trovato
    if nome.startswith("Cold Start "):
        c = componente(nome[11:])
        return c and c + " (avviamento a freddo)"
    for schema, italiano in (
        (r"(.+) Position Sensor(?:/Switch)?(?: ([A-Z]|\d))?", "Sensore{1} posizione {0}"),
        (r"(.+) Supply(?: Voltage)?", "Alimentazione {0}"),
        (r"(.+) Relay", "Relè {0}"),
    ):
        m = re.fullmatch(schema, nome)
        c = m and componente(m[1])
        if c:
            lettera = f" {m[2]}" if m.lastindex == 2 else ""
            return italiano.format(minuscola(c), lettera)
    return None


def coppia(nome):
    """Due sensori o due grandezze che non vanno d'accordo: "X A/B" oppure "X/Y", "X - Y"."""
    m = re.fullmatch(r"(.+) ([A-Z]|\d)/([A-Z]|\d)", nome)
    if m:
        c = componente(f"{m[1]} 0")
        return c and "0" in c and f"{re.sub(' ?0', '', c, count=1)}: {m[2]} e {m[3]} non coerenti tra loro"
    for m in re.finditer(r" - | ?/ ?", nome):
        prima, seconda = componente(nome[: m.start()]), componente(nome[m.end():])
        if prima and seconda:
            return f"{prima} e {minuscola(seconda)}: non coerenti tra loro"
    return None


def con_articolo(modulo):
    chi = modello(MODULI, modulo)
    if chi:
        return re.sub(r"^C ", "la centralina ", chi)
    c = componente(modulo)
    return c and c.split()[0] in ARTICOLI and ARTICOLI[c.split()[0]] + minuscola(c)


def da(chi):
    for articolo, preposizione in (("il ", "dal "), ("la ", "dalla "), ("l'", "dall'")):
        if chi.startswith(articolo):
            return preposizione + chi[len(articolo):]


def rete(testo):
    """Codici U: comunicazione persa, dati non validi, linee della rete."""
    testo, coda = bancata(testo)
    m = re.fullmatch(r"(Lost Communications?|Invalid Data Received|Software Incompatibility) (?:With|From) (.+)", testo, re.I)
    if m:
        chi = con_articolo(re.sub(" Circuit(?= [A-Z]$|$)", "", m[2]))
        if not chi:
            return ""
        chi += coda
        if m[1][0] == "L":
            return f"Persa la comunicazione con {chi}"
        return f"Software non compatibile con {chi}" if m[1][0] == "S" else f"Dati non validi ricevuti {da(chi)}"
    m = re.fullmatch(r"(?:(\w+ Speed CAN) Communication Bus|Vehicle Communication Bus ([A-Z]))(?: (.+))?", testo)
    if not m:
        return ""
    nome = RETI[m[1]] if m[1] else f"Rete di comunicazione {m[2]}"
    if not m[3]:
        return f"{nome}: guasto"
    if m[3] == "Performance":
        return f"{nome}: funzionamento anomalo"
    linea = re.fullmatch(r"\(?([+-])\)? (Open|Low|High)", m[3])
    if linea:
        return f"{nome}, linea ({linea[1]}): {LINEA[linea[2]]}"
    if re.fullmatch(r"\(?-\)? [Ss]horted to Bus(?: [A-Z])? \(?\+\)?", m[3]):
        return f"{nome}: linee (-) e (+) in corto tra loro"
    return ""


def bancata(testo):
    """Stacca la coda "Bank 1 Sensor 2" e la rende in italiano."""
    m = re.search(r" Bank (\d) Unit (\d)$", testo)
    if m:
        return testo[: m.start()], f" (bancata {m[1]}, unità {m[2]})"
    m = re.search(r" Bank (\d)(?: Sensor (\d))?( or Single Sensor)?$", testo)
    if not m:
        return testo, ""
    return testo[: m.start()], (f" {m[2]}" if m[2] else "") + f" (bancata {m[1]}{' o sensore unico' if m[3] else ''})"


def unisci(c, coda):
    nome, controllo, _ = c.partition(", controllo")
    return nome + coda + controllo


def traduci(codice, testo):
    testo = " ".join(testo.split()).replace(" (Cam/Rotor/Injector)", "").replace("Circuit Circuit", "Circuit")
    testo = re.sub(r" /(?=\w)", "/", testo).replace("/performance", "/Performance")
    if codice in FRASI:
        return FRASI[codice] + bancata(testo)[1]
    for schema, italiano in SCHEMI:
        m = re.fullmatch(schema, testo)
        if m:
            return italiano.format(*m.groups()).replace("alla 8ª", "all'8ª").replace(" la 8ª", " l'8ª")
    if codice[0] == "U" and rete(testo):
        return rete(testo)
    base, coda = bancata(testo)
    m = re.fullmatch(r"(.+) Requested MIL Illumination", testo)
    if m:
        chi = con_articolo(m[1])
        return f"Accensione della spia motore richiesta {da(chi)}" if chi else ""
    m = re.fullmatch(r"Internal Control Module (.+) Performance", testo)
    if m:
        return f"Centralina, controllo interno {INTERNI[m[1]]}: funzionamento anomalo" if m[1] in INTERNI else ""
    m = re.fullmatch(r"Excessive Time [Tt]o Enter Closed Loop (.+) Control", testo)
    if m:
        anello = modello(ANELLI, m[1])
        return f"Tempo eccessivo per avviare la regolazione ad anello chiuso: {anello}" if anello else ""
    m = re.fullmatch(r"Closed Loop (.+) Control At Limit - (.+)", testo)
    if m:
        return f"Regolazione ad anello chiuso al limite: {ANELLI[m[1]]}, {LIMITI[m[2]]}" if m[1] in ANELLI and m[2] in LIMITI else ""
    m = re.fullmatch(r"(.+?)(?: Voltage)? Correlation", base)
    if m and coppia(m[1]):
        prima, _, dopo = coppia(m[1]).partition(":")
        return prima + coda + (":" if re.match(r" \w+ e \w+ non", dopo) else "") + dopo
    for schema, guasto in GUASTI:
        m = re.fullmatch(rf"(.+?){schema}", base)
        c = m and componente(m[1])
        if c:
            if guasto == "guasto intermittente" and ("Circuit" in base or c.startswith("Sensore ")):
                guasto = "segnale intermittente"
            if guasto == "funzionamento anomalo" and c.startswith(GRANDEZZE):
                guasto = "valore anomalo"
            return f"{unisci(c, coda)}: {guasto}"
    m = re.fullmatch(r"(.+?)(?: -)?( Too)? (Low|High)", base)
    c = m and componente(m[1])
    if c:
        # "Low" e "High" da soli: segnale elettrico per i sensori, valore vero per una grandezza misurata.
        verso = "basso" if m[3] == "Low" else "alto"
        if c.startswith(GRANDEZZE):
            return f"{unisci(c, coda)}: valore troppo {verso}"
        if not m[2] and ("Circuit" in base or c.startswith(ELETTRICI)):
            return f"{unisci(c, coda)}: segnale elettrico troppo {verso}"
    c = componente(base)
    if not c:
        return ""
    return f"{unisci(c, coda)}: " + ("guasto nel circuito" if "Circuit" in base else "valore anomalo" if c.startswith(GRANDEZZE) else "guasto")


def main(file):
    with open(file, encoding="utf-8") as f:
        righe = [r.rstrip("\n").split("\t") for r in f]
    mancanti = FRASI.keys() - {r[0] for r in righe}
    assert not mancanti, f"codici inventati: {mancanti}"
    for r in righe:
        r[1] = traduci(r[0], r[2])
        assert len(r) == 3 and len(r[0]) == 5 and r[2] and not re.search(r"[{}\t*]", r[1]), r
    italiano = {r[0]: r[1] for r in righe}
    # Il punto più delicato: "Low" di un sensore è il segnale, "Low" di una pressione è la pressione.
    assert italiano["P0522"] == "Sensore pressione olio motore: segnale elettrico troppo basso"
    assert italiano["P0868"] == "Pressione olio cambio: valore troppo basso"
    with open(file, "w", encoding="utf-8") as f:
        f.writelines("\t".join(r) + "\n" for r in righe)
    print(len(righe), "codici,", sum(bool(r[1]) for r in righe), "in italiano")


if __name__ == "__main__":
    main(sys.argv[1])

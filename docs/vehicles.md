# Which cars work, and how to find out

[Versione italiana](veicoli.md)

**So far Officina has been tried on one real car.** This page says which cars *should* work, based on the law and on what the app can do. It is not a list of tested cars. If you try it, [tell us how it went](#6-tell-us-if-your-car-works-or-not).

## 1. Short answer

The year is the model year in the US, and the year the car was first sold elsewhere. What counts is the market the car was built for, not where it is now.

| | Europe (EU and UK) | United States |
|---|---|---|
| **Probably yes** | Petrol or diesel, Euro 6: every new car from September 2015, some from 2014 | Petrol or diesel, 2008 to 2022 |
| **Maybe** | Petrol from 2001 and diesel from 2004, before Euro 6 | 2003 to 2007, and 2023 to 2026 |
| **No, or almost certainly no** | Petrol before 2001, diesel before 2004, any electric car | Before 2003, from 2027, any electric car |

A hybrid with a petrol or diesel engine follows the same rows, but we are less sure about plug-in hybrids. For other countries we have not checked the law: go to [section 3](#3-find-out-in-5-minutes).

You also need:

- an Android phone, version 8 or later. There is no iPhone version;
- an adapter with **classic Bluetooth**. Bluetooth LE only, Wi-Fi and USB adapters do not work.

### What the app can talk to

Cars use different "languages" on the diagnostic socket. Officina knows one: **CAN at 500 kb/s** (ISO 15765-4), with short (11-bit) or long (29-bit) addresses.

It does not know CAN at 250 kb/s, K-Line (ISO 9141-2 and KWP2000), J1850, or the private data of electric cars.

### What you will see

| Function | When it works |
|---|---|
| Engine faults, live data, inspection tests | On compatible cars. Each car decides which values it reports |
| Faults of ABS, airbag, power steering and more | Only Renault and Dacia with 11-bit addresses: chassis number starting with VF1 or UU1, or not reported on a car with the 1.5 dCi (K9K) engine. Some control units may not answer. New in 0.10, so far only tested with a simulated car |
| Fuel use, any fuel | If the car reports it (PID 5E) |
| Fuel use, petrol | Otherwise estimated from the air the engine takes in, if the car reports it (PID 10) |
| Fuel use, diesel | Otherwise only on Renault cars with the 1.5 dCi (K9K) engine and a chassis number that starts with VF1 or is not reported. Not on other diesels |
| Guided test for the Eco button | Only on cars with 11-bit addresses |

## 2. What the law says

**Having an OBD2 socket does not mean having CAN.** The law first required the diagnostics, and only years later a single language.

### European Union

Dates when diagnostics (called EOBD) became mandatory, for cars with a maximum mass up to 2,500 kg:

| Fuel | New models | Every new car |
|---|---|---|
| Petrol | 1 January 2000 | 1 January 2001 |
| Diesel, up to 6 seats | 1 January 2003 | 1 January 2004 |
| LPG or natural gas | 1 January 2003 | 1 January 2004 |

Heavier cars and vans came later, the last ones on 1 January 2007. Source: [Directive 70/220/EEC, consolidated text, Annex I, section 8](https://eur-lex.europa.eu/legal-content/EN/TXT/HTML/?uri=CELEX:01970L0220-20070101).

And CAN?

- The [1998 directive](https://eur-lex.europa.eu/legal-content/EN/TXT/HTML/?uri=CELEX:31998L0069) that introduced EOBD did not list it at all.
- Directive 2002/80/EC added it as **one of four** allowed languages. The others are ISO 9141-2, KWP2000 and J1850 ([consolidated text, Annex XI, Appendix 1, point 6.5.3.1](https://eur-lex.europa.eu/legal-content/EN/TXT/HTML/?uri=CELEX:01970L0220-20070101)).
- It became the **only** one for cars approved to **Euro 6** ([Regulation 692/2008, Annex XI, Appendix 1, point 2.5](https://eur-lex.europa.eu/legal-content/EN/TXT/HTML/?uri=CELEX:32008R0692)). For cars, Euro 6 applies from 1 September 2014 to new models and from 1 September 2015 to every new car ([Regulation 715/2007, Article 10](https://eur-lex.europa.eu/legal-content/EN/TXT/HTML/?uri=CELEX:32007R0715)).
- The later rule, Regulation 2017/1151, still asks for CAN only ([UK copy, Annex XI, point 2.8](https://www.legislation.gov.uk/eur/2017/1151/annex/XI)).

You will often read that CAN has been mandatory in Europe since 2008. We did not find that in the legal texts: 2008 is the US date.

### United States

- **1996**: OBD2 on every new petrol car and light truck. In California, diesels from 1997 ([California Air Resources Board](https://ww2.arb.ca.gov/resources/fact-sheets/board-diagnostic-ii-obd-ii-systems-fact-sheet)).
- **2003**: CAN is allowed for the first time. **2008**: CAN is required, at 500 kb/s ([California rule, point (g)(3.4)](https://ww2.arb.ca.gov/sites/default/files/barcu/regact/2021/obd2021/fro-obdii.pdf)). The federal rule also makes CAN the only choice from 2008, for vehicles under 8,500 pounds, about 3,850 kg ([40 CFR 86.1806-05](https://www.govinfo.gov/content/pkg/CFR-2012-title40-vol20/xml/CFR-2012-title40-vol20-sec86-1806-05.xml)).
- **2023 to 2026**: makers may switch to a newer way of asking for data, SAE J1979-2. **From 2027** they must ([same California rule, point (d)(9.2)](https://ww2.arb.ca.gov/sites/default/files/barcu/regact/2021/obd2021/fro-obdii.pdf)). Officina only knows the older one, so these cars may stay silent even though they use CAN.

### Electric cars

They have no exhaust to check. In the US they are getting a [separate standard, SAE J1979-3](https://automotive.softing.com/service/automotive-blog/obd-in-zero-emission-vehicles.html), which Officina does not know.

## 3. Find out in 5 minutes

### Step 1: the Euro class (Europe)

Look at your registration certificate. [Field V.9](https://eur-lex.europa.eu/legal-content/EN/TXT/HTML/?uri=CELEX:31999L0037) is the environmental category. If it says Euro 6, you are in the "probably yes" row. The field may be empty, or show only the number of a directive.

### Step 2: look at the socket

It is inside the car, usually under the steering wheel near the fuses, or under the ashtray near the handbrake. In the US it must be within 2 feet (61 cm) of the steering wheel, [with few exceptions](https://en.wikipedia.org/wiki/On-board_diagnostics#OBD-II_diagnostic_connector). If you can't find it, [this guide has photos for each model](https://www.klavkarr.com/location-plug-connector-obd.php).

Switch the ignition off and look with a torch. **Don't put anything metal inside**: contact 16 is connected to the battery.

With the wide side up, the 16 positions are numbered like this:

```
 \  1   2   3   4   5   6   7   8  /
  \ 9  10  11  12  13  14  15  16 /
```

Some positions are empty. See which ones have a metal contact ([list of contacts](https://www.klavkarr.com/obd-presentation.php)):

| Metal contacts | Language | Officina |
|---|---|---|
| 6 and 14, one above the other | CAN | Maybe yes |
| 7, sometimes also 15, but not 6 and 14 | K-Line | No |
| 2, sometimes also 10, but not 6 and 14 | J1850 | No |

**This method is good for a no, not for a yes.** Without contacts 6 and 14 there is no CAN on the socket. If they are there, you still don't know:

- whether they are used for diagnostics: some cars without CAN [use contacts 6 and 14 for something else](https://www.elmelectronics.com/wp-content/uploads/2016/07/ELM327DS.pdf) (page 88);
- whether the speed is 500 or 250 kb/s;
- whether the car uses the newer J1979-2.

### Step 3: look up your model

- [klavkarr](https://www.klavkarr.com/vehicle-list-compatible-obd2.php): choose make and model. The page lists versions tried by their customers, with the "Protocol". Look for **CAN 11bit 500kb** or **CAN 29bit 500kb**.
- [Gendan](https://www.gendan.co.uk/article_15.html): a shorter list, by make, for cars sold in the UK.

Both sites sell scanners. "Compatible" there means compatible with *their* scanner: only the protocol matters to us. Check that year and engine match yours.

### Step 4: try the app

1. Park, switch the engine off and plug in the adapter.
2. Switch the ignition on, without starting the engine.
3. Pair the adapter in the phone's Bluetooth settings. The PIN is usually 1234 or 0000.
4. Open Officina, choose the adapter and wait up to two minutes.

| What the app says | What it means |
|---|---|
| **Car connected**, or **Connected:** and the make | It works. Start the engine and check that revs and temperature make sense |
| **The car does not answer, switch the ignition on** | The adapter is fine, the car is silent. Check the ignition |
| **The car had been silent for two minutes, so I disconnected to spare the battery.** | With the ignition off, this is normal. If it was on, the car is probably not compatible, or the adapter is faulty |
| **I can't talk to the car's network. […] this car uses a network Officina does not know.** | If the ignition was on, the car probably uses K-Line, J1850 or CAN at another speed. Don't keep trying. A bad adapter can cause it too |
| **Could not connect. […]** | The problem is between phone and adapter. It says nothing about your car. Read the reason in brackets |
| … *The adapter does not answer* or *The adapter rejects the command…* | The adapter is broken, is a bad clone, or is not an ELM327 |
| … *The adapter restarted* | It lost power for a moment. It can happen when the engine starts. Reconnect |
| **No paired device. […]** | Pair the adapter in the phone settings first |
| **The engine had been off for ten minutes, so I disconnected to spare the battery.** | Normal |

These concern a single function. The car is compatible anyway:

| Where | What the app says | What it means |
|---|---|---|
| Faults | **Incomplete reading** | A control unit did not answer in full. Read again |
| Faults, Inspection | **Reading failed** | The answer did not arrive. Check the ignition and try again |
| Faults | **No answer** or **Won't say**, next to a control unit | It is not a fault. That control unit is missing on your car, or wants a Renault tool |
| Faults | **This adapter can't question the other control units. The engine can still be read.** | The limit is the adapter, not the car |
| Inspection | **Tests not reported** | The car does not say which tests it has finished |
| Trips | **This car does not report fuel use** | Fuel use can't be read or estimated |
| Data to show | Under **Eco button**, turned on, there is no **Let the app recognise it** | The car uses 29-bit addresses. The line is also hidden while you record a trip |
| Eco test | **Not possible**, **Not found** or **Found, but not usable** | The button can't be recognised. You can still mark Eco by hand |

## 4. Why there is no table by make

Because it would mislead you. The make is not enough: year, engine and market matter.

For example, klavkarr's customers found ISO 9141 on the 2001 and 2002 [Volkswagen Bora](https://www.klavkarr.com/compatible/volkswagen-borai-60000106), and CAN 11bit 500kb on the [Volkswagen Amarok](https://www.klavkarr.com/compatible/volkswagen-amarock-2h-60000101) from 2010 on. Same make, opposite answers.

We found no official public list of languages by model, only lists from shops. And only one car has been tried with Officina. When reports arrive, we can make a table of cars that were really tried.

## 5. Choosing the adapter

We have no list of tested adapters, so we don't recommend a model.

**Look for:** ELM327, with **classic Bluetooth**, also written as Bluetooth 2.0, 2.1 or 3.0, or "for Android". Classic and LE are [two different ways of communicating](https://www.carscanner.info/choosing-obdii-adapter/), despite the name. An adapter with both is fine. An adapter "for iPhone" is often LE only.

**Be careful with the price.** Officina is made for adapters of about 10 euros, but many cheap ones are bad. The author of another OBD app [advises against those under 10 dollars](https://www.carscanner.info/choosing-obdii-adapter/) (that page has paid links). Buy where returns are easy: from photos and descriptions it is [almost impossible to spot a fake](https://www.cnx-software.com/2022/08/27/beware-of-fake-elm327-obd-ii-bluetooth-adapters/).

### Signs of a bad clone

- **It says "v1.5".** Elm Electronics, which created the ELM327, [never made a version 1.5](https://en.wikipedia.org/wiki/ELM327). It may work anyway. And "v2.1" proves nothing either: on clones the version is [only text that anyone can write](https://www.carscanner.info/choosing-obdii-adapter/).
- **Officina says that the adapter rejects a command**, does not answer or restarts often.
- **Values disappear and come back**, or you often get "Incomplete reading".
- **It fails on a car that surely uses CAN.** This is the most useful test: try it on another car.

The Android app "ELM327 Identifier" checks which commands an adapter accepts. It helps, but it is not proof: [one user reports](https://forum.forscan.org/viewtopic.php?p=16201) a clone that passed it and was still rejected by another program.

### Unplug it when you are done

- **Anyone nearby could connect.** Many of these adapters have [no PIN, or a fixed 1234 or 0000](https://www.pentestpartners.com/security-blog/obdeleven-vulnerability/) that you can't change. It is a [known vulnerability](https://nvd.nist.gov/vuln/detail/CVE-2019-12797). In a [study of 77 wireless adapters](https://www.usenix.org/conference/usenixsecurity20/presentation/wen) sold in the US in 2019, about 85% did not check who was connecting.
- **It uses the battery even with the car off**, because contact 16 is always live. One project measured [about 50 mA](https://clarity-phev.github.io/Battery-Capacity-Read/ELM_Adapter_Specifics.pdf) on an adapter with sleep mode turned off: that is about 8 Ah a week. Yours may use more or less.

Officina disconnects by itself after two minutes of silence or ten minutes with the engine off. The adapter stays powered, though: only unplugging it switches it off.

## 6. Tell us if your car works or not

Open an issue in this repository. A "no" is as useful as a "yes".

**Please write:**

- make, model, year, engine and fuel, for example "1.6 petrol, 85 kW";
- the country where the car was first sold;
- the exact message from the app, and whether the ignition was on or the engine running;
- what works: Live, Faults, Inspection, fuel use, Eco test;
- which of contacts 2, 6, 7, 10, 14 and 15 are present, if you looked;
- the adapter: name, version it claims, approximate price, and whether it works on other cars;
- Officina version and Android version.

**Please don't share:**

- **the chassis number (VIN).** On its own it is only a number, but it [becomes personal data](https://curia.europa.eu/jcms/upload/docs/application/pdf/2023-11/cp230168en.pdf) for anyone who can trace the owner. If it is needed, the first three characters are enough;
- **the number plate**, or photos of the registration certificate;
- **photos where they can be read.** The chassis number is often visible through the windscreen too;
- **exported trips**, unless you are happy to make them public. They contain no position, but the file name has date and time, and inside there is your speed.

---

Sources opened on 27 December 2026. If you find a mistake, please report it with a link to the correct source.

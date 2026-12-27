<p align="center"><img src="docs/icon.svg" width="96" alt=""></p>

<h1 align="center">Officina</h1>

<p align="center"><b>Your car keeps a diary. Officina reads it to you.</b><br>
Faults in plain words, live gauges and the fuel each trip really used, with a cheap Bluetooth adapter.<br>
No ads, no account, no subscription, not even Internet access.</p>

<p align="center"><b>English</b> · <a href="README.it.md">Italiano</a></p>

<p align="center">
  <a href="https://github.com/Macchp3840/officina-obd/releases/latest"><b>Download the APK</b></a> ·
  <a href="docs/vehicles.md"><b>Does it work with my car?</b></a>
</p>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screens/en-dark.webp">
  <img src="docs/screens/en-light.webp" alt="Four screens: live gauges, faults with explanations, a trip with its fuel use, inspection checks">
</picture>

<p align="center"><sub>Real screens of the app, with data from a simulated car.</sub></p>

## What it does

| | |
|---|---|
| **Live** | Revs, speed and the data you choose: temperatures, battery, fuel flow, boost and more. Each one is explained: what it is and, where it helps, which values are normal. You only see what your car provides. |
| **Faults** | Engine and emissions: confirmed and pending, with an explanation and the engine data saved when the fault appeared. 9,341 codes in English, 8,271 of them also in Italian. On many Renault and Dacia cars it also asks ABS, airbag, power steering, lights, dashboard and climate control for their faults. |
| **Clear faults** | Turns the engine light off, only with the engine off and the car stopped, after telling you what you lose. It leaves ABS, airbag and other control units alone. |
| **Trips** | Litres used from A to B, l/100 km, share of the trip in Eco mode, charts. Exports to a spreadsheet file. |
| **Inspection** | Engine light, faults and the self-tests still to finish, explained one by one, before you go to the test centre. |
| **Eco button** | You mark it with a tap, or run a guided test that looks for the signal so the app can follow the button by itself. If you get it wrong, you can correct it after the trip. |

It speaks English and Italian, and follows the light or dark theme of the phone.

## Will it work with my car?

Officina speaks one of the "languages" used on the diagnostic socket: **CAN at 500 kb/s**.

| | Europe (EU and UK) | United States |
|---|---|---|
| **Probably yes** | Petrol or diesel, Euro 6: every new car from September 2015 | 2008 to 2022 |
| **Maybe** | Petrol from 2001, diesel from 2004 | 2003 to 2007, 2023 to 2026 |
| **No** | Older cars, electric cars | Before 2003, from 2027, electric cars |

These dates come from the law: so far the app has been tried on only one real car. **[How to find out in 5 minutes](docs/vehicles.md#3-find-out-in-5-minutes)** explains where the socket is, which contacts to look at, where to look up your model and what each message of the app means.

**You also need** an Android phone (version 8 or later) and an ELM327 adapter with **classic Bluetooth**. Bluetooth LE only, Wi-Fi and USB adapters do not work. There is no iPhone version. [How to choose one and spot a bad clone](docs/vehicles.md#5-choosing-the-adapter).

## Getting started

1. Download the APK from [Releases](https://github.com/Macchp3840/officina-obd/releases/latest) and open it on the phone. Android asks you to allow the installation: this is normal for apps from outside the Play Store.
2. Park. Plug the adapter into the diagnostic socket and switch the ignition on.
3. Pair the adapter in the phone's Bluetooth settings. The PIN is usually `1234` or `0000`.
4. Open Officina and choose the adapter.
5. **Unplug the adapter when you are done.** It uses the battery even with the car off, and many adapters accept anyone nearby.

Don't look at the phone while driving. Press "Record trip" before you leave: recording goes on with the screen off.

## Safety: what it says to your car

A car is not a toy, so the app has a short list of allowed commands and refuses to send anything else. This is everything that can reach the car. The only other commands start with `AT` and set up the adapter. You can check the list in [`Elm327.kt`](app/src/main/java/it/officina/Elm327.kt):

| Request | What it does | Changes the car? |
|---|---|---|
| `01` | Live values and the control unit's tests | No |
| `02` | Engine data saved with a fault | No |
| `03`, `07` | Confirmed and pending faults | No |
| `09 02` | Chassis number, used only to recognise the make. Never shown, never saved | No |
| `22 2809` | Fuel injected. Asked only on Renault diesels, and on diesels that don't report a chassis number | No |
| `22 2401` | Boost pressure. Asked on the same diesels | No |
| `19 02 AF` | Faults of ABS, airbag, power steering, lights, dashboard and climate control. Only on Renault and Dacia, or if the car doesn't report a chassis number but answers one of the two readings above. Only when you ask, with the car stopped and the engine off. One question each, without opening a diagnostic session | No |
| Listening | Eco test, and then the Eco button if the test finds it: hears what the control units already say to each other | No |
| **`04`** | **Clears faults** | **Yes**, only when you confirm |

- **It never writes settings**, never resets service intervals and never forces a DPF regeneration.
- **Clearing is guarded.** The app first reads revs and speed. If either is not zero, or can't be read, it does not clear.
- **Clearing does not repair.** If the fault is still there, it comes back. You also lose the saved engine data, and the control unit's tests start over.
- **One value is missing on purpose: engine load.** Its request is `01 04`. If a poor adapter lost the first byte, the car could receive `04` and clear the faults. No gauge is worth that, so the app can't ask for it.
- **It lets the car sleep.** It disconnects after 2 minutes of silence, or 10 minutes with the engine off.

An OBD app shows what the car reports. It does not replace a mechanic, and it can't tell whether brakes, tyres and steering are worn.

## How fuel use is calculated

In this order, depending on what your car offers:

1. **The car reports it** (`01 5E`): the app uses that value.
2. **Renault 1.5 dCi diesel (K9K), chassis number starting with VF1 or not reported:** fuel injected per stroke × revs.
3. **Petrol:** estimated from the air the engine takes in, if the car reports it.
4. **Other diesels:** no figure. An estimate from the air would be wrong, because a diesel runs with a variable excess of it.

The sums are tested, their accuracy on the road is not: nobody has compared them with a fuel pump yet. To compare Eco on and off, drive the same road in both ways. One motorway trip and one in town prove nothing.

## Privacy

- The app **has no Internet permission**, so it can't send anything to anyone.
- Trips are saved on the phone and left out of Google's backup. The app never sends them anywhere: you export them, if you want.
- It does not ask for your location, and does not record it.
- "Search the web", on codes without an explanation in your language, passes the fault code to your search app or browser.

## Build it yourself

You need JDK 17 and the Android SDK 36.

```sh
./gradlew testDebugUnitTest   # tests, with a simulated car and adapter
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

| File | Contents |
|---|---|
| `Elm327.kt` | Talks to the adapter, and holds the list of allowed commands |
| `Obd.kt` | Sensors, faults, clearing, inspection checks, fuel use |
| `Eco.kt` | Guided test for the Eco button |
| `ObdService.kt` | Connection, recording and automatic disconnection |
| `Trips.kt` | Trip files and litres used |
| `FakeCar.kt` (tests) | The simulated car, with its faults and bad behaviour. It is not in the app |

Kotlin and Jetpack Compose, no third-party libraries. Comments in the code are in Italian.

## Help out

The most useful thing is a report: **[did it work with your car?](https://github.com/Macchp3840/officina-obd/issues/new/choose)** A "no" helps as much as a "yes". Leave out chassis number and number plate.

## Credits and licence

Officina is free software under the [GNU GPL 3.0](LICENSE): use it, study it, change it, and if you distribute your version, keep it open. It comes with no warranty.

- Fault codes: [dtc-database](https://github.com/Wal33D/dtc-database) by Wal33D, MIT. The Italian translation was made for this project.
- Fuel and boost readings on the 1.5 dCi: [k9k_pids](https://github.com/MeganeClubUkraine/k9k_pids) by Megane Club Ukraine, MIT.
- Addresses of the other Renault and Dacia control units: [ddt4all](https://github.com/cedricp/ddt4all), GPL 3.0.
- Typeface: [B612](https://github.com/polarsys/b612), drawn for aircraft cockpit screens, SIL OFL 1.1.

The idea of looking for the Eco button among the car's own messages came from [CanZE](https://github.com/fesch/CanZE).

These licence texts are in the app too, under "About and licences". ELM327 is a trademark of Elm Electronics, Renault of Renault. This project has no connection with them.

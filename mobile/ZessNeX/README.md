# Zess NeX – aplicație Android + widget pentru alimentarea casei

Zess NeX este o aplicație companion Android cu două suprafețe de control sincronizate: un switch mare în aplicație și același switch ca widget pe ecranul principal Samsung. Ambele folosesc aceeași activitate privată de comandă, aceeași autentificare biometrică și aceeași verificare fizică a feedback-ului contactorului.

## Fluxul aplicației

1. La prima pornire apare pagina **Conectare la Blynk**.
2. Utilizatorul introduce serverul regional (de exemplu `https://fra1.blynk.cloud`) și **Device Auth Token** al ESP32. Acesta este tokenul dispozitivului din Blynk Console, nu parola contului Blynk.
3. Aplicația verifică tokenul prin Blynk Cloud HTTPS. Dacă ESP32 este offline, aplicația poate rămâne conectată în mod read-only; switch-ul este dezactivat până când feedback-ul fizic devine valid.
4. După conectare apare pagina principală **Alimentare generală a locuinței**, cu un singur switch ON/OFF. Configurarea și tokenul se păstrează local, tokenul fiind criptat cu AES-GCM și o cheie neexportabilă din Android Keystore.
5. Atingerea switch-ului din aplicație sau din widget lansează aceeași `PowerActionActivity`, care cere `BIOMETRIC_STRONG`, recitește starea fizică live, trimite o țintă explicită ON/OFF și așteaptă confirmarea contactorului.

## Date mobile și Wi-Fi

Aplicația folosește `HttpsURLConnection` către Blynk Cloud și rețeaua implicită aleasă de Android. Prin urmare, telefonul poate folosi **date mobile (4G/5G)** sau Wi-Fi; nu este necesară conectarea telefonului la routerul casei și nu este necesar port forwarding. Android schimbă rețeaua implicită, iar cererile HTTP noi sunt rutate prin rețeaua implicită curentă.

ESP32-ul din casă trebuie să rămână conectat la internet prin routerul casei (Wi-Fi/Ethernet, după placa folosită). Telefonul și ESP32-ul se întâlnesc prin Blynk Cloud. Datele mobile se referă la telefon, nu înlocuiesc conexiunea internet a ESP32-ului.

Pentru a vedea clar conexiunea activă, aplicația afișează `Conectat prin DATE MOBILE` sau `Conectat prin Wi-Fi` când Android raportează o rețea validată.

## Configurarea Blynk Console

Creează un Template și un Device pentru ESP32. Configurează patru Virtual Datastream-uri de tip Integer:

| Pin | Nume | Valori | Rol |
|---|---|---:|---|
| `V0` | `PowerCommand` | 0–1 | Comandă explicită OFF/ON |
| `V1` | `RelayOutput` | 0–1 | Starea ieșirii ESP32 |
| `V2` | `ContactorFeedback` | -1–1 | Starea reală din contactul auxiliar; -1 = feedback invalid |
| `V3` | `HeartbeatUtc` | Unix seconds | Timpul ultimei raportări ESP32 |

**Important:** nu activa opțiunea `Sync with latest server value` pentru `V0`. Firmware-ul nu apelează `Blynk.syncVirtual(V0)` sau `Blynk.syncAll()`: o comandă veche din cloud nu trebuie reaplicată automat după reset sau reconectare.

Găsește Device Auth Token în informațiile dispozitivului. Nu îl publica, nu îl trimite în chat și nu îl introduce în firmware-ul din arhivă. Completează-l numai în pagina de conectare Zess NeX. Verifică domeniul exact al regiunii în Blynk Console; `https://fra1.blynk.cloud` este doar un exemplu pentru regiunea Frankfurt. Alte regiuni pot folosi alt domeniu Blynk.

Documentația oficială: [Device HTTPS API](https://docs.blynk.io/en/blynk.cloud/device-https-api), [Get Datastream Value](https://docs.blynk.io/en/blynk.cloud/device-https-api/get-datastream-value), [Update Datastream Value](https://docs.blynk.io/en/blynk.cloud/device-https-api/update-datastream-value), [Is Device Connected](https://docs.blynk.io/en/blynk.cloud/device-https-api/is-device-connected).

## Instalarea widgetului pe Samsung

1. Compilează și instalează APK-ul Zess NeX.
2. Deschide aplicația o singură dată și conectează-te cu URL-ul regional și Device Auth Token.
3. Așteaptă ca aplicația să citească starea. Dacă ESP32 este offline sau feedback-ul nu este valid, switch-urile rămân dezactivate.
4. Pe launcher: ține apăsat pe ecranul principal → **Widgets** → **Zess NeX** → trage widgetul **Alimentare casă** pe ecran.
5. După configurare, poți comuta din pagina principală a aplicației sau direct din widget. Nu trebuie să deschizi aplicația Blynk.

## Build Android

Deschide `mobile/ZessNeX` în Android Studio cu JDK 17 și Android SDK Platform 36. Proiectul folosește Android Gradle Plugin 8.13.2, Kotlin 2.2.21 și Gradle 8.13 sau mai nou compatibil. Arhiva nu include Gradle Wrapper și acest mediu de lucru nu are Android SDK/Gradle instalate.

Din Android Studio: `Build > Build Bundle(s) / APK(s) > Build APK(s)`. Pentru o versiune instalabilă de test, folosește `debug`. APK-ul va fi `mobile/ZessNeX/app/build/outputs/apk/debug/app-debug.apk`; după instalare, numele afișat în Samsung Launcher este **Zess NeX**. Pentru distribuire, configurează o cheie proprie de semnare și construiește `release`; nu reutiliza chei de debug.

## Securitate

- Blynk Device Auth Token este criptat local cu AES-GCM; cheia este neexportabilă în Android Keystore.
- API-ul Blynk folosește HTTPS, validare TLS standard Android, fără trafic HTTP cleartext și fără urmărirea redirecturilor.
- Biometria puternică este cerută pentru fiecare comandă ON/OFF, indiferent dacă aceasta pornește din aplicație sau widget.
- Comenzile sunt stări-țintă explicite, nu toggle-uri stocate în cloud. Aplicația citește mai întâi starea fizică actuală.
- Comanda este blocată dacă ESP32 este offline, heartbeat-ul are peste 30 secunde, lipsește feedback-ul sau ieșirea releului nu corespunde contactorului.
- Un telefon rootat/compromis poate expune tokenul în memorie la momentul folosirii. Criptarea la repaus și biometria reduc riscul, dar nu pot garanta securitate absolută.

## Cerințe electrice obligatorii

- Nu conecta tensiunea de rețea la un GPIO ESP32.
- ESP32 trebuie să comande doar o interfață corespunzătoare a bobinei unui contactor dimensionat și instalat/verificat de electrician autorizat. Contactorul și protecțiile trebuie alese pentru instalația și sarcina reală.
- Feedback-ul trebuie preluat dintr-un contact auxiliar NO/NC al contactorului, printr-o interfață de joasă tensiune izolată, dimensionată corect.
- Alimentarea ESP32, routerului și circuitului de comandă trebuie să rămână disponibilă când alimentarea principală controlată este oprită. Altfel nu vei putea reporni instalația remote.
- Firmware-ul trebuie testat mai întâi pe o sarcină de laborator. Nu folosi aplicația ca sistem de protecție, oprire de urgență sau înlocuitor pentru protecțiile electrice certificate.

# Joburi CIEE pentru Android

Aplicație Android care verifică zilnic foaia Google Sheets, salvează local o copie de comparație și notifică atunci când apar oferte sau se schimbă detaliile unui job.

## Prima pornire

1. Instalează `app/build/outputs/apk/debug/app-debug.apk` pe telefon.
2. Permite notificările când aplicația le cere.
3. Apasă **Verifică acum**. Prima verificare salvează lista actuală ca reper; alertele încep la următoarea modificare.

Aplicația verifică aproximativ o dată la 24 de ore. Android poate amâna rularea pentru economisirea bateriei. Telefonul trebuie să aibă acces la internet, iar foaia trebuie să permită accesul oricui are linkul.

## Build local

Deschide directorul în Android Studio sau rulează `./gradlew assembleDebug`.

Foaia implicită este „Joburi CIEE DIRECTE Work and Travel 2027”. Linkul poate fi schimbat din aplicație.

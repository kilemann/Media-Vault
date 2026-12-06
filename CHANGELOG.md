# Endringslogg

Alle endringer i Media Vault. Versjonsnummer følger `MAJOR.MINOR.PATCH`.

## [0.1.0] – 2026-12-06

Første versjon.

### Nytt
- Galleri med alle bilder og videoer fra MediaStore: kamera, skjermbilder, skjermopptak og apper som lagrer i delt lager (WhatsApp, Messenger, Snapchat, Instagram, Telegram, Signal, Facebook, nedlastinger)
- Skjulte mapper (`.nomedia`) tas med når «Tilgang til alle filer» er gitt; vises med eget merke
- Filter på bilder/video, kilde og mappe; søk i navn/mappe/kilde; sortering nyeste/eldste/største/navn; månedsoverskrifter
- «Kilder»-fane med antall og størrelse per kilde og per mappe
- Visning med sveip, klype-zoom, dobbelttrykk-zoom, videoavspilling (Media3), detaljer og deling
- «Rydd»-fane: duplikatsøk (størrelse → 128 kB-hash → full SHA-256), største filer, gamle skjermbilder
- Sletting via systemets papirkurv (kan angres i 30 dager); filer i skjulte mapper slettes permanent etter bekreftelse
- Info-knapp øverst til venstre med versjon, statistikk og tilganger

### Batteri
- Ingen bakgrunnstjenester; endringer fanges bare mens appen er åpen (ContentObserver + MediaStore-generasjon)
- Miniatyrer fra systemets thumbnail-cache i stedet for full dekoding
- Full skanning etter skjulte mapper kun første gang eller på forespørsel
- Duplikatsøk kjøres kun når du trykker på knappen

# Endringslogg

Alle endringer i Media Vault. Versjonsnummer følger `MAJOR.MINOR.PATCH`.

## [0.16.0] – 2026-12-22

### Nytt
- «Nylig» i Filer: favoritter og sist åpnede filer (lokalt, nettverk og fra andre apper). Stjerne øverst i en åpen fil.
  Lista er bare henvisninger lagret i appen – filene røres ikke
- Åpne filer rett fra nettverksmappe: trykk på en fil i «Nettverk», så hentes en midlertidig lesekopi til appens
  private cache og åpnes. Fila på maskinen åpnes bare for lesing. Hold inne for å merke (som før)
- Papirkurv i Rydd: se det som er slettet de siste 30 dagene, gjenopprett eller slett for godt (via Androids egen dialog)

### Endret
- Åpen fil: «Åpne med annen app» og «Slett» er flyttet til ⋮-menyen for å gi plass til stjernen
- Filsikkerhetslista utvidet fra 18 til 24 steder: midlertidig nettverkskopi i appens cache (SmbPreview) og
  gjenoppretting/sletting for godt fra papirkurven (TrashRepo)

## [0.15.1] – 2026-12-17

### Nytt
- Filinfo (i) overalt:
  - Nettverk: for filer og mapper på PC/Linux – type, størrelse, opprettet/endret/sist åpnet, full sti,
    egenskaper (skrivebeskyttet, skjult, arkiv …). Mapper telles opp: antall filer, undermapper, samlet størrelse
    og typer. Bare lesing fra maskinen
  - Galleri: (i) i valglinja når bilder/videoer er merket
  - Rydd: (i) i valglinja
  - Bildevisning: (i) øverst viser nå samme fulle filinfo som i Filer (med kamerainfo)

## [0.15.0] – 2026-12-16

### Nytt
- «Åpne med Media Vault»: Media Vault vises i «Åpne med» når du trykker på filer i andre apper
  (Filer, Gmail, Drive …), og åpner dem i eget lesevindu med appens egne lesere
  - PDF, Word, Excel, PowerPoint, OpenDocument, tekst/kode, ZIP/7z/TAR, APK, lyd, bilder og video
  - Bare lesing: ingen slett-knapp eller utpakking, og originalen endres aldri
  - PDF, bilder, video og lyd leses direkte; andre typer kopieres midlertidig til appens private cache
    (forrige kopi ryddes bort neste gang)
- PDF: åpnes der du slapp sist, og trykk på sidetelleren for «Gå til side» (med første/siste)
- Google-snarveier (.gdoc, .gsheet, .gslides …): vises som Google-dokument med «Åpne i Google»
- Tester: trygge filnavn for kopier (ingen mapper/«../»), Google-typer og lenker

### Endret
- Filsikkerhetssjekken: 3 nye godkjente steder for den midlertidige kopien i appens private cache

## [0.14.1] – 2026-12-12

### Endret
- (i) er nå en egen side «Om Media Vault» i stedet for et langt vindu, ryddet i kort som Androids innstillinger:
  - Topp med logo, versjon og «Ny versjon tilgjengelig»
  - Oppdatering · Bibliotek (tall-ruter for bilder, videoer, totalt) · Tilganger (status + knapp når noe mangler)
  · Skjulte mapper (bryter og «Skann på nytt») · Nettverksmapper · Utseende · Hjelp (bruksanvisning, endringslogg)
- På nettbrett holdes innholdet til en lesbar bredde

## [0.14.0] – 2026-12-11

### Nytt
- Filer → «Nettverk»: bla i nettverksmappene på PC og Linux (mapper først, så filer med størrelse og dato)
- Kopier til telefon: merk filer (trykk) og mapper (hold inne), og trykk «Kopier til telefon»
  - Havner i Download/Media Vault; mapper kopieres med undermapper
  - Overskriver aldri: finnes navnet, får kopien «navn (2)» og mappen «Navn (2)»; fila lages slik at den feiler
    i stedet for å overskrive
  - Kopien får samme dato som originalen, og Android får beskjed slik at den vises i Galleri og Filer med en gang
  - Fremdrift og avbryt; avbrytes en fil, slettes bare den uferdige kopien
  - Filene på maskinen åpnes bare for lesing

### Endret
- Filsikkerhetssjekken: 6 nye godkjente steder for kopiering til telefonen (alle beskrevet i allowlist),
  og sjekken ser nå også etter createNewFile

## [0.13.1] – 2026-12-11

### Nytt
- Mapper: hold inne på en mappe for å merke den (flere mapper og filer kan merkes samtidig)
- Merkede mapper kan sendes til nettverksmappe med hele innholdet og undermappestrukturen
  - Toppmappa får ledig navn på maskinen («Ferie (2)» hvis «Ferie» finnes), så ingenting blandes eller overskrives
- Filinfo (i) for merkede mapper viser sammendrag av alle filene i dem

### Merk
- Deling og sletting gjelder fortsatt bare filer; knappene er grå når mapper er merket
- Tomme mapper sendes ikke (bare mapper som inneholder filer)
- Filsikkerhetssjekken: nytt godkjent sted for å lage mapper på nettverksmappa

## [0.13.0] – 2026-12-11

### Nytt
- Nettverksmapper: send filer fra telefonen til delte mapper på PC (Windows) og Linux (Samba), via SMB2/3
  - Legg til under (i) → Nettverksmapper: adresse, delingsnavn, brukernavn og passord, med «Test tilkobling».
    Lim gjerne inn \\192.168.1.20\Bilder – adressen deles opp selv
  - Passordet lagres kryptert med en nøkkel i Android Keystore
  - Sky-ikonet i valglinja i Galleri, Filer og Mapper: velg maskin, bla til mappe og «Send hit»
  - Fremdrift per fil og totalt, og mulighet for å avbryte
  - Overskriver aldri: finnes navnet, får fila «navn (2)», og fila opprettes slik at den feiler i stedet for å
    overskrive. Avbrytes en fil, fjernes bare den uferdige fila appen selv laget
  - Husker sist brukte maskin og mappe
- Biblioteker: smbj 0.15.0 (SMB) og Bouncy Castle (gir MD4, som NTLM-innlogging trenger og Android mangler)
- Tester for navngiving og stier på nettverksmappa

### Endret
- Valglinja i Filer og Mapper bruker ikoner (velg alle, del, send) så alt får plass
- Filsikkerhetssjekken dekker også skriving og sletting på nettverksmapper (2 nye godkjente steder)

## [0.12.1] – 2026-12-07

### Endret
- Filer: «Mapper» er nå første fane og åpnes som standard; «Oversikt» (alle filer i én liste) er nr. 2

## [0.12.0] – 2026-12-07

### Nytt
- Filinfo: merk filer med langt trykk og trykk (i) i valglinja (Filer og Mapper), eller (i) øverst i en åpen fil
  - Én fil: type, MIME-type, endelse, kategori, størrelse (også eksakt i byte), endret/opprettet/sist åpnet,
    lagringsvolum, mappe, full sti, om den går til papirkurven eller slettes permanent
  - Pluss det som finnes for typen: oppløsning og kamerainfo (bilder), lengde/oppløsning/bitrate (video),
    lengde/artist/album (lyd), antall sider (PDF), innhold (arkiv)
  - Flere filer: antall, total størrelse, antall mapper, eldste/nyeste og fordeling per type
  - Teksten kan markeres og kopieres
- Rydd: trykk på et bilde/video i Skjermbilder, Største og Duplikater for å se det i fullskjerm.
  Sveip mellom dem og trykk «Merk» øverst for å merke for sletting
- Rydd: merk direkte med sirkelen i hjørnet av ruta (eller langt trykk / avkrysning)

### Endret
- Valglinja i Filer og Mapper: X fjerner valg, (i) viser filinfo

## [0.11.1] – 2026-12-07

### Rettet
- Bygget for 0.11.0 feilet (to EXIF-konstanter finnes ikke i Androids egen ExifInterface). Samme innhold som 0.11.0

## [0.11.0] – 2026-12-07

### Nytt
- PDF (med Androids innebygde PDF-motor, Android 15 eller nyere):
  - Søk i hele dokumentet med uthevede treff og pil til neste/forrige
  - «Tekst på siden»: marker og kopier tekst, eller «Kopier alt»
  - Trykk på lenker i PDF-en for å åpne dem
  - Passordbeskyttede PDF-er kan åpnes (passordet lagres ikke)
- Kamerainfo (EXIF, Androids innebygde leser):
  - I bildedetaljene (i): kamera, objektiv, blender, lukkertid, ISO, brennvidde og blits
  - I Nerd: «Les kamerainfo» gir oversikt over kameraer, objektiver, brennvidde, blender og ISO
- Automatiske tester som kjører i hvert bygg: filtyper, kilder, versjonssammenligning,
  Word/Excel/PowerPoint/OpenDocument-leseren, arkivlisting, utpakking og beskyttelse mot «zip slip»

### Endret
- Filsikkerhetssjekken ser også etter EXIF-lagring og PDF-redigering (ingen av dem brukes)

## [0.10.0] – 2026-12-06

### Nytt
- Merk flere ved å dra: hold inne på et bilde og dra over de andre. Ruller automatisk mot topp/bunn,
  og drar du tilbake, får bildene sin gamle tilstand. Starter du på et merket bilde, fjernes merkingen i stedet
- Nettbrett og bred skjerm (fra 840 dp, også telefon liggende):
  - Menyen flyttes til en skinne på venstre side
  - Filer: lista til venstre og fila til høyre, side om side
  - Nerd: statistikkortene i flere kolonner
- Galleriet tilpasser antall bilder per rad til skjermbredden; rutenett-knappen bytter rutestørrelse
- Skjermbilder i Rydd tilpasser seg også skjermbredden

## [0.9.0] – 2026-12-06

### Nytt
- «Mapper» i Filer-fanen: bla i lagringen som i Windows Utforsker
  - Detaljliste med mapper øverst, navn, størrelse/antall elementer og dato
  - Sti-linje (brødsmuler) der hvert ledd kan trykkes, pil «opp ett nivå», tilbake-sveip går opp ett nivå
  - Velg lagringsvolum (intern lagring, SD-kort, USB) når det finnes flere
  - Sortering (navn, nyeste, største) og «Vis skjulte filer»
  - Åpne filer i appen, del med ett trykk, hold inne for å merke flere og dele/slette
- Mappevisningen bare leser. Sletting går gjennom samme bekreftelse og papirkurv som før;
  filer Android ikke kan legge i papirkurven krever egen «Slett permanent»-bekreftelse

### Endret
- Sletting av en blanding av kjente og ukjente filer: de kjente går til papirkurven, resten spør om permanent sletting

## [0.8.1] – 2026-12-06

### Rettet
- Filer-fanen: hvis Android nektet papirkurv, ble filen slettet permanent uten ny bekreftelse.
  Nå slettes ingenting før du har bekreftet en egen dialog «Slett permanent»

### Nytt
- Filsikkerhetssjekk i hvert bygg (tools/check-file-safety.sh): alle steder i koden som kan slette,
  endre eller skrive filer må stå på en godkjent liste med beskrivelse, ellers stopper bygget
- «Dine filer er trygge» i bruksanvisningen

### Endret
- Fjernet batteriteksten under knappene i (i) – den står i bruksanvisningen

## [0.8.0] – 2026-12-06

### Nytt
- «Bruksanvisning» og «Endringslogg» under (i), rett under «Se etter oppdateringer»
- Endringsloggen hentes fra CHANGELOG.md ved bygging, så den alltid stemmer med versjonen

## [0.7.1] – 2026-12-06

### Endret
- Logoen har ikke lenger regnbuefarger: bladene i blenderen er nå nyanser av blått mot gullringen
  (app-ikon, nedlastingsside og favicon)

## [0.7.0] – 2026-12-06

### Nytt
- Ny logo: hvelvdør i gull der låsen er en kamerablender med seks fargede blader
  (også som ensfarget temaikon og på nedlastingssiden)
- Fem skins, velges under (i) → Utseende:
  1. Mørk (som før)
  2. Lys
  3. OLED-svart (helt svart bakgrunn – sparer batteri på OLED-skjerm)
  4. Nordlys (mørkeblått med grønt og lilla)
  5. Regnbue (regnbue-gradient i topp- og bunnlinja, fargede månedsoverskrifter, ikoner og grafer)
- Valgt skin huskes; statuslinja får riktige ikonfarger i lyst skin
- Regnbue er statisk (ingen animasjon), så den bruker ikke mer batteri

## [0.6.0] – 2026-12-06

### Nytt
- Ny fane «Nerd» med statistikk:
  - Oversikt: antall og størrelse for bilder, videoer og filer, samlet videolengde, skjulte
  - Lagring: hvor mye bilder/video, filer, apper/system og ledig plass tar
  - Rekorder: eldste og nyeste, travleste dag, største bilde/video/fil, lengste video,
    vanligste og høyeste oppløsning, snittstørrelse per bilde
  - Formater for bilder, video og filer (antall og størrelse per filtype), filer per kategori
  - Per kilde, per år, per ukedag og per klokkeslett
- Statistikken regnes bare ut mens fanen er åpen

## [0.5.0] – 2026-12-06

### Nytt
- «Nedlastinger» først i Filer-fanen: alt i Download-mappa, også bilder og videoer, nyeste først
- Del-knapp på hver fil i lista, så det er ett trykk å sende videre (flervalg + Del finnes fortsatt)
- Bilder og videoer i Nedlastinger vises med miniatyr og åpnes med zoom/avspilling som i galleriet
- Tilbake går ut av Nedlastinger før den går til Galleri

## [0.4.0] – 2026-12-06

### Nytt
- Ny fane «Filer»: alle andre filer på telefonen (dokumenter, lyd, arkiver, APK og annet), med søk,
  kategorier med antall, sortering, flervalg, deling og sletting til papirkurv
- Filene åpnes inne i appen:
  - PDF: alle sider, klype-zoom og dobbelttrykk, sideteller
  - Lyd: avspilling med Media3 (pauser når appen legges bort)
  - Tekst/kode/CSV/JSON/SCL m.m.: med linjenummer (de første 2 MB)
  - Word (DOCX), PowerPoint (PPTX) og OpenDocument: teksten i dokumentet
  - Excel (XLSX): tabellvisning per ark (verdier, ikke formler)
  - ZIP, TAR, TAR.GZ og 7z: innholdsliste og «Pakk ut hit»
  - APK: navn, ikon, versjon og «Installer»
  - Andre typer: detaljer og «Åpne med annen app»
- «Åpne med annen app» finnes alltid i toppmenyen som reserve
- Krever «Tilgang til alle filer» (samme som for skjulte mapper)

### Begrensninger
- RAR og gamle Office-formater (.doc/.xls/.ppt) åpnes med annen app

## [0.3.0] – 2026-12-06

### Nytt
- «Se etter oppdateringer» i info-vinduet (i): henter siste versjon fra GitHub, viser hva som er nytt,
  og laster ned og installerer med ett trykk
- Stille sjekk høyst én gang i døgnet når appen åpnes; (i)-knappen får en prikk når ny versjon finnes
- Første gang må Android få lov til å installere apper fra Media Vault (knappen leder dit)
- Ber Android om oppdatering uten ekstra bekreftelse der det er tillatt; ellers vises vanlig bekreftelse

### Tillatelser
- INTERNET, REQUEST_INSTALL_PACKAGES, UPDATE_PACKAGES_WITHOUT_USER_ACTION (kun for oppdatering)

## [0.2.1] – 2026-12-06

### Rettet
- Tilbake-sveip/-knapp lukket appen fra Kilder, Rydd, søk og filtrert galleri. Nå går den ett steg tilbake om gangen:
  visning → valg → søk → filter (tilbake til Kilder hvis du kom derfra) → Galleri. Appen lukkes bare fra hovedvisningen
- I Rydd fjerner tilbake først valgene

## [0.2.0] – 2026-12-06

### Nytt
- Flervalg i galleriet: hold inne på et bilde for å starte, trykk for å merke flere
- I valgmodus: velg alle, del alle på én gang eller slett alle (papirkurv)
- Trykk på en månedsoverskrift i valgmodus for å merke/avmerke hele måneden
- Tilbake-knappen avslutter valgmodus
- «Del» også i Rydd-fanen

## [0.1.1] – 2026-12-06

### Nytt
- Nedlastingsside på https://kilemann.github.io/Media-Vault/ med navn, versjon og (i)-knapp
- Appen er lagt ut på samlesida (kilemann.github.io)
- Release har også `MediaVault.apk` med fast navn, slik at «siste versjon»-lenken alltid virker
- `package.json` med versjon; bygget stopper hvis den ikke stemmer med `build.gradle.kts`

Ingen endringer i selve appen.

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

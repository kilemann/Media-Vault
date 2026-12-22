package no.kilemann.mediavault.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Enkel bruksanvisning (samme mini-markdown som endringsloggen). */
val USER_GUIDE = """
## Galleri
- Alle bilder og videoer, nyeste først og gruppert per måned
- Trykk på et bilde for å åpne det. Sveip sideveis for neste, klyp eller dobbelttrykk for å zoome
- Filtrer på Bilder/Video, søk med forstørrelsesglasset, sorter med pila, og endre rutestørrelsen med rutenett-knappen (antall per rad følger skjermbredden)

## Merke flere
- Hold inne på et bilde for å starte valg, trykk for å merke flere
- Eller hold inne og dra over bildene for å merke mange på én gang. Dra mot toppen eller bunnen for å rulle
- Trykk på en månedsoverskrift for å merke hele måneden
- Øverst: velg alle, del eller slett. Slettede bilder går til papirkurven i 30 dager

## Kilder
- Bildene sortert etter hvor de kommer fra (Kamera, Skjermbilder, WhatsApp …) og etter mappe
- Trykk på en kilde for å se bare den i galleriet

## Filer
- Dokumenter, lyd, arkiver, APK og annet. Krever «Tilgang til alle filer»
- «Nedlastinger» viser alt i Download-mappa, også bilder og video
- Del-knappen på hver fil sender den videre med ett trykk
- Filinfo (i) finnes overalt der du kan merke: Galleri, Filer, Mapper, Nettverk og Rydd, og øverst i en åpen fil eller et åpent bilde
- Filinfo: hold inne på en fil for å merke den, og trykk (i) nederst. Viser type, størrelse, hvor den er lagret, datoer og mer (lengde, oppløsning, sider, kamerainfo). Flere filer gir et sammendrag. (i) finnes også øverst når en fil er åpen
- PDF (Android 15+): «Søk» med utheving og pil til neste/forrige treff, «Tekst på siden» for å markere og kopiere, trykk på lenker for å åpne dem, og passordbeskyttede PDF-er (passordet lagres ikke)
- Filene åpnes i appen: PDF, lyd, tekst, Word/PowerPoint (tekst), Excel (tabell), ZIP/7z/TAR (innhold og «Pakk ut hit») og APK
- «Åpne med annen app» og «Slett» ligger under ⋮ øverst i en åpen fil
- Filer åpner i «Mapper». «Oversikt» viser alle filer i én liste med kategorier og Nedlastinger

## Nylig og favoritter
- Filer → «Nylig»: favoritter øverst, så filene du har åpnet sist (også fra nettverket og fra andre apper)
- Trykk på stjernen øverst i en åpen fil, eller i lista, for å gjøre den til favoritt
- Hold inne på en fil i lista for å fjerne den derfra. «Tøm lista» fjerner alle. Selve filene røres aldri
- Lista lagres bare i appen. Filer som kom fra andre apper kan noen ganger ikke åpnes igjen senere – da åpner du dem fra appen de kom fra
- «Mapper»: bla i lagringen som i Utforsker. Mapper øverst, sti-linje med ledd du kan trykke på, pil opp og tilbake-sveip ett nivå om gangen
- I Mapper: sortering og «Vis skjulte filer» under sorteringsknappen. Hold inne på filer for å merke, dele eller slette

## Nettverksmapper (PC og Linux)
- Legg til under (i) → Nettverksmapper: adresse (f.eks. 192.168.1.20), delingsnavn, brukernavn og passord. «Test tilkobling» sjekker at alt stemmer
- Windows: kontoen på PC-en. Linux: Samba-brukeren. Passordet lagres kryptert på telefonen
- Send: merk filer i Galleri, Filer eller Mapper og trykk sky-ikonet. Velg maskin og mappe, og trykk «Send hit»
- Hele mapper: hold inne på en mappe i «Mapper» for å merke den (også flere, og sammen med filer). Sky-ikonet sender mappa med alle undermapper. Finnes mappenavnet på maskinen, lages «Navn (2)»
- Ingenting blir overskrevet: finnes navnet, får fila «navn (2)». Filene på telefonen endres ikke
- Hold appen åpen til sendingen er ferdig. Avbryter du, fjernes bare den uferdige fila
- Telefonen må være på samme nett som maskinen (vanligvis wifi hjemme)
- Åpne fra maskinen: Filer → «Nettverk». Trykk på en fil for å åpne den rett i Media Vault (PDF, bilder, Word …). Den hentes til en midlertidig kopi i appen, som ryddes bort neste gang
- Kopiere til telefonen: hold inne på filer eller mapper for å merke, trykk for å merke flere, og trykk «Kopier til telefon»
- Kopiene havner i Download/Media Vault og vises i Galleri og Filer. Finnes navnet, får kopien «navn (2)». Filene på maskinen endres ikke

## Åpne med Media Vault
- Trykk på en fil i en annen app (Filer, Gmail, Drive …) og velg Media Vault under «Åpne med»
- Virker for PDF, Word, Excel, PowerPoint, OpenDocument, tekst, arkiver, APK, lyd, bilder og video
- Bare lesing: ingen sletting eller utpakking derfra, og originalen endres aldri. Tilbake tar deg tilbake til appen du kom fra
- Vil du at PDF alltid skal åpnes i Media Vault: velg Media Vault og «Alltid» når Android spør
- Google-snarveier (.gdoc, .gsheet …): innholdet ligger i Drive – trykk «Åpne i Google»

## PDF
- Åpnes der du slapp sist
- Trykk på sidetelleren nederst for å gå til en side (eller første/siste)
- Søk, tekst på siden, lenker og passord: se knappene øverst (Android 15 eller nyere)

## Rydd
- Trykk på et bilde for å se det i fullskjerm. Sveip for neste, og trykk «Merk» øverst for å merke for sletting
- Merk direkte med sirkelen i hjørnet, avkrysningen eller langt trykk
- Duplikater: finner like filer. Den første i hver gruppe foreslås beholdt
- Største: de største filene først
- Skjermbilder: eldste først, med «Eldre enn 30 d»
- Papirkurv: det som er slettet de siste 30 dagene, med dager igjen på hver. Trykk for å merke, og velg «Gjenopprett» eller «Slett for godt». Android spør alltid før noe skjer

## Nerd
- Statistikk: antall, formater, lagring, rekorder og når du tar bilder
- «Les kamerainfo»: kameraer, objektiver, brennvidde, blender og ISO fra bildene. Kjøres bare når du trykker
- Kamerainfo for ett bilde: åpne bildet og trykk (i) øverst

## Nettbrett
- Menyen ligger på venstre side når skjermen er bred
- I Filer vises lista til venstre og fila til høyre. Krysset lukker fila
- Statistikken vises i flere kolonner

## Tilbake
- Tilbake-sveip går ett steg om gangen. Appen lukkes bare fra galleriet uten søk, filter eller valg

## Om Media Vault (i)
- Egen side med kort for Oppdatering, Bibliotek, Tilganger, Skjulte mapper, Nettverksmapper, Utseende og Hjelp

## Dine filer er trygge
- Appen leser bare, helt til du selv trykker på en knapp som endrer noe
- Slett: du bekrefter alltid først. Bilder og filer går til papirkurven (30 dager), og Android spør i tillegg med sin egen dialog
- Permanent sletting skjer bare etter en egen dialog som sier PERMANENT (skjulte mapper har ingen papirkurv)
- «Pakk ut hit» lager en ny mappe og rører ikke arkivet eller andre filer
- Ingenting slettes, flyttes, endres navn på eller lastes opp automatisk
- Hvert bygg sjekker koden: alle steder som kan skrive eller slette er på en godkjent liste, ellers stopper bygget

## Batteri
- Appen jobber bare når den er åpen. Ingen bakgrunnstjenester
""".trimIndent()

/** Viser enkel markdown: ## overskrift, ### underoverskrift, - punkt (innrykk = underpunkt). */
@Composable
fun MarkdownText(md: String) {
    Column {
        for (raw in md.lines()) {
            val line = raw.trimEnd()
            when {
                line.isBlank() -> {}
                line.startsWith("# ") -> {}
                line.startsWith("## ") -> Text(
                    line.removePrefix("## ").replace("[", "").replace("]", ""),
                    fontWeight = FontWeight.Bold, color = Gold, fontSize = 16.sp,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                )
                line.startsWith("### ") -> Text(
                    line.removePrefix("### "), fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
                line.trimStart().startsWith("- ") || line.trimStart().matches(Regex("""\d+\. .*""")) -> {
                    val indent = (line.length - line.trimStart().length) / 2
                    val t = line.trimStart()
                    val bullet = if (t.startsWith("- ")) "•" else t.substringBefore(' ')
                    Row(Modifier.padding(start = (indent * 14).dp, top = 2.dp)) {
                        Text(bullet, fontSize = 13.sp, modifier = Modifier.width(16.dp))
                        Text(t.substringAfter(' ').replace("`", ""), fontSize = 13.sp)
                    }
                }
                // Fortsettelse av forrige punkt (innrykket tekst uten «-»)
                raw.startsWith("  ") -> Text(
                    line.trim().replace("`", ""), fontSize = 13.sp,
                    modifier = Modifier.padding(start = 30.dp),
                )
                else -> Text(line.replace("`", ""), fontSize = 13.sp, color = Color.Gray)
            }
        }
    }
}

@Composable
fun DocDialog(title: String, markdown: String, onDismiss: () -> Unit) {
    val maxH = LocalConfiguration.current.screenHeightDp.dp * 0.65f
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = maxH).verticalScroll(rememberScrollState())) {
                MarkdownText(markdown)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Lukk") } },
    )
}

/** Endringsloggen som ble pakket inn i appen ved bygging. */
@Composable
fun rememberChangelog(): String {
    val context = LocalContext.current
    return remember {
        runCatching { context.assets.open("CHANGELOG.md").bufferedReader().use { it.readText() } }
            .getOrDefault("Endringsloggen mangler i denne versjonen.")
    }
}

HAG-bgjobb (HelseArbeidsGiver Bakgrunnsjobb)
================

Lar deg opprette jobber i database som polles og kjører i bakgrunnen.
Det er mulig å konfigurere rekjøring ved feil.

Koden er trukket ut fra hag-felles-backend-biblioteket (deprecated) og oppgradert til Ktor 3.

# Komme i gang

Kjøre tester lokalt: `./gradlew build`

For å ta i bruk, importer biblioteket (gradle):

````
implementation("no.nav.helsearbeidsgiver:hag-bakgrunnsjobb:$bakgrunnsjobbVersion")
````

Kopier flyway sql-scripts fra `src.test.resources.db.migrations` for å opprette databasetabeller

Lag en eller flere jobber som du ønsker å kjøre - disse må implementere BakgrunnsjobbProsesserer

Ved oppstart av applikasjon:

Instansier en BakgrunnsjobbService, registrer prosessor(er) og start:

```
val bgService = BakgrunnsjobbService(repository, metrikkRegistry = registry)
bgService.registrer(MinProcessor())
bgService.startAsync(retryOnFail = true)
```

## Metrikker

`metrikkRegistry` er påkrevd ved instansiering av BakgrunnsjobbService, slik at man må ta stilling til om appen skal ha metrikker for bakgrunnsjobber eller ikke:

- Send inn appens Micrometer-register (typisk `PrometheusMeterRegistry`, det samme som eksponeres på `/metrics`)
  for å få metrikker.
- Send inn `null` dersom appen ikke ønsker bakgrunnsjobbmetrikker.

### Oppgradere fra 1.x

Versjon 1.x registrerte tellerne i `CollectorRegistry.defaultRegistry` fra `io.prometheus:simpleclient`, og de ble
ikke eksponert i apper som bruker Micrometer. Fra 2.0.0 må registeret sendes inn som et parameter:

## Kjøre på flere podder (leader election)

Som standard kjører alle podder bakgrunnsjobber (`AlltidLeader`). Kjører appen på flere podder,
kan du sende inn en egen `LeaderConfig`, slik at bare leder-podden kjører jobber.
Opprettelse av jobber fungerer fortsatt fra alle podder:

```
val bgService = BakgrunnsjobbService(repository, registry, leaderConfig = MinNaisLeaderConfig)
```

Med Nais setter du `leaderElection: true` i nais.yaml og slår opp leder via `ELECTOR_GET_URL`
(se [Nais-dokumentasjonen](https://doc.nais.io/services/leader-election/)).

## Utsettelse

En prosesserer kan utsette en jobb ved å kaste `UtsettJobbException`. Jobben beholder da status og antall forsøk,
og kjøres igjen tidligst etter angitt utsettelse. Nyttig når en jobb må vente på at andre jobber blir ferdige:

```
override fun prosesser(jobb: Bakgrunnsjobb) {
    if (maaVente(jobb)) throw UtsettJobbException(5.minutes, "Venter på eldre jobb")
    ...
}
```

---

# Releasing

Bump version i build.gradle.kts og push til main
Gjør deretter release fra github-gui, versjon settes lik som versjon i build-fila.

# Henvendelser

Spørsmål knyttet til koden eller prosjektet kan stilles som [issues](https://github.com/navikt/hag-bakgrunnsjobb/issues/new) her på GitHub

## For NAV-ansatte

Interne henvendelser kan sendes via Slack i kanalen [#helse-arbeidsgiver](https://nav-it.slack.com/archives/CSMN6320N).

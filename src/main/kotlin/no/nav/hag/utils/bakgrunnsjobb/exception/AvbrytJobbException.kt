package no.nav.hag.utils.bakgrunnsjobb.exception

/**
 * Kastes fra [no.nav.hag.utils.bakgrunnsjobb.BakgrunnsjobbProsesserer.prosesser] for å avbryte en jobb umiddelbart.
 * Brukes for å håndtere situasjoner der det ikke gir mening å forsøke jobben flere ganger, og vi ikke ønsker støy.
 */
class AvbrytJobbException(
    message: String,
) : RuntimeException(message)

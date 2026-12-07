package no.nav.hag.utils.bakgrunnsjobb

/**
 * Kastes fra [BakgrunnsjobbProsesserer.prosesser] for å avbryte en jobb umiddelbart.
 * Brukes for å håndtere situasjoner der det ikke gir mening å forsøke jobben flere ganger, og vi ikke ønsker støy.
 */
class AvbrytJobbException(
    message: String,
) : RuntimeException(message)

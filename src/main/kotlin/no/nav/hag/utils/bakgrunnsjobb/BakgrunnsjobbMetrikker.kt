package no.nav.hag.utils.bakgrunnsjobb

import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.MeterRegistry

internal class BakgrunnsjobbMetrikker(
    private val registry: MeterRegistry?,
) {
    fun tellOk(jobbtype: String) = tell(Teller.OK, jobbtype)

    fun tellUtsatt(jobbtype: String) = tell(Teller.UTSATT, jobbtype)

    fun tellAvbrutt(jobbtype: String) = tell(Teller.AVBRUTT, jobbtype)

    fun tellFeilet(jobbtype: String) = tell(Teller.FEILET, jobbtype)

    fun tellStoppet(jobbtype: String) = tell(Teller.STOPPET, jobbtype)

    private fun tell(
        teller: Teller,
        jobbtype: String,
    ) {
        if (registry == null) return

        Counter
            .builder(teller.navn)
            .description(teller.beskrivelse)
            .tag("jobbtype", jobbtype)
            .register(registry)
            .increment()
    }

    private enum class Teller(
        val navn: String,
        val beskrivelse: String,
    ) {
        OK("helsearbeidsgiver_jobb_ok", "Teller jobber som har blitt utført OK"),
        UTSATT("helsearbeidsgiver_utsatt_jobb", "Teller jobber som har blitt utsatt uten at det regnes som et forsøk"),
        AVBRUTT("helsearbeidsgiver_avbrutt_jobb", "Teller jobber som har blitt avbrutt og ikke vil bli forsøkt igjen"),
        FEILET("helsearbeidsgiver_feilet_jobb", "Teller jobber som har midlertidig feilet, men vil bli forsøkt igjen"),
        STOPPET("helsearbeidsgiver_stoppet_jobb", "Teller jobber som har feilet permanent og må følges opp"),
    }
}

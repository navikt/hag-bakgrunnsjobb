package no.nav.hag.utils.bakgrunnsjobb

import io.micrometer.prometheusmetrics.PrometheusConfig
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class BakgrunnsjobbMetrikkerTest {
    @Test
    fun `eksporterer tellerne til Prometheus med jobbtype som label`() {
        val registry = PrometheusMeterRegistry(PrometheusConfig.DEFAULT)
        val metrikker = BakgrunnsjobbMetrikker(registry)

        metrikker.tellOk("TYPE")
        metrikker.tellUtsatt("TYPE")
        metrikker.tellAvbrutt("TYPE")
        metrikker.tellFeilet("TYPE")
        metrikker.tellStoppet("TYPE")

        assertThat(registry.scrape()).contains(
            """helsearbeidsgiver_jobb_ok_total{jobbtype="TYPE"} 1.0""",
            """helsearbeidsgiver_utsatt_jobb_total{jobbtype="TYPE"} 1.0""",
            """helsearbeidsgiver_avbrutt_jobb_total{jobbtype="TYPE"} 1.0""",
            """helsearbeidsgiver_feilet_jobb_total{jobbtype="TYPE"} 1.0""",
            """helsearbeidsgiver_stoppet_jobb_total{jobbtype="TYPE"} 1.0""",
        )
    }

    @Test
    fun `gjør ingenting uten register`() {
        BakgrunnsjobbMetrikker(null).tellOk("TYPE")
    }
}

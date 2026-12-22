package no.nav.hag.utils.bakgrunnsjobb

import io.micrometer.core.instrument.MeterRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonElement
import no.nav.hag.utils.bakgrunnsjobb.exception.AvbrytJobbException
import no.nav.hag.utils.bakgrunnsjobb.exception.UtsettJobbException
import java.time.LocalDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

class BakgrunnsjobbService(
    val bakgrunnsjobbRepository: BakgrunnsjobbRepository,
    metrikkRegistry: MeterRegistry?,
    interval: Duration = 30.seconds,
    coroutineScope: CoroutineScope = CoroutineScope(Dispatchers.IO),
    private val leaderConfig: LeaderConfig = AlltidLeader,
    private val vedEndeligFeil: () -> Unit = {},
) : RecurringJob(interval, coroutineScope) {
    val prossesserere = HashMap<String, BakgrunnsjobbProsesserer>()
    private val metrikker = BakgrunnsjobbMetrikker(metrikkRegistry)

    override fun doJob() {
        if (!leaderConfig.isElectedLeader()) {
            logger.debug("Pod er ikke leder - kjører ikke bakgrunnsjobber.")
            return
        }
        do {
            val wasEmpty =
                finnVentende()
                    .filtrerUtJobberUtenProsessor()
                    .onEach { prosesser(it.first, it.second) }
                    .isEmpty()
        } while (!wasEmpty)
    }

    fun registrer(prosesserer: BakgrunnsjobbProsesserer) {
        prossesserere[prosesserer.type] = prosesserer
    }

    inline fun <reified T : BakgrunnsjobbProsesserer> opprettJobb(
        kjoeretid: LocalDateTime = LocalDateTime.now(),
        forsoek: Int = 0,
        maksAntallForsoek: Int = 3,
        data: String,
    ) {
        val prosesserer =
            prossesserere.values.filterIsInstance<T>().firstOrNull()
                ?: throw IllegalArgumentException("Denne prosessereren er ukjent")

        bakgrunnsjobbRepository.save(
            Bakgrunnsjobb(
                type = prosesserer.type,
                kjoeretid = kjoeretid,
                forsoek = forsoek,
                maksAntallForsoek = maksAntallForsoek,
                data = data,
            ),
        )
    }

    inline fun <reified T : BakgrunnsjobbProsesserer> opprettJobbJson(
        kjoeretid: LocalDateTime = LocalDateTime.now(),
        forsoek: Int = 0,
        maksAntallForsoek: Int = 3,
        data: JsonElement,
    ) {
        val prosesserer =
            prossesserere.values.filterIsInstance<T>().firstOrNull()
                ?: throw IllegalArgumentException("Denne prosessereren er ukjent")

        bakgrunnsjobbRepository.save(
            Bakgrunnsjobb(
                type = prosesserer.type,
                kjoeretid = kjoeretid,
                forsoek = forsoek,
                maksAntallForsoek = maksAntallForsoek,
                dataJson = data,
            ),
        )
    }

    private fun prosesser(
        prossessorForType: BakgrunnsjobbProsesserer,
        jobb: Bakgrunnsjobb,
    ) {
        val nyBehandlet = LocalDateTime.now()
        val nyttForsoek = jobb.forsoek + 1

        val nesteKjoeretid = prossessorForType.nesteForsoek(nyttForsoek, LocalDateTime.now())

        var nyStatus = jobb.status
        var utsattJobb: Bakgrunnsjobb? = null

        try {
            prossessorForType.prosesser(jobb)
            nyStatus = Bakgrunnsjobb.Status.OK
            metrikker.tellOk(jobb.type)
        } catch (utsett: UtsettJobbException) {
            val nyKjoeretid = LocalDateTime.now().plus(utsett.utsettelse.toJavaDuration())
            logger.info("Jobb ${jobb.uuid} ble utsatt til $nyKjoeretid.")
            metrikker.tellUtsatt(jobb.type)
            utsattJobb = jobb.copy(kjoeretid = nyKjoeretid)
        } catch (_: AvbrytJobbException) {
            nyStatus = Bakgrunnsjobb.Status.AVBRUTT
            logger.info("Jobb ${jobb.uuid} ble avbrutt")
            metrikker.tellAvbrutt(jobb.type)
        } catch (_: Throwable) {
            // Ikke logg detaljer fra exception i åpne logger
            val responseBodyMessage = "Feil fra ekstern tjeneste"

            nyStatus = if (nyttForsoek >= jobb.maksAntallForsoek) Bakgrunnsjobb.Status.STOPPET else Bakgrunnsjobb.Status.FEILET

            if (nyStatus == Bakgrunnsjobb.Status.STOPPET) {
                logger.error(
                    "Jobb ${jobb.uuid} feilet permanent og ble stoppet fra å kjøre igjen. $responseBodyMessage",
                )
                metrikker.tellStoppet(jobb.type)
                vedEndeligFeil()
                tryStopAction(prossessorForType, jobb)
            } else {
                logger.error("Jobb ${jobb.uuid} feilet, forsøker igjen $nesteKjoeretid. $responseBodyMessage")
                metrikker.tellFeilet(jobb.type)
            }
        } finally {
            val oppdatertJobb =
                utsattJobb ?: jobb.copy(
                    behandlet = nyBehandlet,
                    status = nyStatus,
                    kjoeretid = nesteKjoeretid,
                    forsoek = nyttForsoek,
                )

            bakgrunnsjobbRepository.update(oppdatertJobb)
        }
    }

    private fun finnVentende(): List<Bakgrunnsjobb> =
        bakgrunnsjobbRepository.findByKjoeretidBeforeAndStatusIn(
            LocalDateTime.now(),
            setOf(Bakgrunnsjobb.Status.OPPRETTET, Bakgrunnsjobb.Status.FEILET),
        )

    private fun List<Bakgrunnsjobb>.filtrerUtJobberUtenProsessor(): List<Pair<BakgrunnsjobbProsesserer, Bakgrunnsjobb>> {
        val jobberMedProsessor = mapNotNull { prossesserere[it.type]?.to(it) }

        if (size == jobberMedProsessor.size) {
            logger.debug("Fant $size bakgrunnsjobber å kjøre.")
        } else {
            logger.error(
                "Fant ${jobberMedProsessor.size} bakgrunnsjobber å kjøre. ${size - jobberMedProsessor.size} kunne ikke kjøres pga. manglende prosesserer.",
            )
        }

        return jobberMedProsessor
    }

    private fun tryStopAction(
        prossessorForType: BakgrunnsjobbProsesserer,
        jobb: Bakgrunnsjobb,
    ) {
        try {
            prossessorForType.stoppet(jobb)
            logger.error("Jobben ${jobb.uuid} kjørte sin opprydningsjobb!")
        } catch (_: Throwable) {
            logger.error("Jobben ${jobb.uuid} feilet i sin opprydningsjobb!")
        }
    }
}

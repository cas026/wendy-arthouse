package nl.wendyarthouse.wa_backend

import nl.wendyarthouse.wa_backend.model.OrderStatus
import nl.wendyarthouse.wa_backend.support.IntegrationTestBase
import org.junit.jupiter.api.RepeatedTest
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals

/** Wat gebeurt er als twee (of meer) klanten tegelijk het laatste stuk betalen? */
class LastItemRaceTests : IntegrationTestBase() {

    private fun <T> inParallel(count: Int, task: (Int) -> T): List<T> {
        val pool = Executors.newFixedThreadPool(count)
        val ready = CountDownLatch(count)
        val go = CountDownLatch(1)
        try {
            val futures = (0 until count).map { i ->
                pool.submit<T> {
                    ready.countDown()
                    go.await()
                    task(i)
                }
            }
            ready.await(10, TimeUnit.SECONDS)
            go.countDown()
            return futures.map { it.get(60, TimeUnit.SECONDS) }
        } finally {
            pool.shutdownNow()
        }
    }

    @RepeatedTest(5)
    fun `twee klanten betalen het laatste stuk - één krijgt het, de ander wordt terugbetaald`() {
        val kaart = product(stock = 1)
        val pis = listOf(pendingOrder(kaart to 1), pendingOrder(kaart to 1))

        inParallel(2) { paymentSucceeded(pis[it]) }

        val statuses = pis.map { orderOf(it).status }
        assertEquals(0, stockOf(kaart), "voorraad mag nooit negatief worden")
        assertEquals(1, statuses.count { it == OrderStatus.PAID }, "precies één winnaar: $statuses")
        assertEquals(1, statuses.count { it == OrderStatus.CANCELLED }, "precies één verliezer: $statuses")
        val loser = pis[statuses.indexOf(OrderStatus.CANCELLED)]
        assertEquals(listOf(loser), gateway.refunds.toList(), "alleen de verliezer krijgt zijn geld terug")
    }

    @Test
    fun `acht klanten, drie stuks - precies drie bestellingen slagen`() {
        val kaart = product(stock = 3)
        val pis = (1..8).map { pendingOrder(kaart to 1) }

        inParallel(8) { paymentSucceeded(pis[it]) }

        val statuses = pis.map { orderOf(it).status }
        assertEquals(0, stockOf(kaart))
        assertEquals(3, statuses.count { it == OrderStatus.PAID })
        assertEquals(5, statuses.count { it == OrderStatus.CANCELLED })
        assertEquals(5, gateway.refunds.size)
        assertEquals(5, gateway.refunds.toSet().size, "niemand wordt twee keer terugbetaald")
    }

    @Test
    fun `hetzelfde event tegelijk vijf keer geleverd verlaagt de voorraad één keer`() {
        val kaart = product(stock = 5)
        val pi = pendingOrder(kaart to 2)
        val payload = eventJson("payment_intent.succeeded", pi, amountCentsOf(pi), eventId = "evt_gelijktijdig")
        val signature = signed(payload)

        inParallel(5) { sendWebhook(payload, signature) }

        assertEquals(3, stockOf(kaart))
        assertEquals(OrderStatus.PAID, orderOf(pi).status)
        assertEquals(1, orderRepository.count())
    }

    @Test
    fun `winkelwagens met overlappende producten in omgekeerde volgorde geven geen deadlock`() {
        val a = product(stock = 10, name = "A")
        val b = product(stock = 10, name = "B")
        val pis = listOf(pendingOrder(a to 1, b to 1), pendingOrder(b to 1, a to 1))

        inParallel(2) { paymentSucceeded(pis[it]) }

        assertEquals(listOf(OrderStatus.PAID, OrderStatus.PAID), pis.map { orderOf(it).status })
        assertEquals(8, stockOf(a))
        assertEquals(8, stockOf(b))
    }
}

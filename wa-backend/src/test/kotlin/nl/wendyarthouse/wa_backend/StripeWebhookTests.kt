package nl.wendyarthouse.wa_backend

import nl.wendyarthouse.wa_backend.model.OrderStatus
import nl.wendyarthouse.wa_backend.support.IntegrationTestBase
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers
import nl.wendyarthouse.wa_backend.model.Order
import org.mockito.Mockito.never
import org.mockito.Mockito.times
import org.mockito.Mockito.verify
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("UNCHECKED_CAST")
private fun anyOrder(): Order =
    ArgumentMatchers.any(Order::class.java) ?: Order(
        customerName = "", customerEmail = "", shippingAddress = "", totalAmount = java.math.BigDecimal.ZERO,
    )

class StripeWebhookTests : IntegrationTestBase() {

    // ─── Handtekening ───────────────────────────────────────────────────────

    @Test
    fun `webhook zonder handtekening wordt geweigerd`() {
        val pi = pendingOrder(product(stock = 3) to 1)

        sendWebhook(eventJson("payment_intent.succeeded", pi, amountCentsOf(pi)), signature = null)
            .andExpect(status().isBadRequest)

        assertEquals(OrderStatus.PENDING_PAYMENT, orderOf(pi).status)
    }

    @Test
    fun `webhook met een verkeerde handtekening wordt geweigerd`() {
        val kaart = product(stock = 3)
        val pi = pendingOrder(kaart to 1)
        val payload = eventJson("payment_intent.succeeded", pi, amountCentsOf(pi))

        sendWebhook(payload, signature = signed(payload, secret = "whsec_aanvaller")).andExpect(status().isBadRequest)

        assertEquals(OrderStatus.PENDING_PAYMENT, orderOf(pi).status)
        assertEquals(3, stockOf(kaart))
    }

    @Test
    fun `webhook met aangepaste inhoud na het ondertekenen wordt geweigerd`() {
        val pi = pendingOrder(product(stock = 3) to 1)
        val original = eventJson("payment_intent.succeeded", pi, amountCentsOf(pi))
        val signature = signed(original)

        sendWebhook(original.replace("evt_", "evt_x"), signature).andExpect(status().isBadRequest)
    }

    @Test
    fun `webhook met een oude timestamp wordt geweigerd (replay)`() {
        val pi = pendingOrder(product(stock = 3) to 1)
        val payload = eventJson("payment_intent.succeeded", pi, amountCentsOf(pi))
        val tenMinutesAgo = System.currentTimeMillis() / 1000 - 600

        sendWebhook(payload, signed(payload, timestamp = tenMinutesAgo)).andExpect(status().isBadRequest)

        assertEquals(OrderStatus.PENDING_PAYMENT, orderOf(pi).status)
    }

    // ─── Geslaagde betaling ─────────────────────────────────────────────────

    @Test
    fun `geslaagde betaling zet de order op PAID en verlaagt de voorraad`() {
        val kaart = product(stock = 5)
        val pi = pendingOrder(kaart to 2)

        paymentSucceeded(pi).andExpect(status().isOk)

        assertEquals(OrderStatus.PAID, orderOf(pi).status)
        assertEquals(3, stockOf(kaart))
        verify(emailService, times(1)).sendOrderConfirmation(anyOrder())
    }

    @Test
    fun `hetzelfde event twee keer ontvangen verlaagt de voorraad maar één keer`() {
        val kaart = product(stock = 5)
        val pi = pendingOrder(kaart to 2)
        val payload = eventJson("payment_intent.succeeded", pi, amountCentsOf(pi), eventId = "evt_vast")

        sendWebhook(payload).andExpect(status().isOk)
        sendWebhook(payload).andExpect(status().isOk)

        assertEquals(3, stockOf(kaart))
        assertEquals(1, orderRepository.count())
        verify(emailService, times(1)).sendOrderConfirmation(anyOrder())
    }

    @Test
    fun `twee verschillende events voor dezelfde betaling verlagen de voorraad maar één keer`() {
        val kaart = product(stock = 5)
        val pi = pendingOrder(kaart to 2)

        paymentSucceeded(pi, eventId = "evt_a").andExpect(status().isOk)
        paymentSucceeded(pi, eventId = "evt_b").andExpect(status().isOk)

        assertEquals(3, stockOf(kaart))
    }

    @Test
    fun `een event voor een order die al verzonden is verandert niets meer`() {
        val kaart = product(stock = 5)
        val pi = pendingOrder(kaart to 1)
        paymentSucceeded(pi).andExpect(status().isOk)
        orderOf(pi).also { it.status = OrderStatus.SHIPPED; orderRepository.save(it) }

        paymentSucceeded(pi).andExpect(status().isOk)

        assertEquals(OrderStatus.SHIPPED, orderOf(pi).status)
        assertEquals(4, stockOf(kaart))
    }

    @Test
    fun `event voor een onbekende betaling wordt genegeerd met 200`() {
        paymentSucceeded("pi_onbekend", amountCents = 1000).andExpect(status().isOk)

        assertEquals(0, orderRepository.count())
        verify(emailService, never()).sendOrderConfirmation(anyOrder())
    }

    @Test
    fun `onbekend eventtype wordt genegeerd met 200`() {
        val pi = pendingOrder(product(stock = 3) to 1)

        sendWebhook(eventJson("charge.refunded", pi, 1000)).andExpect(status().isOk)

        assertEquals(OrderStatus.PENDING_PAYMENT, orderOf(pi).status)
    }

    // ─── Betaling die we niet kunnen leveren ────────────────────────────────

    @Test
    fun `bedrag dat niet klopt met de order leidt tot annulering en terugbetaling`() {
        val kaart = product(stock = 5)
        val pi = pendingOrder(kaart to 2)

        paymentSucceeded(pi, amountCents = 100).andExpect(status().isOk)

        assertEquals(OrderStatus.CANCELLED, orderOf(pi).status)
        assertEquals(5, stockOf(kaart))
        assertEquals(listOf(pi), gateway.refunds.toList())
    }

    @Test
    fun `betaling zonder klantgegevens wordt geannuleerd en terugbetaald`() {
        val kaart = product(stock = 5)
        val pi = pendingOrder(kaart to 1, withCustomer = false)

        paymentSucceeded(pi).andExpect(status().isOk)

        assertEquals(OrderStatus.CANCELLED, orderOf(pi).status)
        assertEquals(5, stockOf(kaart))
        assertEquals(listOf(pi), gateway.refunds.toList())
    }

    @Test
    fun `uitverkocht tussen bestellen en betalen - annuleren, terugbetalen en klant mailen`() {
        val kaart = product(stock = 1)
        val pi = pendingOrder(kaart to 1)
        productRepository.save(kaart.copy(stock = 0)) // iemand anders was sneller

        paymentSucceeded(pi).andExpect(status().isOk)

        val order = orderOf(pi)
        assertEquals(OrderStatus.CANCELLED, order.status)
        assertEquals(0, stockOf(kaart))
        assertEquals(listOf(pi), gateway.refunds.toList())
        assertEquals(false, order.refundPending)
        verify(emailService, times(1)).sendOrderCancelled(anyOrder())
        verify(emailService, never()).sendOrderConfirmation(anyOrder())
    }

    @Test
    fun `bij een order met meerdere regels wordt niets verlaagd als één regel tekortschiet`() {
        val genoeg = product(stock = 10, name = "Genoeg")
        val tekort = product(stock = 1, name = "Tekort")
        val pi = pendingOrder(genoeg to 2, tekort to 1)
        productRepository.save(tekort.copy(stock = 0))

        paymentSucceeded(pi).andExpect(status().isOk)

        assertEquals(10, stockOf(genoeg), "voorraad van de eerste regel moet teruggedraaid zijn")
        assertEquals(OrderStatus.CANCELLED, orderOf(pi).status)
    }

    @Test
    fun `mislukte terugbetaling blijft zichtbaar en wordt bij de volgende webhook-levering opnieuw geprobeerd`() {
        val kaart = product(stock = 1)
        val pi = pendingOrder(kaart to 1)
        productRepository.save(kaart.copy(stock = 0))
        gateway.failRefunds = true

        paymentSucceeded(pi, eventId = "evt_1")

        assertEquals(OrderStatus.CANCELLED, orderOf(pi).status)
        assertTrue(orderOf(pi).refundPending)
        assertTrue(gateway.refunds.isEmpty())

        gateway.failRefunds = false
        paymentSucceeded(pi, eventId = "evt_2").andExpect(status().isOk)

        assertEquals(listOf(pi), gateway.refunds.toList())
        assertEquals(false, orderOf(pi).refundPending)
    }

    @Test
    fun `een mislukte terugbetaling geeft een 5xx zodat Stripe het event opnieuw aanbiedt`() {
        val kaart = product(stock = 1)
        val pi = pendingOrder(kaart to 1)
        productRepository.save(kaart.copy(stock = 0))
        gateway.failRefunds = true

        paymentSucceeded(pi).andExpect(status().is5xxServerError)
    }

    // ─── Geannuleerd / mislukt ──────────────────────────────────────────────

    @Test
    fun `geannuleerde betaling annuleert de order zonder voorraad of terugbetaling`() {
        val kaart = product(stock = 5)
        val pi = pendingOrder(kaart to 2)

        sendWebhook(eventJson("payment_intent.canceled", pi, amountCentsOf(pi))).andExpect(status().isOk)

        assertEquals(OrderStatus.CANCELLED, orderOf(pi).status)
        assertEquals(5, stockOf(kaart))
        assertTrue(gateway.refunds.isEmpty())
    }

    @Test
    fun `mislukte poging laat de order openstaan, want de klant mag opnieuw proberen`() {
        val pi = pendingOrder(product(stock = 5) to 1)

        sendWebhook(eventJson("payment_intent.payment_failed", pi, amountCentsOf(pi))).andExpect(status().isOk)

        assertEquals(OrderStatus.PENDING_PAYMENT, orderOf(pi).status)
    }
}

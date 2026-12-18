package nl.wendyarthouse.wa_backend

import nl.wendyarthouse.wa_backend.model.OrderStatus
import nl.wendyarthouse.wa_backend.model.Order
import nl.wendyarthouse.wa_backend.support.IntegrationTestBase
import org.junit.jupiter.api.Test
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

class OrderCheckoutTests : IntegrationTestBase() {

    @Test
    fun `start checkout maakt een PENDING-order en laat de voorraad ongemoeid`() {
        val kaart = product(stock = 5, price = "20.00")

        startCheckout(kaart to 2)
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.clientSecret").exists())
            .andExpect(jsonPath("$.paymentIntentId").exists())

        val order = orderRepository.findAll().single()
        assertEquals(OrderStatus.PENDING_PAYMENT, order.status)
        assertNotNull(order.stripePaymentIntentId)
        assertEquals(5, stockOf(kaart))
    }

    @Test
    fun `totaalbedrag komt uit de database, inclusief verzendkosten`() {
        val kaart = product(stock = 5, price = "20.00")

        startCheckout(kaart to 2).andExpect(status().isOk)

        // 2 x 20,00 = 40,00 + 4,95 verzending
        assertEquals(BigDecimal("44.95"), orderRepository.findAll().single().totalAmount)
    }

    @Test
    fun `dubbele productregels worden samengevoegd`() {
        val kaart = product(stock = 10)

        mockMvc.perform(
            post("/api/orders/payment-intent").contentType(MediaType.APPLICATION_JSON)
                .content(cartJson(kaart.id to 2, kaart.id to 3)),
        ).andExpect(status().isOk)

        transactionTemplate.executeWithoutResult {
            val items = orderRepository.findAll().single().items
            assertEquals(1, items.size)
            assertEquals(5, items.single().quantity)
            assertEquals(kaart.id, items.single().productId)
        }
    }

    @Test
    fun `samengevoegd aantal boven de voorraad wordt geweigerd`() {
        val kaart = product(stock = 4)

        mockMvc.perform(
            post("/api/orders/payment-intent").contentType(MediaType.APPLICATION_JSON)
                .content(cartJson(kaart.id to 2, kaart.id to 3)),
        ).andExpect(status().isConflict)

        assertEquals(0, orderRepository.count())
    }

    @Test
    fun `meer dan er op voorraad is wordt geweigerd met 409 en er komt geen order`() {
        val kaart = product(stock = 2)

        startCheckout(kaart to 3).andExpect(status().isConflict)

        assertEquals(0, orderRepository.count())
    }

    @Test
    fun `uitverkocht product wordt geweigerd`() {
        val kaart = product(stock = 0)

        startCheckout(kaart to 1).andExpect(status().isConflict)
    }

    @Test
    fun `onbekend product geeft 404`() {
        mockMvc.perform(
            post("/api/orders/payment-intent").contentType(MediaType.APPLICATION_JSON).content(cartJson(999_999L to 1)),
        ).andExpect(status().isNotFound)
    }

    @Test
    fun `ongeldige aantallen en een lege winkelwagen geven 400`() {
        val kaart = product(stock = 500)
        for (body in listOf(cartJson(kaart.id to 0), cartJson(kaart.id to -1), cartJson(kaart.id to 101), """{"items":[]}""")) {
            mockMvc.perform(post("/api/orders/payment-intent").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest)
        }
        assertEquals(0, orderRepository.count())
    }

    @Test
    fun `samengevoegd aantal boven 100 geeft 400`() {
        val kaart = product(stock = 500)

        mockMvc.perform(
            post("/api/orders/payment-intent").contentType(MediaType.APPLICATION_JSON)
                .content(cartJson(kaart.id to 60, kaart.id to 60)),
        ).andExpect(status().isBadRequest)
    }

    @Test
    fun `klantgegevens worden op de PENDING-order bewaard`() {
        val pi = pendingOrder(product(stock = 3) to 1, withCustomer = false)

        mockMvc.perform(put("/api/orders/payment-intent/$pi/customer").contentType(MediaType.APPLICATION_JSON).content(customerJson()))
            .andExpect(status().isOk)

        val order = orderOf(pi)
        assertEquals("Anna", order.customerName)
        assertEquals("anna@example.com", order.customerEmail)
    }

    @Test
    fun `ongeldig e-mailadres wordt geweigerd`() {
        val pi = pendingOrder(product(stock = 3) to 1, withCustomer = false)

        mockMvc.perform(put("/api/orders/payment-intent/$pi/customer").contentType(MediaType.APPLICATION_JSON).content(customerJson("geen-email")))
            .andExpect(status().isBadRequest)
    }

    @Test
    fun `klantgegevens van een onbekende betaling geven 404`() {
        mockMvc.perform(put("/api/orders/payment-intent/pi_bestaat_niet/customer").contentType(MediaType.APPLICATION_JSON).content(customerJson()))
            .andExpect(status().isNotFound)
    }

    @Test
    fun `klantgegevens van een al betaalde order kunnen niet meer wijzigen`() {
        val pi = pendingOrder(product(stock = 3) to 1)
        paymentSucceeded(pi).andExpect(status().isOk)

        mockMvc.perform(put("/api/orders/payment-intent/$pi/customer").contentType(MediaType.APPLICATION_JSON).content(customerJson("hacker@example.com")))
            .andExpect(status().isConflict)
        assertEquals("anna@example.com", orderOf(pi).customerEmail)
    }

    @Test
    fun `statusendpoint geeft alleen status en bestelnummer terug`() {
        val pi = pendingOrder(product(stock = 3) to 1)

        mockMvc.perform(get("/api/orders/payment-intent/$pi/status"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
            .andExpect(jsonPath("$.orderId").exists())
            .andExpect(jsonPath("$.customerEmail").doesNotExist())
    }

    @Test
    fun `een client kan zelf geen order meer aanmaken`() {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().is4xxClientError)
        assertEquals(0, orderRepository.count())
    }

    @Test
    fun `stripePaymentIntentId is unique in de database`() {
        fun order() = Order(
            customerName = "A", customerEmail = "a@example.com", shippingAddress = "x",
            status = OrderStatus.PAID, totalAmount = BigDecimal("10.00"), stripePaymentIntentId = "pi_dubbel",
        )
        orderRepository.saveAndFlush(order())

        assertFailsWith<DataIntegrityViolationException> { orderRepository.saveAndFlush(order()) }
    }
}

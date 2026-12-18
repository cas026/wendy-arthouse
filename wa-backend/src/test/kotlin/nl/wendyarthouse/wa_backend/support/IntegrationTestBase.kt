package nl.wendyarthouse.wa_backend.support

import com.stripe.net.Webhook
import nl.wendyarthouse.wa_backend.dto.PaymentIntentResponse
import nl.wendyarthouse.wa_backend.model.Order
import nl.wendyarthouse.wa_backend.model.Product
import nl.wendyarthouse.wa_backend.repository.OrderRepository
import nl.wendyarthouse.wa_backend.repository.ProductRepository
import nl.wendyarthouse.wa_backend.service.EmailService
import nl.wendyarthouse.wa_backend.service.PaymentGateway
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** Stripe-vervanger voor tests: geen netwerk, wel bijhouden wat er is terugbetaald. */
class FakePaymentGateway : PaymentGateway {
    private val counter = AtomicInteger()
    val refunds = CopyOnWriteArrayList<String>()
    @Volatile var failRefunds = false

    override fun createPaymentIntent(amountCents: Long, orderId: Long): PaymentGateway.Created {
        val n = counter.incrementAndGet()
        return PaymentGateway.Created(id = "pi_test_$n", clientSecret = "pi_test_${n}_secret_abc")
    }

    override fun refund(paymentIntentId: String) {
        if (failRefunds) throw IllegalStateException("Stripe onbereikbaar")
        refunds += paymentIntentId
    }

    fun reset() {
        refunds.clear()
        failRefunds = false
    }
}

@TestConfiguration
class FakeGatewayConfig {
    @Bean
    @Primary
    fun fakePaymentGateway() = FakePaymentGateway()
}

const val WEBHOOK_SECRET = "whsec_test_secret"

@SpringBootTest
@AutoConfigureMockMvc
@Import(FakeGatewayConfig::class)
abstract class IntegrationTestBase {

    @Autowired lateinit var mockMvc: MockMvc
    @Autowired lateinit var orderRepository: OrderRepository
    @Autowired lateinit var productRepository: ProductRepository
    @Autowired lateinit var gateway: FakePaymentGateway
    @Autowired lateinit var transactionTemplate: org.springframework.transaction.support.TransactionTemplate

    @MockitoBean lateinit var emailService: EmailService

    private val eventCounter = AtomicInteger()

    @BeforeEach
    fun cleanDatabase() {
        orderRepository.deleteAll()
        productRepository.deleteAll()
        gateway.reset()
    }

    protected fun product(stock: Int, price: String = "20.00", name: String = "Kaart") =
        productRepository.save(Product(name = name, price = BigDecimal(price), stock = stock))

    protected fun stockOf(product: Product): Int = productRepository.findById(product.id).get().stock

    protected fun orderOf(pi: String): Order = orderRepository.findByStripePaymentIntentId(pi)!!

    protected fun cartJson(vararg items: Pair<Long, Int>): String =
        """{"items":[${items.joinToString(",") { """{"productId":${it.first},"quantity":${it.second}}""" }}]}"""

    protected fun customerJson(email: String = "anna@example.com") =
        """{"customerName":"Anna","customerEmail":"$email","shippingAddress":"Straat 1, 1234 AB, Plaats, Nederland"}"""

    protected fun startCheckout(vararg items: Pair<Product, Int>): ResultActions =
        mockMvc.perform(
            post("/api/orders/payment-intent")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cartJson(*items.map { it.first.id to it.second }.toTypedArray())),
        )

    /** Maakt een PENDING-order met klantgegevens, zoals de checkout-pagina dat doet vóór het betalen. */
    protected fun pendingOrder(vararg items: Pair<Product, Int>, withCustomer: Boolean = true): String {
        val body = startCheckout(*items).andReturn().response.contentAsString
        val pi = Regex("\"paymentIntentId\":\"([^\"]+)\"").find(body)!!.groupValues[1]
        if (withCustomer) {
            mockMvc.perform(
                org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .put("/api/orders/payment-intent/$pi/customer")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(customerJson()),
            ).andReturn().response.status.also { check(it == 200) { "customer update gaf $it" } }
        }
        return pi
    }

    protected fun amountCentsOf(pi: String): Long =
        orderOf(pi).totalAmount.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()

    protected fun eventJson(type: String, pi: String, amountCents: Long, eventId: String = "evt_${eventCounter.incrementAndGet()}") =
        """{"id":"$eventId","object":"event","api_version":"2020-01-01","created":1,"livemode":false,"type":"$type",""" +
            """"data":{"object":{"id":"$pi","object":"payment_intent","amount":$amountCents,"currency":"eur","status":"succeeded"}}}"""

    protected fun signed(payload: String, secret: String = WEBHOOK_SECRET, timestamp: Long = System.currentTimeMillis() / 1000): String {
        val sig = Webhook.Util.computeHmacSha256(secret, "$timestamp.$payload")
        return "t=$timestamp,v1=$sig"
    }

    protected fun sendWebhook(payload: String, signature: String? = signed(payload)): ResultActions {
        val request = post("/api/stripe/webhook").contentType(MediaType.APPLICATION_JSON).content(payload)
        if (signature != null) request.header("Stripe-Signature", signature)
        return mockMvc.perform(request)
    }

    protected fun paymentSucceeded(pi: String, amountCents: Long = amountCentsOf(pi), eventId: String? = null): ResultActions {
        val payload = if (eventId != null) eventJson("payment_intent.succeeded", pi, amountCents, eventId)
        else eventJson("payment_intent.succeeded", pi, amountCents)
        return sendWebhook(payload)
    }
}

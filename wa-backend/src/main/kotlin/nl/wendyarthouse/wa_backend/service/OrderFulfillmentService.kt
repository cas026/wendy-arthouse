package nl.wendyarthouse.wa_backend.service

import nl.wendyarthouse.wa_backend.model.Order
import nl.wendyarthouse.wa_backend.model.OrderStatus
import nl.wendyarthouse.wa_backend.repository.OrderRepository
import nl.wendyarthouse.wa_backend.repository.ProductRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode

enum class FulfillmentOutcome {
    /** Betaald en voorraad verlaagd. */
    PAID,

    /** Betaald maar niet leverbaar: terugbetalen. */
    REFUND,

    /** Niets te doen (onbekend, al verwerkt, of al afgehandeld). */
    IGNORED,
}

data class FulfillmentResult(val outcome: FulfillmentOutcome, val order: Order? = null)

/**
 * Alle database-wijzigingen rond een betaling. Elke publieke methode is één transactie; Stripe-calls
 * en e-mails gebeuren bewust erbuiten (zie [PaymentWebhookService]).
 */
@Service
class OrderFulfillmentService(
    private val orderRepository: OrderRepository,
    private val productRepository: ProductRepository,
) {
    private val log = LoggerFactory.getLogger(OrderFulfillmentService::class.java)

    /**
     * Verwerkt een geslaagde betaling. De order wordt eerst vergrendeld (`FOR UPDATE`), zodat een
     * dubbel of gelijktijdig geleverd event wacht en daarna een al verwerkte order ziet. Alle
     * voorraadverlagingen staan in dezelfde transactie als de statuswijziging: ze slagen samen of
     * helemaal niet.
     *
     * @throws StockExhaustedDuringFulfillmentException als een regel niet meer op voorraad is; de transactie
     * wordt dan teruggedraaid (ook eerdere regels) en de aanroeper annuleert de order via [cancelForRefund].
     */
    @Transactional
    fun fulfill(paymentIntentId: String, paidAmountCents: Long): FulfillmentResult {
        val order = orderRepository.findForUpdateByStripePaymentIntentId(paymentIntentId)
            ?: return FulfillmentResult(FulfillmentOutcome.IGNORED).also {
                log.warn("Betaling $paymentIntentId heeft geen bijbehorende order")
            }

        // Stripe biedt events opnieuw aan zolang we geen 2xx geven: een eerdere mislukte terugbetaling hervatten.
        if (order.status == OrderStatus.CANCELLED && order.refundPending) {
            return FulfillmentResult(FulfillmentOutcome.REFUND, order)
        }
        if (order.status != OrderStatus.PENDING_PAYMENT) {
            return FulfillmentResult(FulfillmentOutcome.IGNORED)
        }

        val problem = validate(order, paidAmountCents)
        if (problem != null) {
            log.error("Order #${order.id} (betaling $paymentIntentId) niet leverbaar: $problem")
            order.status = OrderStatus.CANCELLED
            order.refundPending = true
            return FulfillmentResult(FulfillmentOutcome.REFUND, orderRepository.save(order))
        }

        // Vaste volgorde (op product-id) voorkomt deadlocks tussen gelijktijdige bestellingen.
        order.items
            .groupBy { it.productId!! }
            .toSortedMap()
            .forEach { (productId, lines) ->
                val updated = productRepository.decrementStock(productId, lines.sumOf { it.quantity })
                if (updated == 0) throw StockExhaustedDuringFulfillmentException()
            }

        order.status = OrderStatus.PAID
        val saved = orderRepository.save(order)
        saved.items.size // laad de regels nu, de bevestigingsmail wordt buiten de transactie opgebouwd
        return FulfillmentResult(FulfillmentOutcome.PAID, saved)
    }

    /** Volgt op [StockExhaustedDuringFulfillmentException]: markeert de betaalde order als te annuleren + terug te betalen. */
    @Transactional
    fun cancelForRefund(paymentIntentId: String): FulfillmentResult {
        val order = orderRepository.findForUpdateByStripePaymentIntentId(paymentIntentId)
            ?: return FulfillmentResult(FulfillmentOutcome.IGNORED)
        if (order.status != OrderStatus.PENDING_PAYMENT) return FulfillmentResult(FulfillmentOutcome.IGNORED)
        log.warn("Order #${order.id} (betaling $paymentIntentId) is uitverkocht geraakt tijdens het afrekenen")
        order.status = OrderStatus.CANCELLED
        order.refundPending = true
        return FulfillmentResult(FulfillmentOutcome.REFUND, orderRepository.save(order))
    }

    /** De betaling is door Stripe geannuleerd (niet betaald): order sluiten, er is niets terug te betalen. */
    @Transactional
    fun cancelUnpaid(paymentIntentId: String) {
        val order = orderRepository.findForUpdateByStripePaymentIntentId(paymentIntentId) ?: return
        if (order.status == OrderStatus.PENDING_PAYMENT) {
            order.status = OrderStatus.CANCELLED
            orderRepository.save(order)
        }
    }

    @Transactional
    fun markRefunded(paymentIntentId: String) {
        val order = orderRepository.findForUpdateByStripePaymentIntentId(paymentIntentId) ?: return
        order.refundPending = false
        orderRepository.save(order)
    }

    private fun validate(order: Order, paidAmountCents: Long): String? {
        if (order.customerName.isBlank() || order.customerEmail.isBlank() || order.shippingAddress.isBlank()) {
            return "klantgegevens ontbreken"
        }
        if (order.items.isEmpty() || order.items.any { it.productId == null }) return "order heeft geen geldige regels"
        val expected = order.totalAmount.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toLong()
        if (expected != paidAmountCents) return "betaald bedrag $paidAmountCents¢ wijkt af van verwacht $expected¢"
        return null
    }
}

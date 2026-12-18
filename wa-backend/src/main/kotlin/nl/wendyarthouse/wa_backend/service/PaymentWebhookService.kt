package nl.wendyarthouse.wa_backend.service

import com.stripe.model.Event
import com.stripe.model.PaymentIntent
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Verwerkt Stripe-events nadat de handtekening is gecontroleerd. Bewust zelf niet transactioneel:
 * de database-wijzigingen zitten in [OrderFulfillmentService], de terugbetaling en mails komen daarna.
 */
@Service
class PaymentWebhookService(
    private val fulfillment: OrderFulfillmentService,
    private val gateway: PaymentGateway,
    private val emailService: EmailService,
) {
    private val log = LoggerFactory.getLogger(PaymentWebhookService::class.java)

    /** Gooit bij een tijdelijke fout (bijv. mislukte terugbetaling) zodat Stripe het event opnieuw aanbiedt. */
    fun handle(event: Event) {
        when (event.type) {
            "payment_intent.succeeded" -> onSucceeded(paymentIntentOf(event))
            "payment_intent.canceled" -> fulfillment.cancelUnpaid(paymentIntentOf(event).id)
            // payment_failed: de klant mag het met dezelfde PaymentIntent opnieuw proberen, dus niets doen.
            else -> log.debug("Stripe-event {} genegeerd", event.type)
        }
    }

    private fun paymentIntentOf(event: Event): PaymentIntent =
        event.dataObjectDeserializer.deserializeUnsafe() as PaymentIntent

    private fun onSucceeded(intent: PaymentIntent) {
        val result = try {
            fulfillment.fulfill(intent.id, intent.amount)
        } catch (e: StockExhaustedDuringFulfillmentException) {
            fulfillment.cancelForRefund(intent.id)
        }

        when (result.outcome) {
            FulfillmentOutcome.PAID -> emailService.sendOrderConfirmation(result.order!!)
            FulfillmentOutcome.REFUND -> refund(intent.id, result.order!!)
            FulfillmentOutcome.IGNORED -> Unit
        }
    }

    private fun refund(paymentIntentId: String, order: nl.wendyarthouse.wa_backend.model.Order) {
        try {
            gateway.refund(paymentIntentId)
        } catch (e: Exception) {
            log.error("Terugbetaling van $paymentIntentId (order #${order.id}) mislukt; order blijft op refundPending", e)
            throw RefundFailedException(paymentIntentId, e)
        }
        fulfillment.markRefunded(paymentIntentId)
        emailService.sendOrderCancelled(order)
    }
}

/** Terugbetaling mislukt: geeft bewust een 5xx richting Stripe zodat het event later opnieuw wordt aangeboden. */
class RefundFailedException(paymentIntentId: String, cause: Throwable) :
    RuntimeException("Terugbetaling van $paymentIntentId mislukt", cause)

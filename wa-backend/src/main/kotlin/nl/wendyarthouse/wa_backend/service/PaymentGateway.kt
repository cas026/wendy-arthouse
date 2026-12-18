package nl.wendyarthouse.wa_backend.service

import com.stripe.model.PaymentIntent
import com.stripe.model.Refund
import com.stripe.net.RequestOptions
import com.stripe.param.PaymentIntentCreateParams
import com.stripe.param.RefundCreateParams
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

/** Dunne laag om Stripe zodat de bestelflow zonder netwerk te testen is. */
interface PaymentGateway {
    data class Created(val id: String, val clientSecret: String)

    fun createPaymentIntent(amountCents: Long, orderId: Long): Created

    /** Volledige terugbetaling. Moet idempotent zijn: meermaals aanroepen betaalt maar één keer terug. */
    fun refund(paymentIntentId: String)
}

@Component
class StripePaymentGateway(
    @Value("\${stripe.payment-method-configuration}") private val paymentMethodConfigId: String,
) : PaymentGateway {

    override fun createPaymentIntent(amountCents: Long, orderId: Long): PaymentGateway.Created {
        val params = PaymentIntentCreateParams.builder()
            .setAmount(amountCents)
            .setCurrency("eur")
            .setPaymentMethodConfiguration(paymentMethodConfigId)
            .putMetadata("orderId", orderId.toString())
            .build()
        val intent = PaymentIntent.create(params)
        return PaymentGateway.Created(intent.id, intent.clientSecret)
    }

    override fun refund(paymentIntentId: String) {
        val params = RefundCreateParams.builder().setPaymentIntent(paymentIntentId).build()
        val options = RequestOptions.builder().setIdempotencyKey("refund-$paymentIntentId").build()
        Refund.create(params, options)
    }
}

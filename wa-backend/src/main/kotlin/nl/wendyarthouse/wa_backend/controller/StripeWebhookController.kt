package nl.wendyarthouse.wa_backend.controller

import com.stripe.exception.SignatureVerificationException
import com.stripe.net.Webhook
import jakarta.annotation.PostConstruct
import nl.wendyarthouse.wa_backend.service.PaymentWebhookService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api/stripe")
class StripeWebhookController(
    private val webhookService: PaymentWebhookService,
    @Value("\${stripe.webhook.secret}") private val webhookSecret: String,
) {
    private val log = LoggerFactory.getLogger(StripeWebhookController::class.java)

    @PostConstruct
    fun requireSecret() {
        // Zonder geheim zou elke handtekening ongeldig zijn; liever niet starten dan stilletjes niets verwerken.
        require(webhookSecret.isNotBlank()) { "stripe.webhook.secret (STRIPE_WEBHOOK_SECRET) is niet ingesteld" }
    }

    /**
     * Neemt de ruwe body als String: de handtekening wordt over de exacte bytes berekend, dus de
     * body mag niet eerst als JSON worden ingelezen en opnieuw geserialiseerd.
     */
    @PostMapping("/webhook")
    fun receive(
        @RequestBody payload: String,
        @RequestHeader("Stripe-Signature", required = false) signature: String?,
    ): ResponseEntity<Void> {
        if (signature.isNullOrBlank()) return ResponseEntity.badRequest().build()

        val event = try {
            Webhook.constructEvent(payload, signature, webhookSecret)
        } catch (e: SignatureVerificationException) {
            log.warn("Stripe-webhook met ongeldige handtekening geweigerd")
            return ResponseEntity.badRequest().build()
        }

        webhookService.handle(event)
        return ResponseEntity.ok().build()
    }
}

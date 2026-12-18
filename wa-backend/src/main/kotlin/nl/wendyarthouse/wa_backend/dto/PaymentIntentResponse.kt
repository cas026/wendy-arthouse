package nl.wendyarthouse.wa_backend.dto

data class PaymentIntentResponse(
    val clientSecret: String,
    val paymentIntentId: String,
)

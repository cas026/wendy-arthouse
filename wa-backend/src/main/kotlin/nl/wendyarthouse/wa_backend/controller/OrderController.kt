package nl.wendyarthouse.wa_backend.controller

import jakarta.validation.Valid
import nl.wendyarthouse.wa_backend.dto.CustomerDetailsRequest
import nl.wendyarthouse.wa_backend.dto.OrderStatusResponse
import nl.wendyarthouse.wa_backend.dto.PaymentIntentRequest
import nl.wendyarthouse.wa_backend.dto.PaymentIntentResponse
import nl.wendyarthouse.wa_backend.service.OrderService
import org.springframework.web.bind.annotation.*

/**
 * Bestellingen worden niet meer door de browser aangemaakt maar door de Stripe-webhook, na een
 * geverifieerde betaling. Deze endpoints bereiden de betaling voor en laten de status zien.
 */
@RestController
@RequestMapping("/api/orders")
class OrderController(private val orderService: OrderService) {

    @PostMapping("/payment-intent")
    fun createPaymentIntent(@Valid @RequestBody request: PaymentIntentRequest): PaymentIntentResponse =
        orderService.startCheckout(request.items)

    @PutMapping("/payment-intent/{paymentIntentId}/customer")
    fun setCustomer(
        @PathVariable paymentIntentId: String,
        @Valid @RequestBody request: CustomerDetailsRequest,
    ) {
        orderService.attachCustomer(paymentIntentId, request)
    }

    @GetMapping("/payment-intent/{paymentIntentId}/status")
    fun status(@PathVariable paymentIntentId: String): OrderStatusResponse =
        orderService.getStatus(paymentIntentId)
}

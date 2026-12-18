package nl.wendyarthouse.wa_backend.service

import nl.wendyarthouse.wa_backend.dto.AdminOrderItemResponse
import nl.wendyarthouse.wa_backend.dto.AdminOrderResponse
import nl.wendyarthouse.wa_backend.dto.CartItemDto
import nl.wendyarthouse.wa_backend.dto.CustomerDetailsRequest
import nl.wendyarthouse.wa_backend.dto.OrderStatusResponse
import nl.wendyarthouse.wa_backend.dto.PaymentIntentResponse
import nl.wendyarthouse.wa_backend.dto.UpdateOrderStatusRequest
import nl.wendyarthouse.wa_backend.model.Order
import nl.wendyarthouse.wa_backend.model.OrderItem
import nl.wendyarthouse.wa_backend.model.OrderStatus
import nl.wendyarthouse.wa_backend.repository.OrderRepository
import nl.wendyarthouse.wa_backend.repository.ProductRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.math.BigDecimal
import java.math.RoundingMode

@Service
class OrderService(
    private val orderRepository: OrderRepository,
    private val productRepository: ProductRepository,
    private val paymentGateway: PaymentGateway,
    private val emailService: EmailService,
) {
    private companion object {
        const val MAX_QUANTITY_PER_PRODUCT = 100
    }

    /**
     * Valideert de winkelwagen tegen de database (bestaan, voorraad, prijs), legt een PENDING-order vast
     * en maakt de PaymentIntent aan. De voorraad wordt hier alleen gecontroleerd, nog niet verlaagd: dat
     * gebeurt pas na een geverifieerde betaling in [OrderFulfillmentService.fulfill].
     */
    @Transactional
    fun startCheckout(items: List<CartItemDto>): PaymentIntentResponse {
        val quantities = LinkedHashMap<Long, Int>()
        items.forEach { quantities.merge(it.productId, it.quantity, Int::plus) }
        if (quantities.values.any { it > MAX_QUANTITY_PER_PRODUCT }) {
            throw InvalidOrderException("Maximaal $MAX_QUANTITY_PER_PRODUCT stuks per product")
        }

        val products = productRepository.findAllById(quantities.keys).associateBy { it.id }
        val lines = quantities.map { (productId, quantity) ->
            val product = products[productId] ?: throw NoSuchElementException("Product met id $productId niet gevonden")
            if (product.stock < quantity) throw InsufficientStockException(product.name, product.stock)
            product to quantity
        }

        val subtotal = lines.fold(BigDecimal.ZERO) { sum, (product, qty) -> sum + product.price.multiply(qty.toBigDecimal()) }
        val total = subtotal + calculateShipping(subtotal)

        // Klantgegevens volgen via attachCustomer(), voordat de klant daadwerkelijk betaalt.
        val order = Order(
            customerName = "",
            customerEmail = "",
            shippingAddress = "",
            status = OrderStatus.PENDING_PAYMENT,
            totalAmount = total,
        )
        lines.forEach { (product, qty) ->
            order.items.add(
                OrderItem(
                    order = order,
                    productName = product.name,
                    productId = product.id,
                    priceAtPurchase = product.price,
                    quantity = qty,
                ),
            )
        }
        orderRepository.saveAndFlush(order)

        val amountInCents = total.multiply(BigDecimal("100")).setScale(0, RoundingMode.HALF_UP).toLong()
        val intent = paymentGateway.createPaymentIntent(amountInCents, order.id)
        order.stripePaymentIntentId = intent.id
        return PaymentIntentResponse(clientSecret = intent.clientSecret, paymentIntentId = intent.id)
    }

    @Transactional
    fun attachCustomer(paymentIntentId: String, request: CustomerDetailsRequest) {
        val order = orderRepository.findForUpdateByStripePaymentIntentId(paymentIntentId)
            ?: throw NoSuchElementException("Betaling $paymentIntentId niet gevonden")
        if (order.status != OrderStatus.PENDING_PAYMENT) {
            throw OrderStateException("Deze bestelling kan niet meer worden gewijzigd")
        }
        order.customerName = request.customerName.trim()
        order.customerEmail = request.customerEmail.trim()
        order.shippingAddress = request.shippingAddress.trim()
    }

    @Transactional(readOnly = true)
    fun getStatus(paymentIntentId: String): OrderStatusResponse {
        val order = orderRepository.findByStripePaymentIntentId(paymentIntentId)
            ?: throw NoSuchElementException("Betaling $paymentIntentId niet gevonden")
        return OrderStatusResponse(status = order.status, orderId = order.id)
    }

    fun getAllOrders(): List<AdminOrderResponse> =
        orderRepository.findAllByStatusNotOrderByCreatedAtDesc(OrderStatus.PENDING_PAYMENT).map { order ->
            AdminOrderResponse(
                id = order.id,
                customerName = order.customerName,
                customerEmail = order.customerEmail,
                shippingAddress = order.shippingAddress,
                status = order.status,
                totalAmount = order.totalAmount,
                createdAt = order.createdAt,
                trackingCode = order.trackingCode,
                items = order.items.map { item ->
                    AdminOrderItemResponse(
                        productName = item.productName,
                        quantity = item.quantity,
                        priceAtPurchase = item.priceAtPurchase,
                    )
                },
            )
        }

    @Transactional
    fun updateOrderStatus(id: Long, request: UpdateOrderStatusRequest): AdminOrderResponse {
        val order = orderRepository.findById(id)
            .orElseThrow { NoSuchElementException("Order with id $id not found") }
        order.status = request.status
        if (request.status == OrderStatus.SHIPPED && request.trackingCode != null) {
            order.trackingCode = request.trackingCode
        }
        val saved = orderRepository.save(order)
        if (request.status == OrderStatus.SHIPPED) {
            emailService.sendShippingConfirmation(saved)
        }
        return AdminOrderResponse(
            id = saved.id,
            customerName = saved.customerName,
            customerEmail = saved.customerEmail,
            shippingAddress = saved.shippingAddress,
            status = saved.status,
            totalAmount = saved.totalAmount,
            createdAt = saved.createdAt,
            trackingCode = saved.trackingCode,
            items = saved.items.map { item ->
                AdminOrderItemResponse(item.productName, item.quantity, item.priceAtPurchase)
            },
        )
    }

    private fun calculateShipping(subtotal: BigDecimal): BigDecimal =
        if (subtotal >= BigDecimal("75.00")) BigDecimal.ZERO else BigDecimal("4.95")
}

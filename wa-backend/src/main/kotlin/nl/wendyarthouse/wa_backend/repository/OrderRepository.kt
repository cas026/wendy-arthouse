package nl.wendyarthouse.wa_backend.repository

import jakarta.persistence.LockModeType
import nl.wendyarthouse.wa_backend.model.Order
import nl.wendyarthouse.wa_backend.model.OrderStatus
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.stereotype.Repository

@Repository
interface OrderRepository : JpaRepository<Order, Long> {
    fun findAllByStatusNotOrderByCreatedAtDesc(status: OrderStatus): List<Order>

    fun findByStripePaymentIntentId(stripePaymentIntentId: String): Order?

    /** `SELECT … FOR UPDATE`: serialiseert gelijktijdige verwerking van dezelfde betaling. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findForUpdateByStripePaymentIntentId(stripePaymentIntentId: String): Order?
}

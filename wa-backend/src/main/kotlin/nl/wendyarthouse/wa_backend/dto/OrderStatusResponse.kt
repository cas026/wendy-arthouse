package nl.wendyarthouse.wa_backend.dto

import nl.wendyarthouse.wa_backend.model.OrderStatus

/** Bewust zonder persoonsgegevens: het endpoint is publiek en wordt alleen gepold door de bevestigingspagina. */
data class OrderStatusResponse(
    val status: OrderStatus,
    val orderId: Long,
)

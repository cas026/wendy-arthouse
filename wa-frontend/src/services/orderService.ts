import axios from 'axios'

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL ?? 'http://localhost:8080/api',
})

export interface CartItemDto {
  productId: number
  quantity: number
}

export interface CustomerDetails {
  customerName: string
  customerEmail: string
  shippingAddress: string
}

export interface PaymentIntentResponse {
  clientSecret: string
  paymentIntentId: string
}

export interface OrderStatusResponse {
  status: 'PENDING_PAYMENT' | 'PAID' | 'PROCESSING' | 'SHIPPED' | 'DELIVERED' | 'CANCELLED'
  orderId: number
}

// Bestellingen worden niet meer door de browser aangemaakt: de server maakt ze definitief
// na een door Stripe bevestigde betaling (webhook). De browser kan alleen de status opvragen.
export const orderService = {
  createPaymentIntent: (items: CartItemDto[]) =>
    api.post<PaymentIntentResponse>('/orders/payment-intent', { items }),

  setCustomer: (paymentIntentId: string, customer: CustomerDetails) =>
    api.put(`/orders/payment-intent/${encodeURIComponent(paymentIntentId)}/customer`, customer),

  getStatus: (paymentIntentId: string) =>
    api.get<OrderStatusResponse>(`/orders/payment-intent/${encodeURIComponent(paymentIntentId)}/status`),
}

<template>
  <main class="pt-32 pb-section-gap max-w-7xl mx-auto px-margin-mobile md:px-margin-desktop">
    <div v-if="loading" class="flex justify-center py-32">
      <div class="animate-pulse space-y-4 text-center">
        <div class="h-8 bg-surface-container rounded w-64 mx-auto"></div>
        <div class="h-4 bg-surface-container rounded w-48 mx-auto"></div>
      </div>
    </div>

    <div v-else-if="error" class="text-center py-32">
      <p class="font-body text-error mb-4">{{ error }}</p>
      <RouterLink to="/winkelwagen" class="font-body text-sm text-primary underline">
        Terug naar winkelwagen
      </RouterLink>
    </div>

    <div v-else class="text-center max-w-lg mx-auto py-16 animate-fade-in-up">
      <span
        class="material-symbols-outlined text-muted-sage mb-6 block animate-pop"
        style="font-size: 64px"
      >
        check_circle
      </span>
      <h1 class="font-display text-4xl text-primary mb-4">Bestelling geplaatst!</h1>
      <p class="font-body text-on-surface-variant mb-2 leading-relaxed">
        Bedankt voor je bestelling. Je ontvangt een bevestiging op
        <strong v-if="email" class="text-primary">{{ email }}</strong><template v-else>je e-mailadres</template>.
      </p>
      <p v-if="orderId" class="font-body text-xs text-on-surface-variant uppercase tracking-widest mb-12">
        Bestelnummer #{{ orderId }}
      </p>

      <RouterLink
        to="/producten"
        class="inline-block bg-primary text-white px-10 py-4 text-sm font-body font-semibold tracking-widest uppercase hover:bg-primary-container transition-colors"
      >
        Verder winkelen
      </RouterLink>
    </div>
  </main>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue'
import { useCartStore } from '@/stores/cartStore'
import { orderService } from '@/services/orderService'

const cartStore = useCartStore()
const loading = ref(true)
const error = ref<string | null>(null)
const orderId = ref<number | null>(null)
const email = ref('')

const POLL_INTERVAL_MS = 1500
const MAX_ATTEMPTS = 20 // ~30 seconden
let timer: ReturnType<typeof setTimeout> | null = null
let stopped = false

const CONFIRMED = ['PAID', 'PROCESSING', 'SHIPPED', 'DELIVERED']

// De server maakt de bestelling definitief via de Stripe-webhook. Deze pagina wacht daarop.
async function poll(paymentIntentId: string, attempt = 1) {
  if (stopped) return
  try {
    const { data } = await orderService.getStatus(paymentIntentId)
    if (CONFIRMED.includes(data.status)) {
      orderId.value = data.orderId
      cartStore.clearCart()
      sessionStorage.removeItem('wa-checkout-email')
      loading.value = false
      return
    }
    if (data.status === 'CANCELLED') {
      cartStore.clearCart()
      error.value =
        'Helaas was een van de producten inmiddels uitverkocht. Je betaling wordt volledig terugbetaald; je ontvangt hierover een e-mail.'
      loading.value = false
      return
    }
  } catch {
    // tijdelijke fout: gewoon opnieuw proberen
  }

  if (attempt >= MAX_ATTEMPTS) {
    error.value =
      'Je betaling is ontvangen, maar de bevestiging duurt langer dan verwacht. Je ontvangt een e-mail zodra je bestelling is verwerkt. Neem contact op als dat uitblijft.'
    loading.value = false
    return
  }
  timer = setTimeout(() => poll(paymentIntentId, attempt + 1), POLL_INTERVAL_MS)
}

onMounted(() => {
  email.value = sessionStorage.getItem('wa-checkout-email') ?? ''

  const params = new URLSearchParams(window.location.search)
  const paymentIntentId = params.get('payment_intent')
  const redirectStatus = params.get('redirect_status')

  if (!paymentIntentId) {
    error.value = 'Geen bestelling gevonden.'
    loading.value = false
    return
  }
  if (redirectStatus && redirectStatus !== 'succeeded') {
    error.value = 'Je betaling is niet geslaagd. Ga terug en probeer het opnieuw.'
    loading.value = false
    return
  }
  poll(paymentIntentId)
})

onUnmounted(() => {
  stopped = true
  if (timer) clearTimeout(timer)
})
</script>

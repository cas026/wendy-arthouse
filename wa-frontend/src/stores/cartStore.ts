import { defineStore } from 'pinia'
import { ref, computed, watch } from 'vue'
import { productService, type Product } from '@/services/productService'

export interface CartItem {
  product: Product
  quantity: number
}

export const useCartStore = defineStore('cart', () => {
  const items = ref<CartItem[]>([])

  const storedCart = localStorage.getItem('wa-cart')
  if (storedCart) {
    try {
      items.value = JSON.parse(storedCart)
    } catch {
      // ignore corrupt data
    }
  }

  watch(items, (newItems) => localStorage.setItem('wa-cart', JSON.stringify(newItems)), { deep: true })

  const totalItems = computed(() => items.value.reduce((sum, item) => sum + item.quantity, 0))

  const totalPrice = computed(() =>
    items.value.reduce((sum, item) => sum + item.product.price * item.quantity, 0),
  )

  function quantityOf(productId: number): number {
    return items.value.find((item) => item.product.id === productId)?.quantity ?? 0
  }

  /** Hoeveel er nog bij kan: voorraad min wat al in de winkelwagen zit. */
  function availableFor(product: Product): number {
    return Math.max(0, product.stock - quantityOf(product.id))
  }

  /** Voegt toe, maar nooit meer dan er op voorraad is. Geeft terug hoeveel er echt is toegevoegd. */
  function addItem(product: Product, quantity: number = 1): number {
    const toAdd = Math.min(quantity, availableFor(product))
    if (toAdd <= 0) return 0
    const existing = items.value.find((item) => item.product.id === product.id)
    if (existing) {
      existing.quantity += toAdd
      existing.product = product // ververst de voorraad-momentopname
    } else {
      items.value.push({ product, quantity: toAdd })
    }
    return toAdd
  }

  function removeItem(productId: number) {
    items.value = items.value.filter((item) => item.product.id !== productId)
  }

  function updateQuantity(productId: number, quantity: number) {
    if (quantity <= 0) {
      removeItem(productId)
      return
    }
    const item = items.value.find((item) => item.product.id === productId)
    if (item) item.quantity = Math.min(quantity, Math.max(item.product.stock, 1))
  }

  /** Regels die niet (meer) geleverd kunnen worden: uitverkocht of meer dan er op voorraad is. */
  const hasUnavailableItems = computed(() => items.value.some((item) => item.product.stock < item.quantity))

  /**
   * De winkelwagen staat in localStorage met de voorraad van het moment van toevoegen. Ververs die bij
   * het openen: aantallen worden teruggebracht tot de voorraad, verdwenen producten worden verwijderd.
   * Uitverkochte regels blijven staan (gemarkeerd) zodat de klant ziet wat er is gebeurd.
   */
  async function refreshStock() {
    await Promise.all(
      items.value.map(async (item) => {
        try {
          const { data } = await productService.getById(item.product.id)
          item.product = data
          if (data.stock > 0 && item.quantity > data.stock) item.quantity = data.stock
        } catch (e) {
          if ((e as { response?: { status?: number } }).response?.status === 404) removeItem(item.product.id)
          // andere fouten (netwerk): laat de regel ongemoeid, de server controleert bij het afrekenen
        }
      }),
    )
  }

  function clearCart() {
    items.value = []
  }

  return {
    items,
    totalItems,
    totalPrice,
    hasUnavailableItems,
    quantityOf,
    availableFor,
    addItem,
    removeItem,
    updateQuantity,
    refreshStock,
    clearCart,
  }
})

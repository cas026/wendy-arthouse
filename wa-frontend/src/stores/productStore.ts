import { defineStore } from 'pinia'
import { ref } from 'vue'
import { productService, type CategoryGroup, type Product } from '@/services/productService'

export const useProductStore = defineStore('product', () => {
  const products = ref<Product[]>([])
  const currentProduct = ref<Product | null>(null)
  const categoryGroups = ref<CategoryGroup[]>([])
  const loading = ref(false)
  const error = ref<string | null>(null)

  /** De toegestane groepen en categorieën komen van de backend (één bron van waarheid). */
  async function fetchCategories() {
    if (categoryGroups.value.length > 0) return
    try {
      categoryGroups.value = (await productService.getCategories()).data
    } catch {
      // het filter blijft dan leeg; de producten zelf laden los hiervan
    }
  }

  async function fetchProducts(filter: { group?: string; category?: string } = {}) {
    loading.value = true
    error.value = null
    try {
      const response = filter.category
        ? await productService.getByCategory(filter.category)
        : filter.group
          ? await productService.getByGroup(filter.group)
          : await productService.getAll()
      products.value = response.data
    } catch {
      error.value = 'Producten konden niet worden geladen.'
    } finally {
      loading.value = false
    }
  }

  async function fetchProductById(id: number) {
    loading.value = true
    error.value = null
    try {
      const response = await productService.getById(id)
      currentProduct.value = response.data
    } catch {
      error.value = 'Product niet gevonden.'
    } finally {
      loading.value = false
    }
  }

  return {
    products,
    currentProduct,
    categoryGroups,
    loading,
    error,
    fetchCategories,
    fetchProducts,
    fetchProductById,
  }
})

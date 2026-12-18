import axios from 'axios'

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL ?? 'http://localhost:8080/api',
})

export interface Product {
  id: number
  name: string
  description: string | null
  price: number
  imageUrl: string | null
  category: string | null
  stock: number
}

export interface CategoryGroup {
  name: string
  categories: string[]
}

export const productService = {
  getCategories: () => api.get<CategoryGroup[]>('/products/categories'),
  getByGroup: (group: string) => api.get<Product[]>('/products', { params: { group } }),
  getAll: () => api.get<Product[]>('/products'),
  getById: (id: number) => api.get<Product>(`/products/${id}`),
  getByCategory: (category: string) => api.get<Product[]>('/products', { params: { category } }),
}

<template>
  <main class="pt-32 pb-section-gap max-w-7xl mx-auto px-margin-mobile md:px-margin-desktop">
    <header class="mb-16">
      <nav class="flex items-center gap-2 text-on-surface-variant text-xs font-body mb-4">
        <RouterLink to="/" class="hover:text-primary">Home</RouterLink>
        <span class="material-symbols-outlined text-xs">chevron_right</span>
        <span class="text-primary">Collecties</span>
      </nav>
      <h1 class="font-display text-5xl text-primary mb-4">Alle Producten</h1>
      <p class="font-body text-lg text-on-surface-variant max-w-xl">
        Een samengestelde selectie van handgemaakte stukken. Elk object viert de imperfecties van
        het handwerk.
      </p>
    </header>

    <CategoryFilter
      :groups="store.categoryGroups"
      :selected-group="activeGroup"
      :selected-category="activeCategory"
      @select="onSelect"
    />

    <div
      v-if="store.loading"
      class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-x-gutter gap-y-16"
    >
      <div v-for="n in 8" :key="n" class="animate-pulse">
        <div class="aspect-[4/5] bg-surface-container-low mb-6 rounded"></div>
        <div class="h-5 bg-surface-container-low rounded w-3/4 mb-2"></div>
        <div class="h-4 bg-surface-container-low rounded w-1/2"></div>
      </div>
    </div>

    <p v-else-if="store.error" class="text-error font-body">{{ store.error }}</p>

    <p v-else-if="sections.length === 0" class="font-body text-on-surface-variant">
      Geen producten gevonden in deze selectie.
    </p>

    <!-- Elke groep staat apart, met een eigen kop -->
    <template v-else>
      <section v-for="section in sections" :key="section.name" class="mb-20 last:mb-0">
        <h2 class="font-display text-3xl text-primary mb-8 pb-3 border-b border-warm-sand">
          {{ section.name }}
        </h2>
        <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-x-gutter gap-y-16">
          <div
            v-for="(product, index) in section.products"
            :key="product.id"
            class="animate-fade-in-up"
            :style="{ animationDelay: `${Math.min(index, 7) * 70}ms` }"
          >
            <ProductCard :product="product" />
          </div>
        </div>
      </section>
    </template>
  </main>
</template>

<script setup lang="ts">
import { computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useProductStore } from '@/stores/productStore'
import ProductCard from '@/components/ProductCard.vue'
import CategoryFilter, { type FilterSelection } from '@/components/CategoryFilter.vue'

const store = useProductStore()
const route = useRoute()
const router = useRouter()

// De selectie staat in de URL (?groep=Keramiek&categorie=Bekers): delen en de terugknop werken zo.
// Waarden die niet in de lijst van de backend staan worden genegeerd.
const activeGroup = computed(() => {
  const group = route.query.groep
  return typeof group === 'string' && store.categoryGroups.some((g) => g.name === group) ? group : null
})

const activeCategory = computed(() => {
  const category = route.query.categorie
  const group = store.categoryGroups.find((g) => g.name === activeGroup.value)
  return typeof category === 'string' && group?.categories.includes(category) ? category : null
})

const sections = computed(() =>
  store.categoryGroups
    .map((group) => ({
      name: group.name,
      products: store.products.filter((p) => p.category !== null && group.categories.includes(p.category)),
    }))
    .filter((section) => section.products.length > 0),
)

function load() {
  store.fetchProducts({
    group: activeGroup.value ?? undefined,
    category: activeCategory.value ?? undefined,
  })
}

function onSelect(selection: FilterSelection) {
  const query: Record<string, string> = {}
  if (selection.group) query.groep = selection.group
  if (selection.category) query.categorie = selection.category
  router.push({ query })
}

// Ook de terugknop en gedeelde links laden de juiste selectie.
watch(() => [route.query.groep, route.query.categorie], load)

onMounted(async () => {
  await store.fetchCategories()
  load()
})
</script>

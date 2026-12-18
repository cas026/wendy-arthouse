<template>
  <div class="mb-12 space-y-4">
    <div class="flex flex-wrap gap-3" role="group" aria-label="Productgroep">
      <button
        :class="chipClass(selectedGroup === null)"
        :aria-pressed="selectedGroup === null"
        @click="$emit('select', { group: null, category: null })"
      >
        Alles
      </button>
      <button
        v-for="group in groups"
        :key="group.name"
        :class="chipClass(selectedGroup === group.name)"
        :aria-pressed="selectedGroup === group.name"
        @click="$emit('select', { group: group.name, category: null })"
      >
        {{ group.name }}
      </button>
    </div>

    <!-- Subcategorieën: alleen als de gekozen groep er meerdere heeft (Keramiek) -->
    <div
      v-if="activeGroup && activeGroup.categories.length > 1"
      class="flex flex-wrap gap-3 pl-0 md:pl-4 border-l-0 md:border-l-2 border-warm-sand"
      role="group"
      :aria-label="`Categorie binnen ${activeGroup.name}`"
    >
      <button
        :class="chipClass(selectedCategory === null, true)"
        :aria-pressed="selectedCategory === null"
        @click="$emit('select', { group: activeGroup.name, category: null })"
      >
        Alle {{ activeGroup.name.toLowerCase() }}
      </button>
      <button
        v-for="cat in activeGroup.categories"
        :key="cat"
        :class="chipClass(selectedCategory === cat, true)"
        :aria-pressed="selectedCategory === cat"
        @click="$emit('select', { group: activeGroup.name, category: cat })"
      >
        {{ cat }}
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { CategoryGroup } from '@/services/productService'

export interface FilterSelection {
  group: string | null
  category: string | null
}

const props = defineProps<{
  groups: CategoryGroup[]
  selectedGroup: string | null
  selectedCategory: string | null
}>()
defineEmits<{ select: [selection: FilterSelection] }>()

const activeGroup = computed(() => props.groups.find((g) => g.name === props.selectedGroup) ?? null)

function chipClass(active: boolean, small = false) {
  return [
    'rounded-full font-body transition-all duration-300',
    small ? 'px-4 py-1.5 text-xs' : 'px-5 py-2 text-sm',
    active
      ? 'bg-tertiary-fixed text-on-tertiary-fixed'
      : 'text-on-surface-variant hover:bg-warm-sand border border-outline-variant',
  ]
}
</script>

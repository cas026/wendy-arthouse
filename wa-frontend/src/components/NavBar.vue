<template>
  <header
    class="fixed left-0 right-0 z-50 bg-surface/90 backdrop-blur-md border-b border-outline-variant/30"
    :class="config.demoMode ? 'top-8' : 'top-0'"
  >
    <div class="flex justify-between items-center w-full px-5 md:px-16 py-2 max-w-7xl mx-auto h-20">
      <nav class="flex items-center gap-8" aria-label="Hoofdmenu">
        <!-- Mobiel: menuknop -->
        <button
          class="md:hidden text-primary active:opacity-70"
          :aria-label="menuOpen ? 'Menu sluiten' : 'Menu openen'"
          :aria-expanded="menuOpen"
          aria-controls="mobile-menu"
          @click="menuOpen = !menuOpen"
        >
          <span class="material-symbols-outlined">{{ menuOpen ? 'close' : 'menu' }}</span>
        </button>

        <!-- Desktop -->
        <div class="hidden md:flex gap-8">
          <RouterLink
            v-for="link in links"
            :key="link.to"
            :to="link.to"
            class="text-sm font-semibold tracking-wide transition-colors"
            :class="isActive(link)
              ? 'text-primary border-b border-primary'
              : 'text-on-surface-variant hover:text-secondary'"
          >
            {{ link.label }}
          </RouterLink>
        </div>
      </nav>

      <RouterLink
        to="/"
        class="font-display text-2xl text-primary tracking-tight font-bold absolute left-1/2 -translate-x-1/2"
      >
        Wendy Arthouse
      </RouterLink>

      <div class="flex items-center gap-6">
        <RouterLink to="/winkelwagen" class="relative text-primary active:opacity-70" aria-label="Winkelwagen">
          <span
            class="material-symbols-outlined transition-transform"
            :class="{ 'animate-bag-pulse': bagPulse }"
          >
            shopping_bag
          </span>
          <Transition name="badge">
            <span
              v-if="cartStore.totalItems > 0"
              :key="cartStore.totalItems"
              class="absolute -top-1 -right-1 bg-secondary text-white text-[8px] w-4 h-4 flex items-center justify-center rounded-full"
            >
              {{ cartStore.totalItems }}
            </span>
          </Transition>
        </RouterLink>
      </div>
    </div>

    <!-- Mobiel menu -->
    <Transition name="mobile-menu">
      <nav
        v-if="menuOpen"
        id="mobile-menu"
        class="md:hidden border-t border-outline-variant/30 bg-surface"
        aria-label="Mobiel menu"
      >
        <RouterLink
          v-for="link in links"
          :key="link.to"
          :to="link.to"
          class="block px-5 py-4 text-base font-semibold tracking-wide border-b border-outline-variant/20 transition-colors"
          :class="isActive(link) ? 'text-primary bg-surface-container-low' : 'text-on-surface-variant'"
          :aria-current="isActive(link) ? 'page' : undefined"
        >
          {{ link.label }}
        </RouterLink>
      </nav>
    </Transition>
  </header>
</template>

<script setup lang="ts">
import { ref, watch, onMounted, onUnmounted } from 'vue'
import { useRoute } from 'vue-router'
import { useCartStore } from '@/stores/cartStore'
import { useConfigStore } from '@/stores/configStore'

const route = useRoute()

const links = [
  { to: '/', label: 'Home', exact: true },
  { to: '/producten', label: 'Shop', exact: false },
  { to: '/over', label: 'Over', exact: true },
]

function isActive(link: { to: string; exact: boolean }) {
  return link.exact ? route.path === link.to : route.path.startsWith(link.to)
}

const menuOpen = ref(false)

// Het menu sluit zodra je naar een andere pagina gaat of op Escape drukt.
watch(() => route.fullPath, () => (menuOpen.value = false))

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') menuOpen.value = false
}
onMounted(() => window.addEventListener('keydown', onKeydown))
onUnmounted(() => window.removeEventListener('keydown', onKeydown))

const cartStore = useCartStore()
const config = useConfigStore()
const bagPulse = ref(false)

watch(
  () => cartStore.totalItems,
  (newVal, oldVal) => {
    if (newVal > oldVal) {
      bagPulse.value = true
      setTimeout(() => (bagPulse.value = false), 500)
    }
  },
)
</script>

<style scoped>
.mobile-menu-enter-active,
.mobile-menu-leave-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}
.mobile-menu-enter-from,
.mobile-menu-leave-to {
  opacity: 0;
  transform: translateY(-8px);
}
</style>

<template>
  <div
    v-if="config.demoMode"
    role="status"
    class="fixed top-0 left-0 right-0 z-[60] h-8 flex items-center justify-center bg-secondary text-white px-3 text-xs font-semibold tracking-wide text-center"
  >
    Demo: je kunt hier niets echt kopen
  </div>
</template>

<script setup lang="ts">
import { useConfigStore } from '@/stores/configStore'

const config = useConfigStore()
</script>

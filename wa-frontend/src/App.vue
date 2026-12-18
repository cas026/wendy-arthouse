<template>
  <DemoBanner />
  <NavBar />
  <RouterView v-slot="{ Component, route }">
    <Transition name="page" mode="out-in">
      <component :is="Component" :key="route.path" />
    </Transition>
  </RouterView>
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import NavBar from '@/components/NavBar.vue'
import DemoBanner from '@/components/DemoBanner.vue'
import { useConfigStore } from '@/stores/configStore'

const config = useConfigStore()
onMounted(() => config.load())
</script>

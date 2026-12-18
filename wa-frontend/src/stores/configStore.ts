import axios from 'axios'
import { defineStore } from 'pinia'
import { ref } from 'vue'

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL ?? 'http://localhost:8080/api',
})

/** Publieke instellingen van de server. Eén schakelaar (DEMO_MODE in .env) stuurt backend, Caddy én deze pagina. */
export const useConfigStore = defineStore('config', () => {
  const demoMode = ref(false)
  const loaded = ref(false)

  async function load() {
    try {
      const { data } = await api.get<{ demoMode: boolean }>('/config')
      demoMode.value = data.demoMode === true
    } catch {
      // Kan de config niet geladen worden, dan tonen we geen banner. De echte bescherming
      // (testsleutel verplicht, noindex-header) zit in de backend en in Caddy.
      demoMode.value = false
    } finally {
      loaded.value = true
    }
    applyRobotsMeta(demoMode.value)
  }

  return { demoMode, loaded, load }
})

/** Naast de X-Robots-Tag-header van Caddy ook een meta-tag, voor lokale ontwikkeling en crawlers die JS uitvoeren. */
function applyRobotsMeta(noindex: boolean) {
  const existing = document.head.querySelector('meta[name="robots"]')
  if (!noindex) {
    existing?.remove()
    return
  }
  const meta = existing ?? document.createElement('meta')
  meta.setAttribute('name', 'robots')
  meta.setAttribute('content', 'noindex, nofollow')
  if (!existing) document.head.appendChild(meta)
}

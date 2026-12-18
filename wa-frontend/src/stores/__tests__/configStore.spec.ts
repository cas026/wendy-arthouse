import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

const get = vi.hoisted(() => vi.fn())
vi.mock('axios', () => ({ default: { create: () => ({ get }) } }))

import { useConfigStore } from '../configStore'

const robotsMeta = () => document.head.querySelector('meta[name="robots"]')

describe('configStore', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    get.mockReset()
    robotsMeta()?.remove()
  })

  it('staat standaard niet in demomodus', () => {
    expect(useConfigStore().demoMode).toBe(false)
  })

  it('zet demoMode aan en voegt een noindex-meta toe als de server dat meldt', async () => {
    get.mockResolvedValue({ data: { demoMode: true } })
    const store = useConfigStore()

    await store.load()

    expect(get).toHaveBeenCalledWith('/config')
    expect(store.demoMode).toBe(true)
    expect(robotsMeta()?.getAttribute('content')).toBe('noindex, nofollow')
  })

  it('laat zonder demomodus geen robots-meta achter', async () => {
    get.mockResolvedValue({ data: { demoMode: false } })
    const store = useConfigStore()

    await store.load()

    expect(store.demoMode).toBe(false)
    expect(robotsMeta()).toBeNull()
  })

  it('verwijdert een eerder gezette noindex-meta als demomodus uit staat', async () => {
    const meta = document.createElement('meta')
    meta.setAttribute('name', 'robots')
    document.head.appendChild(meta)
    get.mockResolvedValue({ data: { demoMode: false } })

    await useConfigStore().load()

    expect(robotsMeta()).toBeNull()
  })

  it('toont geen demo als de config niet geladen kan worden', async () => {
    get.mockRejectedValue(new Error('netwerk'))
    const store = useConfigStore()

    await store.load()

    expect(store.demoMode).toBe(false)
    expect(store.loaded).toBe(true)
  })

  it('behandelt alles behalve true als geen demomodus', async () => {
    get.mockResolvedValue({ data: { demoMode: 'true' } })
    const store = useConfigStore()

    await store.load()

    expect(store.demoMode).toBe(false)
  })
})

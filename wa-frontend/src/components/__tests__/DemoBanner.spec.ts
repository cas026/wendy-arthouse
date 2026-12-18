import { describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { mount } from '@vue/test-utils'
import DemoBanner from '../DemoBanner.vue'
import { useConfigStore } from '@/stores/configStore'

function render(demoMode: boolean) {
  const pinia = createPinia()
  setActivePinia(pinia)
  useConfigStore().demoMode = demoMode
  return mount(DemoBanner, { global: { plugins: [pinia] } })
}

describe('DemoBanner', () => {
  it('toont de demo-tekst in demomodus', () => {
    const wrapper = render(true)

    expect(wrapper.text()).toBe('Demo: je kunt hier niets echt kopen')
    expect(wrapper.attributes('role')).toBe('status')
  })

  it('toont niets buiten demomodus', () => {
    const wrapper = render(false)

    expect(wrapper.text()).toBe('')
    expect(wrapper.find('[role="status"]').exists()).toBe(false)
  })
})

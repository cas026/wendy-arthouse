import { describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { mount } from '@vue/test-utils'
import NavBar from '../NavBar.vue'
import { useConfigStore } from '@/stores/configStore'

vi.mock('vue-router', () => ({ useRoute: () => ({ path: '/', fullPath: '/' }) }))

function render(demoMode: boolean) {
  const pinia = createPinia()
  setActivePinia(pinia)
  useConfigStore().demoMode = demoMode
  return mount(NavBar, {
    global: { plugins: [pinia], stubs: { RouterLink: { props: ['to'], template: '<a :href="to"><slot /></a>' } } },
  })
}

describe('NavBar', () => {
  it('heeft Home, Shop en Over in het menu', () => {
    const wrapper = render(false)
    const labels = wrapper.findAll('nav a').map((a) => a.text())

    expect(labels).toEqual(expect.arrayContaining(['Home', 'Shop', 'Over']))
  })

  it('schuift onder de demo-banner als demomodus aan staat', () => {
    expect(render(true).get('header').classes()).toContain('top-8')
  })

  it('zit helemaal bovenaan buiten demomodus', () => {
    const classes = render(false).get('header').classes()

    expect(classes).toContain('top-0')
    expect(classes).not.toContain('top-8')
  })

  it('opent en sluit het mobiele menu met de menuknop', async () => {
    const wrapper = render(false)
    expect(wrapper.find('#mobile-menu').exists()).toBe(false)

    await wrapper.get('button[aria-controls="mobile-menu"]').trigger('click')
    expect(wrapper.find('#mobile-menu').exists()).toBe(true)
    expect(wrapper.get('#mobile-menu').findAll('a').map((a) => a.text())).toEqual(['Home', 'Shop', 'Over'])

    await wrapper.get('button[aria-controls="mobile-menu"]').trigger('click')
    expect(wrapper.find('#mobile-menu').exists()).toBe(false)
  })
})

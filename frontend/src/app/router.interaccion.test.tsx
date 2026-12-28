// @vitest-environment jsdom
import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { guardarSesion } from '../features/auth/sesion'
import { paginar, simularApi } from '../test/apiFalsa'
import { crearQueryClient } from './queryClient'
import { rutas } from './router'

const renderizarEn = (ruta: string) => {
  const router = createMemoryRouter(rutas, { initialEntries: [ruta] })
  render(
    <QueryClientProvider client={crearQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

describe('Rutas del admin: Configuración (CU-13, CU-14)', () => {
  beforeEach(() => {
    localStorage.clear()
    guardarSesion({
      token: 't',
      expiraEn: '2999-01-01T00:00:00Z',
      usuario: { id: 'u-1', nombre: 'Luis Gómez', email: 'admin@empresa.com', rol: 'ADMIN' },
    })
    simularApi(() => ({ status: 200, cuerpo: paginar([], 0, 20) }))
  })
  afterEach(() => vi.unstubAllGlobals())

  it('"Configuración" lleva a las categorías de equipo, con el submenú de configuración', async () => {
    const usuario = userEvent.setup()
    const router = renderizarEn('/admin/ordenes')

    await usuario.click(screen.getByRole('link', { name: 'Configuración' }))

    expect(await screen.findByRole('heading', { name: 'Categorías de equipo', level: 1 })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/admin/configuracion/categorias')
    const submenu = screen.getByRole('navigation', { name: 'Configuración' })
    expect(within(submenu).getByRole('link', { name: 'Categorías de equipo' })).toHaveAttribute('aria-current', 'page')
    expect(within(submenu).getByRole('link', { name: 'Tipos de servicio' })).toBeInTheDocument()
  })

  it('"Tipos de servicio" abre su pantalla dentro del mismo <main>', async () => {
    const usuario = userEvent.setup()
    const router = renderizarEn('/admin/configuracion/categorias')

    const submenu = screen.getByRole('navigation', { name: 'Configuración' })
    await usuario.click(within(submenu).getByRole('link', { name: 'Tipos de servicio' }))

    expect(await screen.findByRole('heading', { name: 'Tipos de servicio', level: 1 })).toBeInTheDocument()
    expect(router.state.location.pathname).toBe('/admin/configuracion/tipos-servicio')
    expect(within(submenu).getByRole('link', { name: 'Tipos de servicio' })).toHaveAttribute('aria-current', 'page')
    expect(screen.queryByText(/^Pendiente/)).not.toBeInTheDocument()
    expect(screen.getAllByRole('main')).toHaveLength(1)
  })
})

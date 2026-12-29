// @vitest-environment jsdom
import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { crearQueryClient } from '../../app/queryClient'
import { paginar, simularApi } from '../../test/apiFalsa'
import type { Cliente } from './clientesApi'
import { SedeDetallePage } from './SedeDetallePage'
import type { Sede } from './sedesApi'

const CLIENTE: Cliente = { id: 'c-1', nombre: 'Frigorífico Sur', email: null, telefono: null, activo: true }
const SEDE: Sede = {
  id: 's-1',
  clienteId: 'c-1',
  nombre: 'Planta Quilmes',
  direccion: 'Av. Calchaquí 1200, Quilmes',
  contactoNombre: null,
  contactoTelefono: null,
  activo: true,
}

// Sede, su cliente, sus equipos (ninguno) y las categorías (ninguna).
function servidor(sede: Sede = SEDE) {
  return simularApi(({ url }) => {
    if (url === '/api/sedes/s-1') return { status: 200, cuerpo: sede }
    if (url === '/api/clientes/c-1') return { status: 200, cuerpo: CLIENTE }
    if (url.startsWith('/api/sedes/s-1/equipos?') || url.startsWith('/api/categorias?')) return { status: 200, cuerpo: paginar([], 0, 20) }
    return { status: 404, cuerpo: { codigo: 'SEDE_NO_ENCONTRADA', mensaje: 'La sede no existe.' } }
  })
}

const renderizar = (sedeId = 's-1') =>
  render(
    <QueryClientProvider client={crearQueryClient()}>
      <MemoryRouter initialEntries={[`/admin/sedes/${sedeId}`]}>
        <Routes>
          <Route path="/admin/sedes/:sedeId" element={<SedeDetallePage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )

describe('SedeDetallePage: equipos dentro del detalle de la sede (CU-04)', () => {
  beforeEach(() => localStorage.clear())
  afterEach(() => vi.unstubAllGlobals())

  it('muestra la ruta Clientes / cliente / sede, los datos de la sede y sus equipos', async () => {
    servidor()
    renderizar()

    expect(await screen.findByRole('heading', { name: 'Planta Quilmes', level: 1 })).toBeInTheDocument()
    expect(screen.getByText('Av. Calchaquí 1200, Quilmes')).toBeInTheDocument()
    const ruta = screen.getByRole('navigation', { name: 'Ruta' })
    expect(within(ruta).getByRole('link', { name: 'Clientes' })).toHaveAttribute('href', '/admin/clientes')
    expect(await within(ruta).findByRole('link', { name: 'Frigorífico Sur' })).toHaveAttribute('href', '/admin/clientes/c-1')
    expect(within(ruta).getByText('Planta Quilmes')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Equipos', level: 2 })).toBeInTheDocument()
    expect(await screen.findByText('No hay equipos para mostrar.')).toBeInTheDocument()
  })

  it('una sede dada de baja muestra su estado en texto', async () => {
    servidor({ ...SEDE, activo: false })
    renderizar()

    expect(await screen.findByText('Estado: dada de baja')).toBeInTheDocument()
  })

  it('una sede que no existe muestra el mensaje del servidor', async () => {
    servidor()
    renderizar('s-9')

    expect(await screen.findByRole('alert')).toHaveTextContent('La sede no existe.')
    expect(screen.queryByRole('heading', { name: 'Equipos' })).not.toBeInTheDocument()
  })
})

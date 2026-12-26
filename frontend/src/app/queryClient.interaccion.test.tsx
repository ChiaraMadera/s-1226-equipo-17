// @vitest-environment jsdom
import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { reintentarConsulta } from '../api/reintentos'
import { ClienteDetallePage } from '../features/clientes/ClienteDetallePage'
import { simularApi } from '../test/apiFalsa'
import { crearQueryClient } from './queryClient'

// El QueryClient que usa main.tsx se arma con crearQueryClient().
const renderizarDetalle = () =>
  render(
    <QueryClientProvider client={crearQueryClient()}>
      <MemoryRouter initialEntries={['/admin/clientes/c-inexistente']}>
        <Routes>
          <Route path="/admin/clientes/:clienteId" element={<ClienteDetallePage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )

describe('QueryClient de la app: reintentos', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('usa la política de src/api/reintentos.ts', () => {
    expect(crearQueryClient().getDefaultOptions().queries?.retry).toBe(reintentarConsulta)
  })

  it('un 404 no se reintenta: el mensaje aparece enseguida y la API se llama una sola vez', async () => {
    const { pedidos } = simularApi(() => ({
      status: 404,
      cuerpo: { codigo: 'CLIENTE_NO_ENCONTRADO', mensaje: 'El cliente no existe.' },
    }))

    renderizarDetalle()

    // Con el reintento por defecto de TanStack Query el aviso tardaría varios segundos (3 reintentos).
    expect(await screen.findByRole('alert', {}, { timeout: 500 })).toHaveTextContent('El cliente no existe.')
    expect(pedidos.filter((p) => p.url === '/api/clientes/c-inexistente')).toHaveLength(1)
  })
})

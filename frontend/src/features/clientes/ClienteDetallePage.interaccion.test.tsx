// @vitest-environment jsdom
import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Link, MemoryRouter, Outlet, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { crearQueryClient } from '../../app/queryClient'
import { paginar, parametros, simularApi } from '../../test/apiFalsa'
import type { Cliente } from './clientesApi'
import { ClienteDetallePage } from './ClienteDetallePage'
import type { Sede } from './sedesApi'

const CLIENTES: Cliente[] = [
  { id: 'c-1', nombre: 'Frigorífico Sur', email: null, telefono: null, activo: true },
  { id: 'c-2', nombre: 'Lácteos del Valle', email: null, telefono: null, activo: true },
]

const sede = (id: string, clienteId: string, nombre: string): Sede => ({
  id,
  clienteId,
  nombre,
  direccion: 'Av. Calchaquí 1200, Quilmes',
  contactoNombre: null,
  contactoTelefono: null,
  activo: true,
})

// Servidor simulado de clientes y sedes (CU-02, CU-03).
function servidor() {
  let sedes = [sede('s-1', 'c-1', 'Planta Quilmes'), sede('s-2', 'c-2', 'Planta Tandil')]
  return simularApi(({ metodo, url, cuerpo }) => {
    const sedesDe = url.match(/^\/api\/clientes\/([^/?]+)\/sedes/)
    if (metodo === 'GET' && sedesDe) {
      const p = parametros(url)
      const delCliente = sedes.filter((s) => s.clienteId === sedesDe[1])
      return { status: 200, cuerpo: paginar(delCliente, Number(p.get('pagina')), Number(p.get('tamano'))) }
    }
    if (metodo === 'POST' && sedesDe) {
      const nueva = { ...sede(`s-${sedes.length + 1}`, sedesDe[1], ''), ...(cuerpo as object) }
      sedes = [...sedes, nueva]
      return { status: 201, cuerpo: nueva }
    }
    const cliente = url.match(/^\/api\/clientes\/([^/?]+)$/)
    const encontrado = CLIENTES.find((c) => c.id === cliente?.[1])
    if (metodo === 'GET' && encontrado) return { status: 200, cuerpo: encontrado }
    if (metodo === 'DELETE' && url.startsWith('/api/sedes/')) return { status: 204 }
    return { status: 404, cuerpo: { codigo: 'CLIENTE_NO_ENCONTRADO', mensaje: 'El cliente no existe.' } }
  })
}

// Enlaces del test para pasar de un cliente a otro sin salir del detalle.
function Navegacion() {
  return (
    <>
      <nav aria-label="Clientes del test">
        <Link to="/admin/clientes/c-1">Ir a Frigorífico Sur</Link>
        <Link to="/admin/clientes/c-2">Ir a Lácteos del Valle</Link>
      </nav>
      <Outlet />
    </>
  )
}

const renderizar = () =>
  render(
    <QueryClientProvider client={crearQueryClient()}>
      <MemoryRouter initialEntries={['/admin/clientes/c-1']}>
        <Routes>
          <Route element={<Navegacion />}>
            <Route path="/admin/clientes/:clienteId" element={<ClienteDetallePage />} />
          </Route>
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )

const seccionSedes = () => screen.getByRole('region', { name: 'Sedes' })

async function crearSede(usuario: ReturnType<typeof userEvent.setup>, nombre: string) {
  await usuario.click(within(seccionSedes()).getByRole('button', { name: 'Nueva sede' }))
  const formulario = screen.getByRole('region', { name: 'Nueva sede' })
  await usuario.type(within(formulario).getByLabelText('Nombre'), nombre)
  await usuario.type(within(formulario).getByLabelText('Dirección'), 'Ruta 2 km 40')
  await usuario.click(within(formulario).getByRole('button', { name: 'Guardar' }))
}

describe('Sedes en el detalle del cliente: interacción (CU-03)', () => {
  beforeEach(() => localStorage.clear())
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('tras guardar una sede muestra "Sede guardada."', async () => {
    const { pedidos } = servidor()
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Planta Quilmes')

    await crearSede(usuario, 'Depósito Norte')

    expect(await within(seccionSedes()).findByRole('status')).toHaveTextContent('Sede guardada.')
    expect(screen.queryByRole('region', { name: 'Nueva sede' })).not.toBeInTheDocument()
    expect(await screen.findByText('Depósito Norte')).toBeInTheDocument()
    expect(pedidos).toContainEqual({
      metodo: 'POST',
      url: '/api/clientes/c-1/sedes',
      cuerpo: { nombre: 'Depósito Norte', direccion: 'Ruta 2 km 40', contactoNombre: null, contactoTelefono: null },
    })
  })

  it('"Dar de baja" pide "¿Dar de baja la sede {nombre}?" y cancelar no da de baja', async () => {
    const { pedidos } = servidor()
    const confirmar = vi.spyOn(window, 'confirm').mockReturnValue(false)
    const usuario = userEvent.setup()
    renderizar()

    await usuario.click(await screen.findByRole('button', { name: 'Dar de baja la sede Planta Quilmes' }))

    expect(confirmar).toHaveBeenCalledWith('¿Dar de baja la sede Planta Quilmes?')
    expect(pedidos.filter((p) => p.metodo === 'DELETE')).toEqual([])
    expect(screen.getByText('Planta Quilmes')).toBeInTheDocument()
  })

  it('al pasar de un cliente a otro las sedes se reinician: sin aviso ni formulario abierto', async () => {
    servidor()
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Planta Quilmes')

    // Cliente 1: aviso de sede guardada visible.
    await crearSede(usuario, 'Depósito Norte')
    expect(await within(seccionSedes()).findByRole('status')).toHaveTextContent('Sede guardada.')

    await usuario.click(screen.getByRole('link', { name: 'Ir a Lácteos del Valle' }))

    expect(await screen.findByRole('heading', { name: 'Lácteos del Valle' })).toBeInTheDocument()
    expect(await screen.findByText('Planta Tandil')).toBeInTheDocument()
    expect(screen.queryByText('Sede guardada.')).not.toBeInTheDocument()
    expect(screen.queryByText('Planta Quilmes')).not.toBeInTheDocument()

    // Cliente 2: formulario de edición abierto.
    await usuario.click(screen.getByRole('button', { name: 'Editar la sede Planta Tandil' }))
    expect(screen.getByRole('region', { name: 'Editar sede' })).toBeInTheDocument()

    await usuario.click(screen.getByRole('link', { name: 'Ir a Frigorífico Sur' }))

    expect(await screen.findByRole('heading', { name: 'Frigorífico Sur' })).toBeInTheDocument()
    expect(await screen.findByText('Planta Quilmes')).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Editar sede' })).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Nueva sede' })).not.toBeInTheDocument()
    expect(screen.queryByText(/\(editando\)/)).not.toBeInTheDocument()
  })
})

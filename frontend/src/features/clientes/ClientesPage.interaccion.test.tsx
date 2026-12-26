// @vitest-environment jsdom
import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { crearQueryClient } from '../../app/queryClient'
import { paginar, parametros, simularApi, type Pedido, type RespuestaFalsa } from '../../test/apiFalsa'
import type { Cliente } from './clientesApi'
import { ClientesPage } from './ClientesPage'

const FRIGORIFICO: Cliente = {
  id: 'c-1',
  nombre: 'Frigorífico Sur',
  email: 'compras@frigosur.com',
  telefono: '+54 11 5555-0000',
  activo: true,
}

// Servidor simulado de /api/clientes: lista paginada, baja lógica y alta (o el error indicado).
function servidorClientes(inicial: Cliente[], alGuardar?: (pedido: Pedido) => RespuestaFalsa) {
  let clientes = [...inicial]
  return simularApi((pedido) => {
    const { metodo, url } = pedido
    if (metodo === 'GET' && url.startsWith('/api/clientes?')) {
      const p = parametros(url)
      return { status: 200, cuerpo: paginar(clientes, Number(p.get('pagina')), Number(p.get('tamano'))) }
    }
    if (metodo === 'DELETE') {
      const id = decodeURIComponent(url.split('/').at(-1)!)
      clientes = clientes.filter((c) => c.id !== id)
      return { status: 204 }
    }
    if (metodo === 'POST' || metodo === 'PUT') {
      const respuesta = alGuardar?.(pedido) ?? { status: 201, cuerpo: { id: 'c-nuevo', activo: true, ...(pedido.cuerpo as object) } }
      if (respuesta.status < 300) clientes = [...clientes, respuesta.cuerpo as Cliente]
      return respuesta
    }
    return { status: 404, cuerpo: { codigo: 'CLIENTE_NO_ENCONTRADO', mensaje: 'El cliente no existe.' } }
  })
}

const renderizar = () =>
  render(
    <QueryClientProvider client={crearQueryClient()}>
      <MemoryRouter initialEntries={['/admin/clientes']}>
        <ClientesPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )

const etiquetaDe = (input: HTMLElement) => input.closest('label')!

async function completarAlta(usuario: ReturnType<typeof userEvent.setup>, datos: { nombre: string; email?: string }) {
  await usuario.click(screen.getByRole('button', { name: 'Nuevo cliente' }))
  const formulario = screen.getByRole('region', { name: 'Nuevo cliente' })
  const nombre = within(formulario).getByLabelText('Nombre *')
  const email = within(formulario).getByLabelText('Email')
  const telefono = within(formulario).getByLabelText('Teléfono')
  await usuario.type(nombre, datos.nombre)
  if (datos.email) await usuario.type(email, datos.email)
  await usuario.click(within(formulario).getByRole('button', { name: 'Guardar cliente' }))
  return { formulario, nombre, email, telefono }
}

describe('ClientesPage: interacción (CU-02)', () => {
  beforeEach(() => localStorage.clear())
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('tras guardar muestra "Cliente guardado." y vuelve a la lista', async () => {
    const { pedidos } = servidorClientes([FRIGORIFICO])
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Frigorífico Sur')

    await completarAlta(usuario, { nombre: 'Lácteos del Valle' })

    expect(await screen.findByRole('status')).toHaveTextContent('Cliente guardado.')
    expect(screen.queryByRole('region', { name: 'Nuevo cliente' })).not.toBeInTheDocument()
    expect(await screen.findByText('Lácteos del Valle')).toBeInTheDocument()
    expect(pedidos).toContainEqual({
      metodo: 'POST',
      url: '/api/clientes',
      cuerpo: { nombre: 'Lácteos del Valle', email: null, telefono: null },
    })
  })

  it('"Dar de baja" pide "¿Dar de baja a {nombre}? Sus OT anteriores se conservan." y cancelar no da de baja', async () => {
    const { pedidos } = servidorClientes([FRIGORIFICO])
    const confirmar = vi.spyOn(window, 'confirm').mockReturnValue(false)
    const usuario = userEvent.setup()
    renderizar()

    await usuario.click(await screen.findByRole('button', { name: 'Dar de baja a Frigorífico Sur' }))

    expect(confirmar).toHaveBeenCalledWith('¿Dar de baja a Frigorífico Sur? Sus OT anteriores se conservan.')
    expect(pedidos.filter((p) => p.metodo === 'DELETE')).toEqual([])
    expect(screen.getByText('Frigorífico Sur')).toBeInTheDocument()
  })

  it('al confirmar la baja el cliente deja de aparecer en la lista', async () => {
    const { pedidos } = servidorClientes([FRIGORIFICO])
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const usuario = userEvent.setup()
    renderizar()

    await usuario.click(await screen.findByRole('button', { name: 'Dar de baja a Frigorífico Sur' }))

    expect(await screen.findByText('No hay clientes para mostrar.')).toBeInTheDocument()
    expect(pedidos).toContainEqual({ metodo: 'DELETE', url: '/api/clientes/c-1', cuerpo: undefined })
  })

  it('los errores de campo del servidor (400) aparecen bajo cada campo', async () => {
    servidorClientes([FRIGORIFICO], () => ({
      status: 400,
      cuerpo: {
        codigo: 'VALIDACION',
        mensaje: 'Datos inválidos.',
        campos: { nombre: 'El nombre no puede superar 160 caracteres.', email: 'El email no es válido.' },
      },
    }))
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Frigorífico Sur')

    const { formulario, nombre, email, telefono } = await completarAlta(usuario, {
      nombre: 'Lácteos del Valle',
      email: 'ventas@lacteos.com',
    })

    expect(await within(etiquetaDe(nombre)).findByText('El nombre no puede superar 160 caracteres.')).toBeInTheDocument()
    expect(within(etiquetaDe(email)).getByText('El email no es válido.')).toBeInTheDocument()
    expect(within(etiquetaDe(telefono)).queryByRole('alert')).not.toBeInTheDocument()
    expect(within(formulario).queryByText('Datos inválidos.')).not.toBeInTheDocument()
    expect(screen.queryByText('Cliente guardado.')).not.toBeInTheDocument()
  })
})

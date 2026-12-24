import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { crearCliente, darDeBajaCliente, editarCliente, listarClientes, obtenerCliente } from './clientesApi'

const CLIENTE = {
  id: 'c-1',
  nombre: 'Frigorífico Sur',
  email: 'compras@frigosur.com',
  telefono: '+54 11 5555-0000',
  activo: true,
}

let fetchFalso: ReturnType<typeof vi.fn>

const responder = (status: number, cuerpo?: unknown) =>
  fetchFalso.mockResolvedValueOnce(
    new Response(cuerpo === undefined ? null : JSON.stringify(cuerpo), {
      status,
      headers: { 'Content-Type': 'application/json' },
    }),
  )

// Devuelve [url, método, cuerpo parseado] del último llamado a fetch.
const ultimoPedido = () => {
  const [url, opciones] = fetchFalso.mock.calls.at(-1) as [string, RequestInit]
  return [url, opciones.method ?? 'GET', opciones.body ? JSON.parse(String(opciones.body)) : undefined]
}

describe('clientesApi (CU-02)', () => {
  beforeEach(() => {
    localStorage.clear()
    fetchFalso = vi.fn()
    vi.stubGlobal('fetch', fetchFalso)
  })
  afterEach(() => vi.unstubAllGlobals())

  it('listar arma la consulta con texto, activo, pagina y tamano', async () => {
    responder(200, { contenido: [CLIENTE], pagina: 1, tamano: 20, totalElementos: 21, totalPaginas: 2 })

    const pagina = await listarClientes({ texto: 'frigorífico sur', pagina: 1 })

    expect(ultimoPedido()).toEqual([
      '/api/clientes?texto=frigor%C3%ADfico+sur&activo=true&pagina=1&tamano=20',
      'GET',
      undefined,
    ])
    expect(pagina.contenido).toEqual([CLIENTE])
  })

  it('listar sin filtro usa los valores por defecto; activo=false pide las bajas', async () => {
    responder(200, { contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 })
    responder(200, { contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 })

    await listarClientes()
    expect(ultimoPedido()[0]).toBe('/api/clientes?texto=&activo=true&pagina=0&tamano=20')
    await listarClientes({ activo: false })
    expect(ultimoPedido()[0]).toBe('/api/clientes?texto=&activo=false&pagina=0&tamano=20')
  })

  it('crear envía nombre, email y telefono por POST', async () => {
    responder(201, CLIENTE)

    const creado = await crearCliente({ nombre: 'Frigorífico Sur', email: 'compras@frigosur.com', telefono: '+54 11 5555-0000' })

    expect(ultimoPedido()).toEqual([
      '/api/clientes',
      'POST',
      { nombre: 'Frigorífico Sur', email: 'compras@frigosur.com', telefono: '+54 11 5555-0000' },
    ])
    expect(creado).toEqual(CLIENTE)
  })

  it('editar reemplaza todo por PUT: los opcionales vacíos u omitidos viajan como null', async () => {
    responder(200, { ...CLIENTE, email: null, telefono: null })
    responder(200, { ...CLIENTE, email: null, telefono: null })

    await editarCliente('c-1', { nombre: 'Frigorífico Sur', email: null, telefono: null })
    expect(ultimoPedido()).toEqual(['/api/clientes/c-1', 'PUT', { nombre: 'Frigorífico Sur', email: null, telefono: null }])

    await editarCliente('c-1', { nombre: 'Frigorífico Sur' })
    expect(ultimoPedido()[2]).toEqual({ nombre: 'Frigorífico Sur', email: null, telefono: null })
  })

  it('obtener y dar de baja usan GET y DELETE sobre /api/clientes/{id}', async () => {
    responder(200, CLIENTE)
    responder(204)

    expect(await obtenerCliente('c-1')).toEqual(CLIENTE)
    expect(ultimoPedido()).toEqual(['/api/clientes/c-1', 'GET', undefined])
    expect(await darDeBajaCliente('c-1')).toBeUndefined()
    expect(ultimoPedido()).toEqual(['/api/clientes/c-1', 'DELETE', undefined])
  })

  it('un 404 CLIENTE_NO_ENCONTRADO llega como ApiError con el código y el mensaje del servidor', async () => {
    responder(404, { codigo: 'CLIENTE_NO_ENCONTRADO', mensaje: 'El cliente no existe.' })

    await expect(obtenerCliente('no-existe')).rejects.toMatchObject({
      status: 404,
      error: { codigo: 'CLIENTE_NO_ENCONTRADO', mensaje: 'El cliente no existe.' },
    })
  })
})

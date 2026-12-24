import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { crearSede, darDeBajaSede, editarSede, listarSedes, obtenerSede } from './sedesApi'

const SEDE = {
  id: 's-1',
  clienteId: 'c-1',
  nombre: 'Planta Quilmes',
  direccion: 'Av. Calchaquí 1200, Quilmes',
  contactoNombre: 'Marcos Díaz',
  contactoTelefono: '+54 11 4444-1111',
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

describe('sedesApi (CU-03)', () => {
  beforeEach(() => {
    localStorage.clear()
    fetchFalso = vi.fn()
    vi.stubGlobal('fetch', fetchFalso)
  })
  afterEach(() => vi.unstubAllGlobals())

  it('listar pide las sedes del cliente con activo, pagina y tamano', async () => {
    responder(200, { contenido: [SEDE], pagina: 1, tamano: 20, totalElementos: 21, totalPaginas: 2 })

    const pagina = await listarSedes('c-1', { pagina: 1 })

    expect(ultimoPedido()).toEqual(['/api/clientes/c-1/sedes?activo=true&pagina=1&tamano=20', 'GET', undefined])
    expect(pagina.contenido).toEqual([SEDE])
  })

  it('listar con activo=false pide las dadas de baja', async () => {
    responder(200, { contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 })

    await listarSedes('c-1', { activo: false })

    expect(ultimoPedido()[0]).toBe('/api/clientes/c-1/sedes?activo=false&pagina=0&tamano=20')
  })

  it('crear envía los cuatro campos por POST a la ruta del cliente, sin clienteId en el cuerpo', async () => {
    responder(201, SEDE)

    const creada = await crearSede('c-1', {
      nombre: 'Planta Quilmes',
      direccion: 'Av. Calchaquí 1200, Quilmes',
      contactoNombre: 'Marcos Díaz',
      contactoTelefono: '+54 11 4444-1111',
    })

    const [url, metodo, cuerpo] = ultimoPedido()
    expect([url, metodo]).toEqual(['/api/clientes/c-1/sedes', 'POST'])
    expect(cuerpo).toEqual({
      nombre: 'Planta Quilmes',
      direccion: 'Av. Calchaquí 1200, Quilmes',
      contactoNombre: 'Marcos Díaz',
      contactoTelefono: '+54 11 4444-1111',
    })
    expect(cuerpo).not.toHaveProperty('clienteId')
    expect(creada).toEqual(SEDE)
  })

  it('editar reemplaza todo por PUT: los contactos vacíos viajan como null', async () => {
    responder(200, { ...SEDE, contactoNombre: null, contactoTelefono: null })

    await editarSede('s-1', { nombre: 'Planta Quilmes', direccion: 'Calle 2' })

    expect(ultimoPedido()).toEqual([
      '/api/sedes/s-1',
      'PUT',
      { nombre: 'Planta Quilmes', direccion: 'Calle 2', contactoNombre: null, contactoTelefono: null },
    ])
  })

  it('obtener y dar de baja usan GET y DELETE sobre /api/sedes/{id}', async () => {
    responder(200, SEDE)
    responder(204)

    expect(await obtenerSede('s-1')).toEqual(SEDE)
    expect(ultimoPedido()).toEqual(['/api/sedes/s-1', 'GET', undefined])
    expect(await darDeBajaSede('s-1')).toBeUndefined()
    expect(ultimoPedido()).toEqual(['/api/sedes/s-1', 'DELETE', undefined])
  })

  it('un 409 CLIENTE_INACTIVO llega como ApiError con el código y el mensaje del servidor', async () => {
    responder(409, { codigo: 'CLIENTE_INACTIVO', mensaje: 'El cliente está dado de baja.' })

    await expect(crearSede('c-1', { nombre: 'Planta', direccion: 'Calle 1' })).rejects.toMatchObject({
      status: 409,
      error: { codigo: 'CLIENTE_INACTIVO', mensaje: 'El cliente está dado de baja.' },
    })
  })
})

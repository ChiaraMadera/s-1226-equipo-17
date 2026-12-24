import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { crearTecnico, darDeBajaTecnico, editarTecnico, listarTecnicos, obtenerTecnico } from './tecnicosApi'

const TECNICO = { id: 't-1', nombre: 'Ana Pérez', email: 'ana@empresa.com', activo: true }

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

describe('tecnicosApi (CU-05)', () => {
  beforeEach(() => {
    localStorage.clear()
    fetchFalso = vi.fn()
    vi.stubGlobal('fetch', fetchFalso)
  })
  afterEach(() => vi.unstubAllGlobals())

  it('editar sin contraseña no envía el campo password', async () => {
    responder(200, TECNICO)

    await editarTecnico('t-1', { nombre: 'Ana Pérez', email: 'ana@empresa.com', password: '' })

    const [url, metodo, cuerpo] = ultimoPedido()
    expect([url, metodo]).toEqual(['/api/tecnicos/t-1', 'PUT'])
    expect(cuerpo).toEqual({ nombre: 'Ana Pérez', email: 'ana@empresa.com' })
    expect(cuerpo).not.toHaveProperty('password')
  })

  it('editar con contraseña la envía', async () => {
    responder(200, TECNICO)

    await editarTecnico('t-1', { nombre: 'Ana Pérez', email: 'ana@empresa.com', password: 'nueva1234' })

    expect(ultimoPedido()[2]).toEqual({ nombre: 'Ana Pérez', email: 'ana@empresa.com', password: 'nueva1234' })
  })

  it('crear envía nombre, email y password por POST', async () => {
    responder(201, TECNICO)

    const creado = await crearTecnico({ nombre: 'Ana Pérez', email: 'ana@empresa.com', password: 'clave1234' })

    expect(ultimoPedido()).toEqual([
      '/api/tecnicos',
      'POST',
      { nombre: 'Ana Pérez', email: 'ana@empresa.com', password: 'clave1234' },
    ])
    expect(creado).toEqual(TECNICO)
  })

  it('listar arma la consulta con texto, activo, pagina y tamano', async () => {
    responder(200, { contenido: [TECNICO], pagina: 1, tamano: 20, totalElementos: 21, totalPaginas: 2 })

    const pagina = await listarTecnicos({ texto: 'ana pérez', pagina: 1 })

    expect(ultimoPedido()[0]).toBe('/api/tecnicos?texto=ana+p%C3%A9rez&activo=true&pagina=1&tamano=20')
    expect(pagina.contenido).toEqual([TECNICO])
  })

  it('obtener y dar de baja usan GET y DELETE sobre /api/tecnicos/{id}', async () => {
    responder(200, TECNICO)
    responder(204)

    expect(await obtenerTecnico('t-1')).toEqual(TECNICO)
    expect(ultimoPedido()).toEqual(['/api/tecnicos/t-1', 'GET', undefined])
    expect(await darDeBajaTecnico('t-1')).toBeUndefined()
    expect(ultimoPedido()).toEqual(['/api/tecnicos/t-1', 'DELETE', undefined])
  })

  it('un 409 llega como ApiError con el código y el mensaje del servidor', async () => {
    responder(409, { codigo: 'EMAIL_DUPLICADO', mensaje: 'Ya existe un usuario con ese email.' })

    await expect(
      crearTecnico({ nombre: 'Ana', email: 'ana@empresa.com', password: 'clave1234' }),
    ).rejects.toMatchObject({ status: 409, error: { codigo: 'EMAIL_DUPLICADO', mensaje: 'Ya existe un usuario con ese email.' } })
  })
})

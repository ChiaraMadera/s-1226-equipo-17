import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  clonarTipoServicio,
  crearTipoServicio,
  darDeBajaTipoServicio,
  editarTipoServicio,
  listarTiposServicio,
  obtenerTipoServicio,
} from './tiposServicioApi'

const TIPO = {
  id: 't-1',
  nombre: 'Mantenimiento preventivo 250 h',
  categoria: { id: 'c-1', nombre: 'Maquinaria pesada' },
  fotosAntesMinimas: 1,
  fotosDespuesMinimas: 1,
  activo: true,
  items: [],
}
const ITEMS = [{ texto: '¿El filtro de aire está limpio?', tipoRespuesta: 'SI_NO' as const, opciones: null, unidad: null, obligatorio: true }]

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

describe('tiposServicioApi (CU-14)', () => {
  beforeEach(() => {
    localStorage.clear()
    fetchFalso = vi.fn()
    vi.stubGlobal('fetch', fetchFalso)
  })
  afterEach(() => vi.unstubAllGlobals())

  it('listar arma la consulta con categoriaId, texto, activo, pagina y tamano', async () => {
    responder(200, { contenido: [], pagina: 0, tamano: 20, totalElementos: 0, totalPaginas: 0 })
    responder(200, { contenido: [], pagina: 1, tamano: 20, totalElementos: 0, totalPaginas: 0 })

    await listarTiposServicio()
    expect(ultimoPedido()[0]).toBe('/api/tipos-servicio?categoriaId=&texto=&activo=true&pagina=0&tamano=20')
    await listarTiposServicio({ categoriaId: 'c-1', texto: 'preventivo 250', activo: false, pagina: 1 })
    expect(ultimoPedido()[0]).toBe('/api/tipos-servicio?categoriaId=c-1&texto=preventivo+250&activo=false&pagina=1&tamano=20')
  })

  it('crear envía la categoría por POST; editar envía por PUT sin categoriaId', async () => {
    responder(201, TIPO)
    responder(200, TIPO)

    const alta = { categoriaId: 'c-1', nombre: 'Mantenimiento', fotosAntesMinimas: 1, fotosDespuesMinimas: 2, items: ITEMS }
    expect(await crearTipoServicio(alta)).toEqual(TIPO)
    expect(ultimoPedido()).toEqual(['/api/tipos-servicio', 'POST', alta])

    const edicion = { nombre: 'Mantenimiento', fotosAntesMinimas: 1, fotosDespuesMinimas: 2, items: ITEMS }
    expect(await editarTipoServicio('t-1', edicion)).toEqual(TIPO)
    expect(ultimoPedido()).toEqual(['/api/tipos-servicio/t-1', 'PUT', edicion])
  })

  it('obtener, dar de baja y clonar usan GET, DELETE y POST /clonaciones', async () => {
    responder(200, TIPO)
    responder(204)
    responder(201, { ...TIPO, id: 't-2' })

    expect(await obtenerTipoServicio('t-1')).toEqual(TIPO)
    expect(ultimoPedido()).toEqual(['/api/tipos-servicio/t-1', 'GET', undefined])
    expect(await darDeBajaTipoServicio('t-1')).toBeUndefined()
    expect(ultimoPedido()).toEqual(['/api/tipos-servicio/t-1', 'DELETE', undefined])
    expect(await clonarTipoServicio('t-1', 'Mantenimiento 500 h')).toEqual({ ...TIPO, id: 't-2' })
    expect(ultimoPedido()).toEqual(['/api/tipos-servicio/t-1/clonaciones', 'POST', { nombre: 'Mantenimiento 500 h' }])
  })

  it('un 409 llega como ApiError con el código y el mensaje del servidor', async () => {
    const mensaje = 'Ya existe un tipo de servicio con ese nombre en la categoría.'
    responder(409, { codigo: 'TIPO_SERVICIO_DUPLICADO', mensaje })

    await expect(clonarTipoServicio('t-1', 'x')).rejects.toMatchObject({
      status: 409,
      error: { codigo: 'TIPO_SERVICIO_DUPLICADO', mensaje },
    })
  })
})

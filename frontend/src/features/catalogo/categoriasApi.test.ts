import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { crearCategoria, darDeBajaCategoria, editarCategoria, listarCategorias, obtenerCategoria } from './categoriasApi'

const CATEGORIA = { id: 'c-1', nombre: 'Maquinaria pesada', activo: true, atributos: [] }
const PEDIDO = {
  nombre: 'Maquinaria pesada',
  atributos: [{ id: null, nombre: 'Horómetro', tipoDato: 'NUMERO' as const, unidad: 'h', opciones: null, obligatorio: true }],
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

describe('categoriasApi (CU-13)', () => {
  beforeEach(() => {
    localStorage.clear()
    fetchFalso = vi.fn()
    vi.stubGlobal('fetch', fetchFalso)
  })
  afterEach(() => vi.unstubAllGlobals())

  it('listar arma la consulta con texto, activo, pagina y tamano', async () => {
    const resumen = { id: 'c-1', nombre: 'Maquinaria pesada', activo: true, cantidadEquipos: 14 }
    responder(200, { contenido: [resumen], pagina: 0, tamano: 20, totalElementos: 1, totalPaginas: 1 })

    const pagina = await listarCategorias({ texto: 'máquina', activo: false })

    expect(ultimoPedido()[0]).toBe('/api/categorias?texto=m%C3%A1quina&activo=false&pagina=0&tamano=20')
    expect(pagina.contenido).toEqual([resumen])
  })

  it('crear envía la categoría por POST y editar por PUT sobre /api/categorias/{id}', async () => {
    responder(201, CATEGORIA)
    responder(200, CATEGORIA)

    expect(await crearCategoria(PEDIDO)).toEqual(CATEGORIA)
    expect(ultimoPedido()).toEqual(['/api/categorias', 'POST', PEDIDO])
    expect(await editarCategoria('c-1', PEDIDO)).toEqual(CATEGORIA)
    expect(ultimoPedido()).toEqual(['/api/categorias/c-1', 'PUT', PEDIDO])
  })

  it('obtener y dar de baja usan GET y DELETE sobre /api/categorias/{id}', async () => {
    responder(200, CATEGORIA)
    responder(204)

    expect(await obtenerCategoria('c-1')).toEqual(CATEGORIA)
    expect(ultimoPedido()).toEqual(['/api/categorias/c-1', 'GET', undefined])
    expect(await darDeBajaCategoria('c-1')).toBeUndefined()
    expect(ultimoPedido()).toEqual(['/api/categorias/c-1', 'DELETE', undefined])
  })

  it('un 409 llega como ApiError con el código y el mensaje del servidor', async () => {
    responder(409, { codigo: 'CATEGORIA_DUPLICADA', mensaje: 'Ya existe una categoría con ese nombre.' })

    await expect(crearCategoria(PEDIDO)).rejects.toMatchObject({
      status: 409,
      error: { codigo: 'CATEGORIA_DUPLICADA', mensaje: 'Ya existe una categoría con ese nombre.' },
    })
  })
})

import { vi } from 'vitest'

// API simulada para los tests de pantalla: reemplaza fetch y responde según el método y la URL.

export interface Pedido {
  metodo: string
  url: string
  cuerpo: unknown
}

export interface RespuestaFalsa {
  status: number
  cuerpo?: unknown
}

export function simularApi(responder: (pedido: Pedido) => RespuestaFalsa | Promise<RespuestaFalsa>) {
  const pedidos: Pedido[] = []
  const fetchFalso = vi.fn(async (url: string, opciones: RequestInit = {}) => {
    const pedido: Pedido = {
      metodo: opciones.method ?? 'GET',
      url: String(url),
      cuerpo: opciones.body ? JSON.parse(String(opciones.body)) : undefined,
    }
    pedidos.push(pedido)
    const { status, cuerpo } = await responder(pedido)
    return new Response(cuerpo === undefined ? null : JSON.stringify(cuerpo), {
      status,
      headers: { 'Content-Type': 'application/json' },
    })
  })
  vi.stubGlobal('fetch', fetchFalso)
  return { pedidos }
}

/** Lista paginada como la de la API (CLAUDE.md, "Listas paginadas"). */
export function paginar<T>(elementos: T[], pagina: number, tamano: number) {
  return {
    contenido: elementos.slice(pagina * tamano, (pagina + 1) * tamano),
    pagina,
    tamano,
    totalElementos: elementos.length,
    totalPaginas: Math.ceil(elementos.length / tamano),
  }
}

/** Parámetros de búsqueda de una URL relativa de la API. */
export const parametros = (url: string) => new URL(url, 'http://localhost').searchParams

/** La etiqueta (`<label>`) que envuelve un campo: ahí se muestra su error. */
export const etiquetaDe = (input: HTMLElement) => input.closest('label')!

export interface OpcionesServidorCrud<T> {
  /** Ruta de la colección, por ejemplo `/api/clientes`. */
  ruta: string
  /** Elementos con los que arranca la lista. */
  inicial: T[]
  /** Id que recibe el elemento creado cuando `alGuardar` no indica otra respuesta. */
  idNuevo: string
  /** Cuerpo del 404 para cualquier otro pedido. */
  noEncontrado: { codigo: string; mensaje: string }
  /** Respuesta al alta o la edición; por defecto, 201 con el elemento creado. */
  alGuardar?: (pedido: Pedido) => RespuestaFalsa
}

/**
 * Servidor simulado de un CRUD con baja lógica: lista paginada en `GET {ruta}?…`,
 * `DELETE` saca el elemento de la lista y `POST`/`PUT` lo agrega (o responden el error indicado).
 */
export function servidorCrud<T extends { id: string }>({ ruta, inicial, idNuevo, noEncontrado, alGuardar }: OpcionesServidorCrud<T>) {
  let elementos = [...inicial]
  return simularApi((pedido) => {
    const { metodo, url } = pedido
    if (metodo === 'GET' && url.startsWith(`${ruta}?`)) {
      const p = parametros(url)
      return { status: 200, cuerpo: paginar(elementos, Number(p.get('pagina')), Number(p.get('tamano'))) }
    }
    if (metodo === 'DELETE') {
      const id = decodeURIComponent(url.split('/').at(-1)!)
      elementos = elementos.filter((e) => e.id !== id)
      return { status: 204 }
    }
    if (metodo === 'POST' || metodo === 'PUT') {
      const respuesta = alGuardar?.(pedido) ?? { status: 201, cuerpo: { id: idNuevo, activo: true, ...(pedido.cuerpo as object) } }
      if (respuesta.status < 300) elementos = [...elementos, respuesta.cuerpo as T]
      return respuesta
    }
    return { status: 404, cuerpo: noEncontrado }
  })
}

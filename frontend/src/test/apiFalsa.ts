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

import { describe, expect, it } from 'vitest'
import { paginaEnRango } from './paginaEnRango'

describe('paginaEnRango (CU-05, S7 R3-001/R4-001)', () => {
  it('21 técnicos: tras dar de baja al único de la página 2 vuelve a la página 1 (índice 0)', () => {
    // Quedan 20 técnicos: totalPaginas pasa de 2 a 1 y la página 1 (índice) quedó vacía.
    expect(paginaEnRango(1, 1)).toBe(0)
  })

  it('si la página quedó más allá del final, va a la última válida', () => {
    expect(paginaEnRango(5, 3)).toBe(2)
    expect(paginaEnRango(3, 3)).toBe(2)
  })

  it('sin resultados (totalPaginas 0) no cambia la página', () => {
    expect(paginaEnRango(0, 0)).toBe(0)
  })

  it('una página dentro del rango no cambia', () => {
    expect(paginaEnRango(0, 1)).toBe(0)
    expect(paginaEnRango(1, 2)).toBe(1)
    expect(paginaEnRango(2, 3)).toBe(2)
  })
})

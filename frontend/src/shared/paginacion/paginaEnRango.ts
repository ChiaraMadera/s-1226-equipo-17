// Si la página pedida quedó más allá del final (por ejemplo, tras dar de baja al único elemento
// de la última página), devuelve la última válida. Sin resultados (totalPaginas 0) no cambia.
export function paginaEnRango(pagina: number, totalPaginas: number): number {
  return totalPaginas > 0 && pagina >= totalPaginas ? totalPaginas - 1 : pagina
}

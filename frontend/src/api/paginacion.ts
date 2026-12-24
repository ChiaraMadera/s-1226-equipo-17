// Lista paginada común (CLAUDE.md, "Convenciones de la API").
export interface PaginaResponse<T> {
  contenido: T[]
  pagina: number
  tamano: number
  totalElementos: number
  totalPaginas: number
}

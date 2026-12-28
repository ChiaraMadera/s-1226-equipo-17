// Opciones de una lista, con la misma regla en los datos de una categoría LISTA (CU-13) y en los ítems OPCION
// del checklist (CU-14). Igual que el backend (AtributoValido, ItemChecklistValido).
const MINIMO_OPCIONES = 2
const MAXIMO_OPCIONES = 20
const MAXIMO_OPCION = 60
export const MAXIMO_UNIDAD = 20

export const OPCIONES_LISTA = 'Una lista necesita entre 2 y 20 opciones distintas, de hasta 60 caracteres.'
export const UNIDAD_LARGA = 'La unidad no puede superar 20 caracteres.'

/** Opciones escritas separadas por comas: se recortan y se descartan las vacías. */
export const separarOpciones = (texto: string) =>
  texto
    .split(',')
    .map((o) => o.trim())
    .filter((o) => o.length > 0)

/** De 2 a 20, distintas sin distinguir mayúsculas, de hasta 60 caracteres cada una. */
export const opcionesValidas = (opciones: string[]) =>
  opciones.length >= MINIMO_OPCIONES &&
  opciones.length <= MAXIMO_OPCIONES &&
  opciones.every((o) => o.length <= MAXIMO_OPCION) &&
  new Set(opciones.map((o) => o.toLowerCase())).size === opciones.length

import { rutaEnLista, separarErroresApi, type ErroresFormulario } from './erroresApi'

// Campos de un dato que tienen lugar en el formulario; `id` se muestra en el dato como `atributoId`.
const CAMPOS_DATO: Record<string, string> = {
  nombre: 'nombre',
  tipoDato: 'tipoDato',
  unidad: 'unidad',
  opciones: 'opciones',
  obligatorio: 'obligatorio',
  id: 'atributoId',
}

/** Ruta de react-hook-form para un campo de error de la API (`nombre`, `atributos`, `atributos[n].campo`), o null. */
const rutaFormulario = (campo: string) => (campo === 'nombre' ? 'nombre' : rutaEnLista(campo, 'atributos', CAMPOS_DATO))

export type ErroresCategoria = ErroresFormulario

// 404 CATEGORIA_NO_ENCONTRADA o ATRIBUTO_NO_ENCONTRADO y 409 CATEGORIA_DUPLICADA o ATRIBUTO_TIPO_NO_EDITABLE van arriba.
export const separarErroresCategoria = (e: unknown): ErroresCategoria => separarErroresApi(e, rutaFormulario)

import { rutaEnLista, separarErroresApi, type ErroresFormulario } from './erroresApi'

const CAMPOS = ['categoriaId', 'nombre', 'fotosAntesMinimas', 'fotosDespuesMinimas']
const CAMPOS_ITEM: Record<string, string> = {
  texto: 'texto',
  tipoRespuesta: 'tipoRespuesta',
  opciones: 'opciones',
  unidad: 'unidad',
  obligatorio: 'obligatorio',
}

const rutaFormulario = (campo: string) => (CAMPOS.includes(campo) ? campo : rutaEnLista(campo, 'items', CAMPOS_ITEM))

// 400 en `categoriaId` ("La categoría no se puede cambiar."), `items[n].campo`, etc. van a su campo. 404
// TIPO_SERVICIO_NO_ENCONTRADO o CATEGORIA_NO_ENCONTRADA y 409 TIPO_SERVICIO_DUPLICADO, CATEGORIA_INACTIVA,
// TIPO_SERVICIO_OCUPADO o CATEGORIA_OCUPADA van arriba con su mensaje.
export const separarErroresTipoServicio = (e: unknown): ErroresFormulario => separarErroresApi(e, rutaFormulario)

/** Clonar solo pide el nombre: el resto (404, 409 duplicado o categoría inactiva) va arriba. */
export const separarErroresClonacion = (e: unknown): ErroresFormulario =>
  separarErroresApi(e, (campo) => (campo === 'nombre' ? 'nombre' : null))

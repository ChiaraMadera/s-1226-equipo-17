import { z } from 'zod'
import { MAXIMO_UNIDAD, OPCIONES_LISTA, opcionesValidas, separarOpciones, UNIDAD_LARGA } from './opcionesLista'
import { TIPOS_RESPUESTA, type TipoRespuesta, type TipoServicio, type TipoServicioRequest } from './tiposServicioApi'

// Mismas reglas y mensajes que el backend (CU-14, issue #14); el servidor tiene la última palabra.
export const MAXIMO_ITEMS = 50
const CHECKLIST = 'El checklist necesita entre 1 y 50 ítems.'
const FOTOS_ANTES = 'Las fotos mínimas de antes deben estar entre 1 y 5.'
const FOTOS_DESPUES = 'Las fotos mínimas de después deben estar entre 1 y 5.'

export const ETIQUETAS_RESPUESTA: Record<TipoRespuesta, string> = {
  SI_NO: 'Sí / No',
  OPCION: 'Opción',
  NUMERO: 'Número',
  TEXTO: 'Texto',
}

/** Un ítem tal como se edita: las opciones se escriben separadas por comas. */
export interface ItemFormulario {
  texto: string
  tipoRespuesta: TipoRespuesta
  opciones: string
  unidad: string
  obligatorio: boolean
}

/** Las fotos mínimas se editan como texto (campo numérico) y se envían como enteros. */
export interface DatosTipoServicioFormulario {
  categoriaId: string
  nombre: string
  fotosAntesMinimas: string
  fotosDespuesMinimas: string
  items: ItemFormulario[]
}

export const itemNuevo = (): ItemFormulario => ({ texto: '', tipoRespuesta: 'SI_NO', opciones: '', unidad: '', obligatorio: false })

// Entero de 1 a 5 escrito sin decimales; cualquier otra cosa recibe el mensaje del campo.
const fotos = (mensaje: string) =>
  z
    .string()
    .trim()
    .refine((v) => /^\d+$/.test(v) && Number(v) >= 1 && Number(v) <= 5, mensaje)

// La unidad y las opciones solo se validan en su tipo: en los demás no se envían (ver aTipoServicioRequest).
const item = z
  .object({
    texto: z
      .string()
      .trim()
      .min(1, 'El texto del ítem es obligatorio.')
      .max(200, 'El texto del ítem no puede superar 200 caracteres.'),
    tipoRespuesta: z.enum(TIPOS_RESPUESTA, { message: 'El tipo de respuesta no es válido.' }),
    opciones: z.string(),
    unidad: z.string(),
    obligatorio: z.boolean({ message: 'Indica si el ítem es obligatorio.' }),
  })
  .superRefine((it, ctx) => {
    if (it.tipoRespuesta === 'OPCION' && !opcionesValidas(separarOpciones(it.opciones))) {
      ctx.addIssue({ code: 'custom', path: ['opciones'], message: OPCIONES_LISTA })
    }
    if (it.tipoRespuesta === 'NUMERO' && it.unidad.trim().length > MAXIMO_UNIDAD) {
      ctx.addIssue({ code: 'custom', path: ['unidad'], message: UNIDAD_LARGA })
    }
  })

const comun = {
  nombre: z.string().trim().min(1, 'El nombre es obligatorio.').max(80, 'El nombre no puede superar 80 caracteres.'),
  fotosAntesMinimas: fotos(FOTOS_ANTES),
  fotosDespuesMinimas: fotos(FOTOS_DESPUES),
  items: z.array(item).min(1, CHECKLIST).max(MAXIMO_ITEMS, CHECKLIST),
}

/** Al crear la categoría es obligatoria. */
export const esquemaCrearTipoServicio = z.object({
  categoriaId: z.string().min(1, 'La categoría es obligatoria.'),
  ...comun,
})

/** Al editar la categoría no se cambia ni se envía. */
export const esquemaEditarTipoServicio = z.object({ categoriaId: z.string(), ...comun })

/** Clonar pide solo el nombre del nuevo servicio, con las mismas reglas que al crear. */
export const esquemaClonacion = z.object({ nombre: comun.nombre })
export type DatosClonacion = z.infer<typeof esquemaClonacion>

/** Lo que se envía a la API: unidad solo en NUMERO y opciones solo en OPCION; vacías van como null. */
export function aTipoServicioRequest(valores: DatosTipoServicioFormulario, conCategoria: boolean): TipoServicioRequest {
  const pedido: TipoServicioRequest = {
    nombre: valores.nombre.trim(),
    fotosAntesMinimas: Number(valores.fotosAntesMinimas.trim()),
    fotosDespuesMinimas: Number(valores.fotosDespuesMinimas.trim()),
    items: valores.items.map((it) => {
      const unidad = it.unidad.trim()
      const opciones = separarOpciones(it.opciones)
      return {
        texto: it.texto.trim(),
        tipoRespuesta: it.tipoRespuesta,
        opciones: it.tipoRespuesta === 'OPCION' && opciones.length > 0 ? opciones : null,
        unidad: it.tipoRespuesta === 'NUMERO' && unidad ? unidad : null,
        obligatorio: it.obligatorio,
      }
    }),
  }
  return conCategoria ? { categoriaId: valores.categoriaId, ...pedido } : pedido
}

/** Valores iniciales: al crear, fotos en 1 y un ítem vacío; al editar, los del tipo con sus ítems por posición. */
export function formularioTipoServicioDesde(tipo?: TipoServicio): DatosTipoServicioFormulario {
  if (!tipo) return { categoriaId: '', nombre: '', fotosAntesMinimas: '1', fotosDespuesMinimas: '1', items: [itemNuevo()] }
  return {
    categoriaId: tipo.categoria.id,
    nombre: tipo.nombre,
    fotosAntesMinimas: String(tipo.fotosAntesMinimas),
    fotosDespuesMinimas: String(tipo.fotosDespuesMinimas),
    items: [...tipo.items]
      .sort((a, b) => a.posicion - b.posicion)
      .map((it) => ({
        texto: it.texto,
        tipoRespuesta: it.tipoRespuesta,
        opciones: (it.opciones ?? []).join(', '),
        unidad: it.unidad ?? '',
        obligatorio: it.obligatorio,
      })),
  }
}

import { z } from 'zod'
import { TIPOS_DATO, type Categoria, type CategoriaRequest, type TipoDato } from './categoriasApi'

// Mismas reglas y mensajes que el backend (CU-13, issue #13); el servidor tiene la última palabra.
export const MAXIMO_DATOS = 15
const MINIMO_OPCIONES = 2
const MAXIMO_OPCIONES = 20
const MAXIMO_OPCION = 60
const MAXIMO_UNIDAD = 20

export const OPCIONES_LISTA = 'Una lista necesita entre 2 y 20 opciones distintas, de hasta 60 caracteres.'
const NOMBRE_REPETIDO = 'Hay dos datos con el mismo nombre.'

export const ETIQUETAS_TIPO: Record<TipoDato, string> = { TEXTO: 'Texto', NUMERO: 'Número', FECHA: 'Fecha', LISTA: 'Lista' }

/**
 * Un dato tal como se edita en el formulario. `atributoId` es el id del dato ya creado (null si es nuevo): no se
 * llama `id` porque `useFieldArray` usa ese nombre para sus claves. Las opciones se escriben separadas por comas.
 */
export interface DatoFormulario {
  atributoId: string | null
  nombre: string
  tipoDato: TipoDato
  unidad: string
  opciones: string
  obligatorio: boolean
}

export interface DatosCategoriaFormulario {
  nombre: string
  atributos: DatoFormulario[]
}

export const datoNuevo = (): DatoFormulario => ({
  atributoId: null,
  nombre: '',
  tipoDato: 'TEXTO',
  unidad: '',
  opciones: '',
  obligatorio: false,
})

/** Opciones escritas separadas por comas: se recortan y se descartan las vacías. */
export const separarOpciones = (texto: string) =>
  texto
    .split(',')
    .map((o) => o.trim())
    .filter((o) => o.length > 0)

// Mismo criterio que el backend: de 2 a 20, distintas sin distinguir mayúsculas, de hasta 60 caracteres.
const opcionesValidas = (opciones: string[]) =>
  opciones.length >= MINIMO_OPCIONES &&
  opciones.length <= MAXIMO_OPCIONES &&
  opciones.every((o) => o.length <= MAXIMO_OPCION) &&
  new Set(opciones.map((o) => o.toLowerCase())).size === opciones.length

const nombreDato = z
  .string()
  .trim()
  .min(1, 'El nombre del dato es obligatorio.')
  .max(80, 'El nombre del dato no puede superar 80 caracteres.')

// La unidad y las opciones solo se validan en su tipo: en los demás no se envían (ver aCategoriaRequest).
const dato = z
  .object({
    atributoId: z.string().nullable(),
    nombre: nombreDato,
    tipoDato: z.enum(TIPOS_DATO, { message: 'El tipo de dato no es válido.' }),
    unidad: z.string(),
    opciones: z.string(),
    obligatorio: z.boolean({ message: 'Indica si el dato es obligatorio.' }),
  })
  .superRefine((d, ctx) => {
    if (d.tipoDato === 'LISTA' && !opcionesValidas(separarOpciones(d.opciones))) {
      ctx.addIssue({ code: 'custom', path: ['opciones'], message: OPCIONES_LISTA })
    }
    if (d.tipoDato === 'NUMERO' && d.unidad.trim().length > MAXIMO_UNIDAD) {
      ctx.addIssue({ code: 'custom', path: ['unidad'], message: 'La unidad no puede superar 20 caracteres.' })
    }
  })

// El nombre repetido (sin distinguir mayúsculas) se informa en el dato que repite a uno anterior, como el backend.
// Los nombres vacíos o demasiado largos no se comparan: ya tienen su propio mensaje.
const atributos = z
  .array(dato)
  .max(MAXIMO_DATOS, 'Una categoría admite hasta 15 datos.')
  .superRefine((lista, ctx) => {
    const vistos = new Set<string>()
    lista.forEach((d, i) => {
      const nombre = d.nombre.trim()
      if (nombre.length === 0 || nombre.length > 80) return
      const clave = nombre.toLowerCase()
      if (vistos.has(clave)) ctx.addIssue({ code: 'custom', path: [i, 'nombre'], message: NOMBRE_REPETIDO })
      vistos.add(clave)
    })
  })

export const esquemaCategoria = z.object({
  nombre: z.string().trim().min(1, 'El nombre es obligatorio.').max(80, 'El nombre no puede superar 80 caracteres.'),
  atributos,
})

/** Lo que se envía a la API: la unidad solo en NUMERO y las opciones solo en LISTA; vacías van como null. */
export function aCategoriaRequest({ nombre, atributos }: DatosCategoriaFormulario): CategoriaRequest {
  return {
    nombre: nombre.trim(),
    atributos: atributos.map((d) => {
      const unidad = d.unidad.trim()
      const opciones = separarOpciones(d.opciones)
      return {
        id: d.atributoId,
        nombre: d.nombre.trim(),
        tipoDato: d.tipoDato,
        unidad: d.tipoDato === 'NUMERO' && unidad ? unidad : null,
        opciones: d.tipoDato === 'LISTA' && opciones.length > 0 ? opciones : null,
        obligatorio: d.obligatorio,
      }
    }),
  }
}

/** Valores iniciales del formulario: vacío al crear; al editar, los datos activos en su orden. */
export function formularioDesde(categoria?: Categoria): DatosCategoriaFormulario {
  if (!categoria) return { nombre: '', atributos: [] }
  return {
    nombre: categoria.nombre,
    atributos: [...categoria.atributos]
      .sort((a, b) => a.posicion - b.posicion)
      .map((a) => ({
        atributoId: a.id,
        nombre: a.nombre,
        tipoDato: a.tipoDato,
        unidad: a.unidad ?? '',
        opciones: (a.opciones ?? []).join(', '),
        obligatorio: a.obligatorio,
      })),
  }
}

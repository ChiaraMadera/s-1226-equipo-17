import { z } from 'zod'
import type { Atributo } from '../catalogo/categoriasApi'
import { obligatorio } from '../clientes/esquemaSede'
import type { Equipo, EquipoRequest, ValorDato } from './equiposApi'

// Mismas reglas y mensajes que el backend (CU-04, issue #4: EquipoRequest, CodigoValido, DatosDeEquipo); el servidor
// tiene la última palabra (por ejemplo, el código único y las mayúsculas se resuelven allá).

const MAXIMO_CODIGO = 40
const MAXIMO_OPCIONAL = 80
const MAXIMO_TEXTO = 200
const MAXIMO_DECIMALES = 3
const MAXIMO_ENTEROS = 9

/**
 * Valores del formulario, todos como texto. `atributos`: clave = id del dato de la categoría. Al cambiar de categoría
 * quedan los valores de la anterior, pero solo se validan y envían los de la categoría elegida.
 */
export interface DatosEquipoFormulario {
  codigo: string
  nombre: string
  categoriaId: string
  marca: string
  modelo: string
  numeroSerie: string
  atributos: Record<string, string | undefined>
}

// El backend recorta el código con String.trim() de Java: solo los caracteres de control y el espacio común.
function recortarComoJava(texto: string): string {
  let inicio = 0
  let fin = texto.length
  while (inicio < fin && texto.charCodeAt(inicio) <= 0x20) inicio++
  while (fin > inicio && texto.charCodeAt(fin - 1) <= 0x20) fin--
  return texto.slice(inicio, fin)
}
// Espacios (también los no separables y los Unicode) y caracteres de ancho cero, como CodigoValido.
const ESPACIO = /[\s\u200B-\u200D\u2060\uFEFF]/

function mensajeCodigo(valor: string): string | null {
  const codigo = recortarComoJava(valor)
  if (codigo.trim() === '') return 'El código es obligatorio.'
  if (codigo.length > MAXIMO_CODIGO) return 'El código no puede superar 40 caracteres.'
  if (ESPACIO.test(codigo)) return 'El código no puede tener espacios.'
  return null
}

const opcional = (mensaje: string) =>
  z.string().refine((valor) => valor.trim().length <= MAXIMO_OPCIONAL, { message: mensaje })

const NUMERO = /^([+-]?)(\d+)(?:[.,](\d+))?$/

/**
 * Número con hasta 3 decimales y 9 dígitos enteros; los ceros a la izquierda y los decimales en cero no cuentan.
 * Acepta coma o punto decimal. Devuelve null si no es válido.
 */
export function leerNumero(texto: string): number | null {
  const partes = NUMERO.exec(texto.trim())
  if (!partes) return null
  const [, signo, enteros, decimales = ''] = partes
  const enterosSinCeros = enteros.replace(/^0+/, '')
  const decimalesSinCeros = decimales.replace(/0+$/, '')
  if (enterosSinCeros.length > MAXIMO_ENTEROS || decimalesSinCeros.length > MAXIMO_DECIMALES) return null
  return Number(`${signo}${enteros}.${decimales || '0'}`)
}

/** AAAA-MM-DD y una fecha que existe (2019-02-30 no). */
function fechaValida(texto: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(texto)) return false
  const [anio, mes, dia] = texto.split('-').map(Number)
  const fecha = new Date(Date.UTC(anio, mes - 1, dia))
  return fecha.getUTCFullYear() === anio && fecha.getUTCMonth() === mes - 1 && fecha.getUTCDate() === dia
}

/** El mensaje del issue para un valor que no cumple su tipo, o null si es válido. El valor ya viene recortado. */
function mensajeDato(dato: Atributo, valor: string): string | null {
  const nombre = `'${dato.nombre}'`
  switch (dato.tipoDato) {
    case 'TEXTO':
      return valor.length <= MAXIMO_TEXTO ? null : `El dato ${nombre} no puede superar 200 caracteres.`
    case 'NUMERO':
      return leerNumero(valor) !== null ? null : `El dato ${nombre} debe ser un número válido.`
    case 'FECHA':
      return fechaValida(valor) ? null : `El dato ${nombre} debe ser una fecha válida.`
    case 'LISTA':
      return dato.opciones?.includes(valor) ? null : `El dato ${nombre} tiene una opción no válida.`
  }
}

/**
 * Esquema del formulario para los datos activos de la categoría elegida. Al editar, la categoría no se valida: no se
 * puede cambiar y no se envía.
 */
export function esquemaEquipo(datos: Atributo[], editando: boolean) {
  // Cada regla va en su campo (no en el objeto) para que todos los errores se muestren juntos.
  return z.object({
    codigo: z.string().superRefine((valor, ctx) => {
      const mensaje = mensajeCodigo(valor)
      if (mensaje) ctx.addIssue({ code: 'custom', message: mensaje })
    }),
    nombre: obligatorio('El nombre es obligatorio.', 120, 'El nombre no puede superar 120 caracteres.'),
    categoriaId: z.string().refine((valor) => editando || valor !== '', { message: 'La categoría es obligatoria.' }),
    marca: opcional('La marca no puede superar 80 caracteres.'),
    modelo: opcional('El modelo no puede superar 80 caracteres.'),
    numeroSerie: opcional('El número de serie no puede superar 80 caracteres.'),
    atributos: z.record(z.string(), z.string().optional()).superRefine((atributos, ctx) => {
      for (const dato of datos) {
        const valor = (atributos[dato.id] ?? '').trim()
        const mensaje =
          valor === '' ? (dato.obligatorio ? `El dato '${dato.nombre}' es obligatorio.` : null) : mensajeDato(dato, valor)
        if (mensaje) ctx.addIssue({ code: 'custom', path: [dato.id], message: mensaje })
      }
    }),
  })
}

const textoOpcional = (valor: string) => valor.trim() || null

/** El valor de un dato tal como lo espera la API: número en NUMERO, texto recortado en el resto, null si está vacío. */
function valorDato(dato: Atributo, texto: string | undefined): ValorDato {
  const valor = (texto ?? '').trim()
  if (valor === '') return null
  return dato.tipoDato === 'NUMERO' ? leerNumero(valor) : valor
}

/** Lo que se envía a la API: solo los datos de la categoría, todos (vacíos como null). La categoría, solo al crear. */
export function aEquipoRequest(valores: DatosEquipoFormulario, datos: Atributo[], editando: boolean): EquipoRequest {
  return {
    codigo: recortarComoJava(valores.codigo),
    nombre: valores.nombre.trim(),
    ...(editando ? {} : { categoriaId: valores.categoriaId }),
    marca: textoOpcional(valores.marca),
    modelo: textoOpcional(valores.modelo),
    numeroSerie: textoOpcional(valores.numeroSerie),
    atributos: Object.fromEntries(datos.map((d) => [d.id, valorDato(d, valores.atributos[d.id])])),
  }
}

/** Valores iniciales: vacío al crear; al editar, los del equipo como texto. */
export function formularioDesde(equipo?: Equipo): DatosEquipoFormulario {
  if (!equipo) return { codigo: '', nombre: '', categoriaId: '', marca: '', modelo: '', numeroSerie: '', atributos: {} }
  return {
    codigo: equipo.codigo,
    nombre: equipo.nombre,
    categoriaId: equipo.categoria.id,
    marca: equipo.marca ?? '',
    modelo: equipo.modelo ?? '',
    numeroSerie: equipo.numeroSerie ?? '',
    atributos: Object.fromEntries(equipo.atributos.map((a) => [a.atributoId, a.valor === null ? '' : String(a.valor)])),
  }
}

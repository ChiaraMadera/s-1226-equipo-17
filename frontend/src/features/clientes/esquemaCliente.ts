import { z } from 'zod'
import { obligatorio, TELEFONO } from './esquemaSede'

// Mismas reglas y mensajes que el backend (CU-02); el servidor tiene la última palabra.
export const MAXIMO_NOMBRE_CLIENTE = 160
const MAXIMO_EMAIL = 160

const emailValido = (valor: string) => valor.length <= MAXIMO_EMAIL && z.email().safeParse(valor).success

// Opcional: vacío o en blanco equivale a ausente y viaja como null, así el PUT lo reemplaza (lo borra).
// Como el backend (S6 A), un valor con texto se recorta antes de validarlo y se envía recortado.
const opcional = (esValido: (valor: string) => boolean, mensaje: string) =>
  z
    .string()
    .trim()
    .optional()
    .superRefine((valor, ctx) => {
      if (valor && !esValido(valor)) ctx.addIssue({ code: 'custom', message: mensaje })
    })
    .transform((valor) => valor || null)

export const esquemaCliente = z.object({
  nombre: obligatorio(
    'El nombre es obligatorio.',
    MAXIMO_NOMBRE_CLIENTE,
    `El nombre no puede superar ${MAXIMO_NOMBRE_CLIENTE} caracteres.`,
  ),
  email: opcional(emailValido, 'El email no es válido.'),
  telefono: opcional((v) => TELEFONO.test(v), 'El teléfono no es válido.'),
})

/** Valores del formulario (lo que escribe el usuario). */
export type DatosClienteFormulario = z.input<typeof esquemaCliente>
/** Datos validados que se envían: los opcionales vacíos quedan en null. */
export type DatosCliente = z.output<typeof esquemaCliente>

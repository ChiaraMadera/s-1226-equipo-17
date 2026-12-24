import { z } from 'zod'

// Mismas reglas y mensajes que el backend (CU-03); el servidor tiene la última palabra.
// Como el backend (CU-02 S6 A), los textos se recortan antes de validar y se envían recortados.
// Un valor vacío o en blanco recibe solo el mensaje de obligatorio, nunca dos mensajes.
export const obligatorio = (mensajeObligatorio: string, maximo: number, mensajeMaximo: string) =>
  z.string({ error: mensajeObligatorio }).trim().superRefine((valor, ctx) => {
    if (valor === '') ctx.addIssue({ code: 'custom', message: mensajeObligatorio })
    else if (valor.length > maximo) ctx.addIssue({ code: 'custom', message: mensajeMaximo })
  })

// Opcional: se recorta; un texto vacío o en blanco equivale a no enviarlo.
const opcional = (esValido: (valor: string) => boolean, mensaje: string) =>
  z
    .string()
    .trim()
    .optional()
    .superRefine((valor, ctx) => {
      if (valor && !esValido(valor)) ctx.addIssue({ code: 'custom', message: mensaje })
    })
    .transform((valor) => (valor === '' ? undefined : valor))

// Teléfono (CU-02 y CU-03): de 6 a 40 caracteres, solo dígitos, espacios, + - ( ).
export const TELEFONO = /^[0-9 +\-()]{6,40}$/

export const esquemaSede = z.object({
  nombre: obligatorio('El nombre es obligatorio.', 120, 'El nombre no puede superar 120 caracteres.'),
  direccion: obligatorio('La dirección es obligatoria.', 240, 'La dirección no puede superar 240 caracteres.'),
  contactoNombre: opcional((v) => v.length <= 120, 'El nombre de contacto no puede superar 120 caracteres.'),
  contactoTelefono: opcional((v) => TELEFONO.test(v), 'El teléfono de contacto no es válido.'),
})

/** Valores del formulario (lo que escribe el usuario). */
export type DatosSedeFormulario = z.input<typeof esquemaSede>
/** Datos validados que se envían: los opcionales vacíos quedan como `undefined`. */
export type DatosSede = z.output<typeof esquemaSede>

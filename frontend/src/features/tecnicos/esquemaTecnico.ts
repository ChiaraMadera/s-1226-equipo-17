import { z } from 'zod'

// Mismas reglas y mensajes que el backend (CU-05, S1); el servidor tiene la última palabra.
export const MINIMO_CARACTERES_PASSWORD = 8
export const MAXIMO_CARACTERES_PASSWORD = 72
// BCrypt solo usa 72 bytes: además de los caracteres se cuentan los bytes UTF-8 ('ñ' ocupa 2).
const MAXIMO_BYTES_PASSWORD = 72

const PASSWORD_OBLIGATORIA = 'La contraseña es obligatoria.'
const REGLA_PASSWORD = `La contraseña debe tener entre ${MINIMO_CARACTERES_PASSWORD} y ${MAXIMO_CARACTERES_PASSWORD} caracteres, con letras y números.`
const bytesUtf8 = (texto: string) => new TextEncoder().encode(texto).length

// Igual que el backend: cuenta caracteres reales (code points), letras de cualquier idioma
// y solo dígitos decimales ("²" o "½" no cuentan como número).
const passwordValida = (p: string) => {
  const largo = [...p].length
  return (
    largo >= MINIMO_CARACTERES_PASSWORD &&
    largo <= MAXIMO_CARACTERES_PASSWORD &&
    bytesUtf8(p) <= MAXIMO_BYTES_PASSWORD &&
    /\p{L}/u.test(p) &&
    /\p{Nd}/u.test(p)
  )
}

const nombre = z
  .string()
  .trim()
  .min(1, 'El nombre es obligatorio.')
  .max(120, 'El nombre no puede superar 120 caracteres.')

const email = z
  .string()
  .trim()
  .min(1, 'El email es obligatorio.')
  .max(160, 'El email no es válido.')
  .pipe(z.email('El email no es válido.'))

// Un campo en blanco recibe un solo mensaje: el de obligatorio.
const passwordAlCrear = z.string().superRefine((p, ctx) => {
  if (p.trim().length === 0) ctx.addIssue({ code: 'custom', message: PASSWORD_OBLIGATORIA })
  else if (!passwordValida(p)) ctx.addIssue({ code: 'custom', message: REGLA_PASSWORD })
})

// Al editar es opcional: vacía significa "conservar la actual".
const passwordAlEditar = z.string().refine((p) => p === '' || passwordValida(p), REGLA_PASSWORD)

export const esquemaCrearTecnico = z.object({ nombre, email, password: passwordAlCrear })
export const esquemaEditarTecnico = z.object({ nombre, email, password: passwordAlEditar })

export type DatosTecnico = z.infer<typeof esquemaCrearTecnico>

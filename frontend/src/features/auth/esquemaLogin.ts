import { z } from 'zod'

// BCrypt solo usa 72 bytes: el backend cuenta bytes UTF-8, no caracteres ('ñ' ocupa 2).
const MAXIMO_BYTES_PASSWORD = 72
const bytesUtf8 = (texto: string) => new TextEncoder().encode(texto).length

// Mismas reglas que el backend (CU-01); el servidor tiene la última palabra.
export const esquemaLogin = z.object({
  email: z
    .string()
    .trim()
    .min(1, 'El email es obligatorio.')
    .max(160, 'El email no es válido.')
    .pipe(z.email('El email no es válido.')),
  password: z
    .string()
    .min(1, 'La contraseña es obligatoria.')
    .refine((p) => bytesUtf8(p) <= MAXIMO_BYTES_PASSWORD, 'La contraseña es obligatoria.'),
})

export type DatosLogin = z.infer<typeof esquemaLogin>

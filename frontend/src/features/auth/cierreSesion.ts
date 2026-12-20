import { db, type FieldFlowDb } from '../../db/db'
import { cantidadPendientes } from '../../sync/cola'
import { cerrarSesion } from './sesion'

// CU-01: cerrar sesión no llama a la API, solo descarta el token.

export async function hayDatosSinSubir(base: FieldFlowDb = db): Promise<boolean> {
  return (await cantidadPendientes(base)) > 0
}

// Con datos sin subir: se descarta el token y los datos quedan en el celular.
export async function cerrarSesionConservandoDatos(): Promise<void> {
  cerrarSesion()
}

// Sin datos sin subir: se descarta el token y se borran los datos locales.
// Se vuelve a verificar dentro de la transacción para no borrar algo encolado a último momento.
export async function cerrarSesionSinPendientes(base: FieldFlowDb = db): Promise<void> {
  await base.transaction('rw', base.ordenes, base.cola, async () => {
    if ((await base.cola.count()) > 0) return
    await base.ordenes.clear()
  })
  cerrarSesion()
}

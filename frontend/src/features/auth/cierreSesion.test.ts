import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { db, FieldFlowDb } from '../../db/db'
import { encolar } from '../../sync/cola'
import { cerrarSesionConservandoDatos, cerrarSesionSinPendientes, hayDatosSinSubir } from './cierreSesion'
import { guardarSesion, leerSesion } from './sesion'

const CLAVE_SESION = 'fieldflow.sesion'

describe('cierre de sesión (CU-01)', () => {
  let base: FieldFlowDb

  // cerrarSesionConservandoDatos no recibe base: usa la `db` por defecto, así que ese test afirma sobre ella.
  const vaciarDbPorDefecto = () => db.transaction('rw', db.ordenes, db.cola, () => Promise.all([db.ordenes.clear(), db.cola.clear()]))

  beforeEach(async () => {
    base = new FieldFlowDb(`test-${crypto.randomUUID()}`)
    await vaciarDbPorDefecto()
    localStorage.clear()
    guardarSesion({
      token: 'token',
      expiraEn: '2099-01-01T00:00:00Z',
      usuario: { id: 'u-1', nombre: 'Ana', email: 'ana@empresa.com', rol: 'TECNICO' },
    })
  })

  afterEach(async () => {
    await base.delete()
    await vaciarDbPorDefecto()
  })

  const otDescargada = (destino: FieldFlowDb = base) =>
    destino.ordenes.add({ id: 'ot-1', numero: 1, datos: {}, estadoLocal: 'SINCRONIZADA', descargadaEn: new Date().toISOString() })

  const sesionBorrada = () => {
    expect(localStorage.getItem(CLAVE_SESION)).toBeNull()
    expect(leerSesion()).toBeNull()
  }

  it('sin acciones en la cola no hay datos sin subir', async () => {
    await otDescargada()
    expect(await hayDatosSinSubir(base)).toBe(false)
  })

  it('con acciones en la cola hay datos sin subir', async () => {
    await encolar('ot-1', 'FINALIZACION', {}, base)
    expect(await hayDatosSinSubir(base)).toBe(true)
  })

  it('al confirmar el cierre con datos sin subir, se borra la sesión y los datos siguen en el celular', async () => {
    await otDescargada(db)
    await encolar('ot-1', 'FINALIZACION', {}, db)
    expect(localStorage.getItem(CLAVE_SESION)).not.toBeNull()

    await cerrarSesionConservandoDatos()

    sesionBorrada()
    expect(await db.cola.count()).toBe(1)
    expect(await db.ordenes.count()).toBe(1)
  })

  it('sin datos pendientes, cerrar sesión borra la sesión y los datos locales', async () => {
    await otDescargada()
    expect(localStorage.getItem(CLAVE_SESION)).not.toBeNull()

    await cerrarSesionSinPendientes(base)

    sesionBorrada()
    expect(await base.ordenes.count()).toBe(0)
    expect(await base.cola.count()).toBe(0)
  })

  it('si aparecieron pendientes, el cierre sin pendientes borra la sesión pero no los datos', async () => {
    await otDescargada()
    await encolar('ot-1', 'RESPUESTAS', {}, base)

    await cerrarSesionSinPendientes(base)

    sesionBorrada()
    expect(await base.cola.count()).toBe(1)
    expect(await base.ordenes.count()).toBe(1)
  })
})

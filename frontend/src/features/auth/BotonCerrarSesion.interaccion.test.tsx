// @vitest-environment jsdom
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { db } from '../../db/db'
import { encolar } from '../../sync/cola'
import { BotonCerrarSesion } from './BotonCerrarSesion'
import { guardarSesion, leerSesion } from './sesion'

const ADVERTENCIA =
  'Tienes datos sin subir. Si cierras sesión ahora, quedarán guardados en este celular hasta que vuelvas a entrar.'

// El botón usa la base por defecto: se vacía antes y después de cada test.
const vaciarDb = () => db.transaction('rw', db.ordenes, db.cola, () => Promise.all([db.ordenes.clear(), db.cola.clear()]))

const renderizar = () =>
  render(
    <MemoryRouter initialEntries={['/tecnico/mis-ot']}>
      <Routes>
        <Route
          path="/tecnico/mis-ot"
          element={
            <>
              <BotonCerrarSesion />
              <h1>Mis OT</h1>
            </>
          }
        />
        <Route path="/login" element={<h1>Iniciar sesión</h1>} />
      </Routes>
    </MemoryRouter>,
  )

describe('BotonCerrarSesion: interacción (CU-01)', () => {
  beforeEach(async () => {
    await vaciarDb()
    localStorage.clear()
    guardarSesion({
      token: 'token',
      expiraEn: '2099-01-01T00:00:00Z',
      usuario: { id: 'u-1', nombre: 'Ana Pérez', email: 'ana@empresa.com', rol: 'TECNICO' },
    })
  })
  afterEach(async () => {
    await vaciarDb()
    localStorage.clear()
  })

  it('con datos sin subir muestra la advertencia exacta y "Cancelar" mantiene la sesión', async () => {
    await encolar('ot-1', 'FINALIZACION', {})
    const usuario = userEvent.setup()
    renderizar()

    await usuario.click(screen.getByRole('button', { name: 'Cerrar sesión' }))

    const dialogo = await screen.findByRole('alertdialog')
    expect(dialogo).toHaveTextContent(ADVERTENCIA)
    expect(within(dialogo).getByRole('button', { name: 'Cerrar sesión' })).toBeInTheDocument()

    await usuario.click(within(dialogo).getByRole('button', { name: 'Cancelar' }))

    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Mis OT' })).toBeInTheDocument()
    expect(leerSesion()).not.toBeNull()
    expect(await db.cola.count()).toBe(1)
  })

  it('con datos sin subir, confirmar cierra la sesión y los datos siguen en el celular', async () => {
    await encolar('ot-1', 'FINALIZACION', {})
    const usuario = userEvent.setup()
    renderizar()

    await usuario.click(screen.getByRole('button', { name: 'Cerrar sesión' }))
    await usuario.click(within(await screen.findByRole('alertdialog')).getByRole('button', { name: 'Cerrar sesión' }))

    expect(await screen.findByRole('heading', { name: 'Iniciar sesión' })).toBeInTheDocument()
    expect(leerSesion()).toBeNull()
    expect(await db.cola.count()).toBe(1)
  })

  it('sin datos pendientes cierra la sesión sin advertencia', async () => {
    await db.ordenes.add({ id: 'ot-1', numero: 1, datos: {}, estadoLocal: 'SINCRONIZADA', descargadaEn: new Date().toISOString() })
    const usuario = userEvent.setup()
    renderizar()

    await usuario.click(screen.getByRole('button', { name: 'Cerrar sesión' }))

    expect(await screen.findByRole('heading', { name: 'Iniciar sesión' })).toBeInTheDocument()
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument()
    expect(leerSesion()).toBeNull()
    expect(await db.ordenes.count()).toBe(0)
  })
})

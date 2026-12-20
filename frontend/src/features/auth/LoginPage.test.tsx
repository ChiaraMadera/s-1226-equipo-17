import { renderToString } from 'react-dom/server'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { LoginPage } from './LoginPage'
import { guardarSesion } from './sesion'

// Vitest corre en Node sin DOM: se renderiza a HTML. <Navigate> no produce marcado (navega en un efecto),
// así que con sesión válida la salida no trae el formulario.
const renderizarLogin = () =>
  renderToString(
    <MemoryRouter initialEntries={['/login']}>
      <LoginPage />
    </MemoryRouter>,
  )

const guardarSesionQueExpira = (expiraEn: string) =>
  guardarSesion({
    token: 'token',
    expiraEn,
    usuario: { id: 'u-1', nombre: 'Ana', email: 'ana@empresa.com', rol: 'TECNICO' },
  })

describe('LoginPage (CU-01)', () => {
  beforeEach(() => localStorage.clear())
  afterEach(() => localStorage.clear())

  it('con sesión guardada pero vencida muestra el formulario', () => {
    guardarSesionQueExpira(new Date(Date.now() - 60_000).toISOString())

    const html = renderizarLogin()

    expect(html).toContain('<form')
    expect(html).toContain('type="email"')
    expect(html).toContain('Ingresar')
  })

  it('con sesión válida no muestra el formulario (redirige)', () => {
    guardarSesionQueExpira(new Date(Date.now() + 60 * 60_000).toISOString())

    const html = renderizarLogin()

    expect(html).not.toContain('<form')
    expect(html).not.toContain('type="email"')
    expect(html).not.toContain('Ingresar')
  })

  it('sin sesión guardada muestra el formulario', () => {
    expect(renderizarLogin()).toContain('Ingresar')
  })
})

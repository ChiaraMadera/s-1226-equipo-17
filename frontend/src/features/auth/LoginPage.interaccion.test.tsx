// @vitest-environment jsdom
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { simularApi, type RespuestaFalsa } from '../../test/apiFalsa'
import { LoginPage } from './LoginPage'
import type { Rol } from './sesion'

const sesionDe = (rol: Rol) => ({
  token: 'token',
  expiraEn: '2099-01-01T00:00:00Z',
  usuario: { id: 'u-1', nombre: 'Ana Pérez', email: 'ana@empresa.com', rol },
})

const renderizarLogin = () =>
  render(
    <MemoryRouter initialEntries={['/login']}>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/admin/ordenes" element={<h1>Listado de OT</h1>} />
        <Route path="/tecnico/mis-ot" element={<h1>Mis OT</h1>} />
      </Routes>
    </MemoryRouter>,
  )

// El campo y su etiqueta (el mensaje de error se muestra dentro de la etiqueta, bajo el campo).
const campo = (nombre: 'Email' | 'Contraseña') => {
  const input = screen.getByLabelText(nombre)
  return { input, etiqueta: input.closest('label')! }
}

async function ingresar(email: string, password: string) {
  const usuario = userEvent.setup()
  const email_ = campo('Email')
  const password_ = campo('Contraseña')
  if (email) await usuario.type(email_.input, email)
  if (password) await usuario.type(password_.input, password)
  await usuario.click(screen.getByRole('button', { name: 'Ingresar' }))
  return { email: email_, password: password_ }
}

describe('LoginPage: interacción (CU-01)', () => {
  beforeEach(() => localStorage.clear())
  afterEach(() => {
    vi.unstubAllGlobals()
    localStorage.clear()
  })

  it('los errores de validación aparecen bajo cada campo y no se llama a la API', async () => {
    const { pedidos } = simularApi(() => ({ status: 500 }))
    renderizarLogin()

    const { email, password } = await ingresar('', '')

    expect(await within(email.etiqueta).findByText('El email es obligatorio.')).toBeInTheDocument()
    expect(within(password.etiqueta).getByText('La contraseña es obligatoria.')).toBeInTheDocument()
    expect(email.input).toHaveAttribute('aria-invalid', 'true')
    expect(pedidos).toEqual([])
  })

  it('un 400 del servidor muestra el mensaje de cada campo bajo ese campo', async () => {
    simularApi(() => ({
      status: 400,
      cuerpo: { codigo: 'VALIDACION', mensaje: 'Datos inválidos.', campos: { email: 'El email no es válido.' } },
    }))
    renderizarLogin()

    const { email, password } = await ingresar('ana@empresa.com', 'clave1234')

    expect(await within(email.etiqueta).findByText('El email no es válido.')).toBeInTheDocument()
    expect(within(password.etiqueta).queryByRole('alert')).not.toBeInTheDocument()
  })

  it('el 401 aparece sobre el formulario con "Email o contraseña incorrectos."', async () => {
    simularApi(() => ({
      status: 401,
      cuerpo: { codigo: 'CREDENCIALES_INVALIDAS', mensaje: 'Email o contraseña incorrectos.' },
    }))
    renderizarLogin()

    const { email, password } = await ingresar('ana@empresa.com', 'mala1234')

    const aviso = await screen.findByText('Email o contraseña incorrectos.')
    expect(aviso).toHaveAttribute('role', 'alert')
    // Arriba de los campos, fuera de sus etiquetas.
    expect(aviso.compareDocumentPosition(email.input) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(email.etiqueta).not.toContainElement(aviso)
    expect(password.etiqueta).not.toContainElement(aviso)
    expect(screen.getByRole('heading', { name: 'Iniciar sesión' })).toBeInTheDocument()
  })

  it('"Ingresar" se deshabilita mientras espera la respuesta', async () => {
    let responder!: (respuesta: RespuestaFalsa) => void
    simularApi(() => new Promise<RespuestaFalsa>((r) => (responder = r)))
    renderizarLogin()

    await ingresar('ana@empresa.com', 'clave1234')

    expect(screen.getByRole('button', { name: 'Ingresar' })).toBeDisabled()
    responder({ status: 200, cuerpo: sesionDe('TECNICO') })
    expect(await screen.findByRole('heading', { name: 'Mis OT' })).toBeInTheDocument()
  })

  it('con rol ADMIN redirige al listado de OT', async () => {
    const { pedidos } = simularApi(() => ({ status: 200, cuerpo: sesionDe('ADMIN') }))
    renderizarLogin()

    await ingresar('ana@empresa.com', 'clave1234')

    expect(await screen.findByRole('heading', { name: 'Listado de OT' })).toBeInTheDocument()
    expect(pedidos).toEqual([
      { metodo: 'POST', url: '/api/auth/login', cuerpo: { email: 'ana@empresa.com', password: 'clave1234' } },
    ])
  })

  it('con rol TECNICO redirige a "Mis OT"', async () => {
    simularApi(() => ({ status: 200, cuerpo: sesionDe('TECNICO') }))
    renderizarLogin()

    await ingresar('ana@empresa.com', 'clave1234')

    expect(await screen.findByRole('heading', { name: 'Mis OT' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Ingresar' })).not.toBeInTheDocument()
  })
})

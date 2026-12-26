// @vitest-environment jsdom
import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { crearQueryClient } from '../../app/queryClient'
import { paginar, parametros, simularApi, type Pedido, type RespuestaFalsa } from '../../test/apiFalsa'
import type { Tecnico } from './tecnicosApi'
import { TecnicosPage } from './TecnicosPage'

const tecnico = (n: number, nombre = `Técnico ${String(n).padStart(2, '0')}`): Tecnico => ({
  id: `t-${n}`,
  nombre,
  email: `tecnico${n}@empresa.com`,
  activo: true,
})

// Servidor simulado de /api/tecnicos: lista paginada, baja lógica y alta (o el error indicado).
function servidorTecnicos(inicial: Tecnico[], alGuardar?: (pedido: Pedido) => RespuestaFalsa) {
  let tecnicos = [...inicial]
  return simularApi((pedido) => {
    const { metodo, url } = pedido
    if (metodo === 'GET' && url.startsWith('/api/tecnicos?')) {
      const p = parametros(url)
      return { status: 200, cuerpo: paginar(tecnicos, Number(p.get('pagina')), Number(p.get('tamano'))) }
    }
    if (metodo === 'DELETE') {
      const id = decodeURIComponent(url.split('/').at(-1)!)
      tecnicos = tecnicos.filter((t) => t.id !== id)
      return { status: 204 }
    }
    if (metodo === 'POST' || metodo === 'PUT') {
      const respuesta = alGuardar?.(pedido) ?? { status: 201, cuerpo: { id: 't-nuevo', activo: true, ...(pedido.cuerpo as object) } }
      if (respuesta.status < 300) tecnicos = [...tecnicos, respuesta.cuerpo as Tecnico]
      return respuesta
    }
    return { status: 404, cuerpo: { codigo: 'NO_ENCONTRADO', mensaje: 'No existe.' } }
  })
}

const renderizar = () =>
  render(
    <QueryClientProvider client={crearQueryClient()}>
      <TecnicosPage />
    </QueryClientProvider>,
  )

const etiquetaDe = (input: HTMLElement) => input.closest('label')!

async function completarAlta(usuario: ReturnType<typeof userEvent.setup>) {
  await usuario.click(screen.getByRole('button', { name: 'Nuevo técnico' }))
  const formulario = screen.getByRole('region', { name: 'Nuevo técnico' })
  // La etiqueta de la contraseña también contiene la ayuda: se busca por el comienzo.
  const nombre = within(formulario).getByLabelText('Nombre *')
  const email = within(formulario).getByLabelText('Email *')
  const password = within(formulario).getByLabelText(/^Contraseña \*/)
  await usuario.type(nombre, 'Ana Pérez')
  await usuario.type(email, 'ana@empresa.com')
  await usuario.type(password, 'clave1234')
  await usuario.click(within(formulario).getByRole('button', { name: 'Guardar técnico' }))
  return { formulario, nombre, email, password }
}

describe('TecnicosPage: interacción (CU-05)', () => {
  beforeEach(() => localStorage.clear())
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('un 400 del servidor muestra cada mensaje de `campos` bajo su campo', async () => {
    servidorTecnicos([tecnico(1)], () => ({
      status: 400,
      cuerpo: {
        codigo: 'VALIDACION',
        mensaje: 'Datos inválidos.',
        campos: {
          email: 'El email no es válido.',
          password: 'La contraseña debe tener entre 8 y 72 caracteres, con letras y números.',
        },
      },
    }))
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Técnico 01')

    const { formulario, nombre, email, password } = await completarAlta(usuario)

    expect(await within(etiquetaDe(email)).findByText('El email no es válido.')).toBeInTheDocument()
    expect(
      within(etiquetaDe(password)).getByText('La contraseña debe tener entre 8 y 72 caracteres, con letras y números.'),
    ).toBeInTheDocument()
    expect(within(etiquetaDe(nombre)).queryByRole('alert')).not.toBeInTheDocument()
    expect(within(formulario).queryByText('Datos inválidos.')).not.toBeInTheDocument()
    expect(screen.queryByText('Técnico guardado.')).not.toBeInTheDocument()
  })

  it('un 409 del servidor aparece arriba del formulario', async () => {
    servidorTecnicos([tecnico(1)], () => ({
      status: 409,
      cuerpo: { codigo: 'EMAIL_DUPLICADO', mensaje: 'Ya existe un usuario con ese email.' },
    }))
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Técnico 01')

    const { formulario, nombre, email } = await completarAlta(usuario)

    const aviso = await within(formulario).findByText('Ya existe un usuario con ese email.')
    expect(aviso).toHaveAttribute('role', 'alert')
    expect(aviso.compareDocumentPosition(nombre) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(etiquetaDe(email)).not.toContainElement(aviso)
    expect(screen.queryByText('Técnico guardado.')).not.toBeInTheDocument()
  })

  it('tras guardar muestra "Técnico guardado." y cierra el formulario', async () => {
    const { pedidos } = servidorTecnicos([tecnico(1)])
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Técnico 01')

    await completarAlta(usuario)

    expect(await screen.findByRole('status')).toHaveTextContent('Técnico guardado.')
    expect(screen.queryByRole('region', { name: 'Nuevo técnico' })).not.toBeInTheDocument()
    expect(await screen.findByText('Ana Pérez')).toBeInTheDocument()
    expect(pedidos).toContainEqual({
      metodo: 'POST',
      url: '/api/tecnicos',
      cuerpo: { nombre: 'Ana Pérez', email: 'ana@empresa.com', password: 'clave1234' },
    })
  })

  it('"Dar de baja" pide "¿Dar de baja al técnico {nombre}?" y cancelar no da de baja', async () => {
    const { pedidos } = servidorTecnicos([tecnico(1, 'Diego Ruiz')])
    const confirmar = vi.spyOn(window, 'confirm').mockReturnValue(false)
    const usuario = userEvent.setup()
    renderizar()

    await usuario.click(await screen.findByRole('button', { name: 'Dar de baja a Diego Ruiz' }))

    expect(confirmar).toHaveBeenCalledWith('¿Dar de baja al técnico Diego Ruiz?')
    expect(pedidos.filter((p) => p.metodo === 'DELETE')).toEqual([])
    expect(screen.getByText('Diego Ruiz')).toBeInTheDocument()
  })

  it('al dar de baja al único técnico de la última página vuelve a una página válida', async () => {
    // 21 técnicos: la página 2 tiene solo a "Zoe Último".
    const { pedidos } = servidorTecnicos([...Array.from({ length: 20 }, (_, i) => tecnico(i + 1)), tecnico(21, 'Zoe Último')])
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const usuario = userEvent.setup()
    renderizar()

    await screen.findByText('Página 1 de 2')
    await usuario.click(screen.getByRole('button', { name: 'Siguiente' }))
    await usuario.click(await screen.findByRole('button', { name: 'Dar de baja a Zoe Último' }))

    expect(pedidos).toContainEqual({ metodo: 'DELETE', url: '/api/tecnicos/t-21', cuerpo: undefined })
    expect(await screen.findByText('Técnico 01')).toBeInTheDocument()
    expect(screen.getByText('Técnico 20')).toBeInTheDocument()
    expect(screen.queryByText('Zoe Último')).not.toBeInTheDocument()
    expect(screen.queryByText('No hay técnicos para mostrar.')).not.toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Paginación' })).not.toBeInTheDocument()
  })
})

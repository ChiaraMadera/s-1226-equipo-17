import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { renderToString } from 'react-dom/server'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { ClientesPage } from './ClientesPage'
import { confirmacionBajaCliente, MENSAJE_CLIENTE_GUARDADO } from './textosCliente'
import { claveClientes } from './useClientes'

// Vitest corre en Node sin DOM: se renderiza a HTML con la lista ya cargada en la caché.
const PAGINA = {
  contenido: [
    { id: 'c-1', nombre: 'Frigorífico Sur', email: 'compras@frigosur.com', telefono: '+54 11 5555-0000', activo: true },
    { id: 'c-2', nombre: 'Clínica del Parque', email: null, telefono: '+54 351 444-2020', activo: true },
  ],
  pagina: 0,
  tamano: 20,
  totalElementos: 2,
  totalPaginas: 1,
}

const renderizar = (cargar: boolean) => {
  const queryClient = new QueryClient()
  if (cargar) queryClient.setQueryData(claveClientes({ texto: '', pagina: 0, tamano: 20 }), PAGINA)
  return renderToString(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter>
        <ClientesPage />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('ClientesPage (CU-02)', () => {
  it('muestra el buscador, las columnas nombre, email y teléfono y los botones del issue', () => {
    const html = renderizar(true)

    expect(html).toContain('<h1 style="margin:0">Clientes</h1>')
    expect(html).toMatch(/<button type="button"[^>]*>Nuevo cliente<\/button>/)
    expect(html).toContain('type="search"')
    for (const columna of ['Nombre', 'Email', 'Teléfono']) expect(html).toContain(`<th scope="col">${columna}</th>`)
    expect(html).toContain('compras@frigosur.com')
    expect(html).toContain('+54 11 5555-0000')
    expect(html).toContain('<td>—</td>')
    expect(html).toContain('aria-label="Editar a Frigorífico Sur"')
    expect(html).toContain('aria-label="Dar de baja a Frigorífico Sur"')
  })

  it('el nombre abre el detalle del cliente con sus sedes', () => {
    expect(renderizar(true)).toMatch(/<a [^>]*href="\/admin\/clientes\/c-1"[^>]*>Frigorífico Sur<\/a>/)
  })

  it('mientras carga muestra el aviso de carga', () => {
    expect(renderizar(false)).toContain('Cargando clientes…')
  })

  it('usa los textos exactos del issue', () => {
    expect(confirmacionBajaCliente('Frigorífico Sur')).toBe('¿Dar de baja a Frigorífico Sur? Sus OT anteriores se conservan.')
    expect(MENSAJE_CLIENTE_GUARDADO).toBe('Cliente guardado.')
  })
})

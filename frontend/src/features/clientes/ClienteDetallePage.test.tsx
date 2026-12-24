import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { Children, isValidElement, type ReactElement, type ReactNode } from 'react'
import { renderToString } from 'react-dom/server'
import { MemoryRouter, Route, Routes } from 'react-router'
import { describe, expect, it } from 'vitest'
import type { Cliente } from './clientesApi'
import { ClienteDetallePage } from './ClienteDetallePage'
import { SedesCliente } from './SedesCliente'
import { claveCliente } from './useClientes'
import { claveSedes } from './useSedes'

// Vitest corre en Node sin DOM: se renderiza a HTML con el cliente y sus sedes ya en la caché.
const CLIENTE: Cliente = { id: 'c-1', nombre: 'Frigorífico Sur', email: 'compras@frigosur.com', telefono: null, activo: true }
const SEDES = {
  contenido: [
    {
      id: 's-1',
      clienteId: 'c-1',
      nombre: 'Planta Quilmes',
      direccion: 'Av. Calchaquí 1200, Quilmes',
      contactoNombre: 'Marcos Díaz',
      contactoTelefono: '+54 11 4444-1111',
      activo: true,
    },
  ],
  pagina: 0,
  tamano: 20,
  totalElementos: 1,
  totalPaginas: 1,
}

// Busca en el árbol que devuelve la página el elemento de SedesCliente (sin DOM no se ve la key en el HTML).
const buscarSedes = (nodo: ReactNode): ReactElement | undefined => {
  for (const hijo of Children.toArray(nodo)) {
    if (!isValidElement(hijo)) continue
    if (hijo.type === SedesCliente) return hijo
    const encontrado = buscarSedes((hijo.props as { children?: ReactNode }).children)
    if (encontrado) return encontrado
  }
  return undefined
}

const renderizar = (cliente?: Cliente, pagina: () => ReactNode = () => <ClienteDetallePage />) => {
  const queryClient = new QueryClient()
  if (cliente) {
    queryClient.setQueryData(claveCliente('c-1'), cliente)
    queryClient.setQueryData(claveSedes('c-1', { pagina: 0, tamano: 20 }), SEDES)
  }
  return renderToString(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={['/admin/clientes/c-1']}>
        <Routes>
          <Route path="/admin/clientes/:clienteId" element={pagina()} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('ClienteDetallePage (CU-02)', () => {
  it('muestra los datos del cliente y sus sedes con SedesCliente', () => {
    const html = renderizar(CLIENTE)

    expect(html).toContain('Frigorífico Sur</h1>')
    expect(html).toContain('compras@frigosur.com')
    expect(html).toContain('<dt>Teléfono</dt><dd style="margin:0">—</dd>')
    expect(html).toContain('Sedes')
    expect(html).toContain('Planta Quilmes')
    expect(html).toMatch(/<button type="button"[^>]*>Nueva sede<\/button>/)
    expect(html).toMatch(/<a [^>]*href="\/admin\/clientes"[^>]*>Volver a clientes<\/a>/)
    expect(html).not.toContain('dado de baja')
  })

  // S6 C: con key={cliente.data.id}, al pasar a otro cliente SedesCliente se monta de nuevo (sin arrastrar página,
  // formulario abierto ni avisos). Children.toArray antepone ".$" a las keys explícitas.
  it('SedesCliente lleva como key el id del cliente', () => {
    let sedes: ReactElement | undefined
    function Espia() {
      const arbol = ClienteDetallePage()
      sedes = buscarSedes(arbol)
      return arbol
    }

    renderizar(CLIENTE, () => <Espia />)

    expect(sedes?.props).toEqual({ clienteId: 'c-1' })
    expect(sedes?.key).toBe('.$c-1')
  })

  it('un cliente dado de baja lo dice con texto', () => {
    expect(renderizar({ ...CLIENTE, activo: false })).toContain('Estado: dado de baja')
  })

  it('mientras carga muestra el aviso de carga y todavía no las sedes', () => {
    const html = renderizar()

    expect(html).toContain('Cargando cliente…')
    expect(html).not.toContain('Nueva sede')
  })
})

import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { renderToString } from 'react-dom/server'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { confirmacionBajaSede, MENSAJE_SEDE_GUARDADA } from './textosSede'
import { SedesCliente } from './SedesCliente'
import { claveSedes } from './useSedes'

// Vitest corre en Node sin DOM: se renderiza a HTML con la lista ya cargada en la caché.
const PAGINA = {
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

const renderizar = (cargar: boolean) => {
  const queryClient = new QueryClient()
  if (cargar) queryClient.setQueryData(claveSedes('c-1', { pagina: 0, tamano: 20 }), PAGINA)
  return renderToString(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter>
        <SedesCliente clienteId="c-1" />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('SedesCliente (CU-03)', () => {
  it('muestra la lista con "Nueva sede", "Editar" y "Dar de baja"', () => {
    const html = renderizar(true)

    expect(html).toContain('Sedes')
    expect(html).toMatch(/<button type="button"[^>]*>Nueva sede<\/button>/)
    expect(html).toContain('Planta Quilmes')
    expect(html).toContain('Av. Calchaquí 1200, Quilmes')
    expect(html).toContain('Marcos Díaz')
    expect(html).toContain('+54 11 4444-1111')
    expect(html).toContain('aria-label="Editar la sede Planta Quilmes"')
    expect(html).toContain('aria-label="Dar de baja la sede Planta Quilmes"')
  })

  // CU-04: los equipos se ven dentro del detalle de la sede.
  it('cada sede tiene un acceso a su detalle con sus equipos', () => {
    const enlace = /<a [^>]*>Equipos<\/a>/.exec(renderizar(true))?.[0]
    expect(enlace).toContain('href="/admin/sedes/s-1"')
    expect(enlace).toContain('aria-label="Ver los equipos de la sede Planta Quilmes"')
  })

  it('mientras carga muestra el aviso de carga', () => {
    expect(renderizar(false)).toContain('Cargando sedes…')
  })

  it('usa los textos exactos del issue', () => {
    expect(confirmacionBajaSede('Planta Quilmes')).toBe('¿Dar de baja la sede Planta Quilmes?')
    expect(MENSAJE_SEDE_GUARDADA).toBe('Sede guardada.')
  })
})

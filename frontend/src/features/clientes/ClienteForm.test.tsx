import { renderToString } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import { ClienteForm } from './ClienteForm'

// Vitest corre en Node sin DOM: se renderiza a HTML y se revisa el marcado.
const nada = () => {}
const guardar = () => Promise.reject(new Error('no se usa'))

const renderizar = (cliente?: Parameters<typeof ClienteForm>[0]['cliente']) =>
  renderToString(<ClienteForm cliente={cliente} guardar={guardar} onGuardado={nada} onCancelar={nada} />)

describe('ClienteForm (CU-02)', () => {
  it('al crear muestra el título, los tres campos vacíos y los botones', () => {
    const html = renderizar()

    expect(html).toContain('Nuevo cliente')
    expect(html).toContain('>Nombre *<input')
    expect(html).toContain('>Email<input')
    expect(html).toContain('>Teléfono<input')
    expect(html).toContain('name="nombre" value=""')
    expect(html).toMatch(/<button type="submit"[^>]*>Guardar cliente<\/button>/)
    expect(html).toMatch(/<button type="button"[^>]*>Cancelar<\/button>/)
    expect(html).not.toContain('error-campo')
  })

  it('al editar precarga los datos; un opcional en null queda vacío', () => {
    const html = renderizar({ id: 'c-1', nombre: 'Frigorífico Sur', email: 'compras@frigosur.com', telefono: null, activo: true })

    expect(html).toContain('Editar cliente')
    expect(html).toContain('name="nombre" value="Frigorífico Sur"')
    expect(html).toContain('name="email" value="compras@frigosur.com"')
    expect(html).toContain('name="telefono" value=""')
  })
})

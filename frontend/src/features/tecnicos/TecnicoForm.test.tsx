import { renderToString } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import { TecnicoForm } from './TecnicoForm'

// Vitest corre en Node sin DOM: se renderiza a HTML y se revisa el marcado.
const nada = () => {}
const guardar = () => Promise.reject(new Error('no se usa'))

const renderizar = (tecnico?: { id: string; nombre: string; email: string; activo: boolean }) =>
  renderToString(<TecnicoForm tecnico={tecnico} guardar={guardar} onGuardado={nada} onCancelar={nada} />)

describe('TecnicoForm (CU-05)', () => {
  it('al crear muestra los campos, el título y la contraseña obligatoria, sin el texto de edición', () => {
    const html = renderizar()

    expect(html).toContain('Nuevo técnico')
    expect(html).toContain('Nombre *')
    expect(html).toContain('Email *')
    expect(html).toContain('Contraseña *')
    expect(html).toContain('Guardar técnico')
    expect(html).not.toContain('Dejar vacío para no cambiarla')
  })

  it('al editar precarga nombre y email, deja la contraseña vacía y muestra "Dejar vacío para no cambiarla"', () => {
    const html = renderizar({ id: 't-1', nombre: 'Diego Ruiz', email: 'diego@empresa.com', activo: true })

    expect(html).toContain('Editar técnico')
    expect(html).toContain('value="Diego Ruiz"')
    expect(html).toContain('value="diego@empresa.com"')
    expect(html).toMatch(/<input type="password"(?![^>]*value=)[^>]*>/)
    expect(html).toContain('Dejar vacío para no cambiarla')
    expect(html).not.toContain('Contraseña *')
  })
})

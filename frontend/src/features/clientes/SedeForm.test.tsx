import { renderToString } from 'react-dom/server'
import { describe, expect, it } from 'vitest'
import { SedeForm } from './SedeForm'

// Vitest corre en Node sin DOM: se renderiza a HTML.
const guardar = async () => {}

describe('SedeForm (CU-03)', () => {
  it('muestra los cuatro campos y el botón "Guardar"', () => {
    const html = renderToString(<SedeForm onGuardar={guardar} />)

    expect(html).toContain('<form')
    for (const etiqueta of ['Nombre', 'Dirección', 'Nombre de contacto', 'Teléfono de contacto']) {
      expect(html).toContain(`>${etiqueta}<input`)
    }
    expect(html).toMatch(/<button type="submit"[^>]*>Guardar<\/button>/)
  })

  it('precarga los valores iniciales en los campos', () => {
    const html = renderToString(
      <SedeForm
        onGuardar={guardar}
        valoresIniciales={{
          nombre: 'Planta Quilmes',
          direccion: 'Av. Calchaquí 1200, Quilmes',
          contactoNombre: 'Marcos Díaz',
          contactoTelefono: '+54 11 4444-1111',
        }}
      />,
    )

    expect(html).toContain('name="nombre" value="Planta Quilmes"')
    expect(html).toContain('name="direccion" value="Av. Calchaquí 1200, Quilmes"')
    expect(html).toContain('name="contactoNombre" value="Marcos Díaz"')
    expect(html).toContain('name="contactoTelefono" value="+54 11 4444-1111"')
  })
})

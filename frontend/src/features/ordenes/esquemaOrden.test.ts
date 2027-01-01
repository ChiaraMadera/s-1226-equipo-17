import { describe, expect, it } from 'vitest'
import { aCrearOrdenRequest, esquemaOrden, hoyEnBuenosAires, type DatosOrdenFormulario } from './esquemaOrden'

const HOY = '2026-03-15'

const validos: DatosOrdenFormulario = {
  clienteId: 'c-1',
  sedeId: 's-1',
  equipoId: 'e-1',
  tipoServicioId: 't-1',
  fechaProgramada: HOY,
  instrucciones: '',
}

/** Mensajes por campo, como los muestra el formulario. */
function errores(cambios: Partial<DatosOrdenFormulario>) {
  const resultado = esquemaOrden(HOY).safeParse({ ...validos, ...cambios })
  return resultado.success ? {} : Object.fromEntries(resultado.error.issues.map((i) => [i.path.join('.'), i.message]))
}

describe('esquemaOrden (CU-06, mismas reglas y mensajes que el issue #6)', () => {
  it('acepta un formulario completo con fecha de hoy y sin instrucciones', () => {
    expect(errores({})).toEqual({})
  })

  it('sin equipo: "Elige un equipo."', () => {
    expect(errores({ equipoId: '' })).toEqual({ equipoId: 'Elige un equipo.' })
  })

  it('sin tipo de servicio: "Elige un tipo de servicio."', () => {
    expect(errores({ tipoServicioId: '' })).toEqual({ tipoServicioId: 'Elige un tipo de servicio.' })
  })

  it('sin fecha: "La fecha es obligatoria."; con una fecha que no existe: "La fecha no es válida."', () => {
    expect(errores({ fechaProgramada: '' })).toEqual({ fechaProgramada: 'La fecha es obligatoria.' })
    expect(errores({ fechaProgramada: '2026-02-30' })).toEqual({ fechaProgramada: 'La fecha no es válida.' })
  })

  it('ayer: "La fecha no puede ser anterior a hoy."; hoy y mañana se aceptan', () => {
    expect(errores({ fechaProgramada: '2026-03-14' })).toEqual({ fechaProgramada: 'La fecha no puede ser anterior a hoy.' })
    expect(errores({ fechaProgramada: '2026-03-16' })).toEqual({})
  })

  it('instrucciones: 2000 caracteres se aceptan, 2001 no (sin contar espacios de los extremos, como el backend)', () => {
    expect(errores({ instrucciones: 'a'.repeat(2000) })).toEqual({})
    expect(errores({ instrucciones: ` ${'a'.repeat(2000)} ` })).toEqual({})
    expect(errores({ instrucciones: 'a'.repeat(2001) })).toEqual({
      instrucciones: 'Las instrucciones no pueden superar 2000 caracteres.',
    })
  })
})

describe('hoyEnBuenosAires (CU-06: "hoy" es el de America/Argentina/Buenos_Aires, como el backend)', () => {
  it('a las 01:00 UTC del 16, en Buenos Aires todavía es el 15', () => {
    expect(hoyEnBuenosAires(new Date('2026-03-16T01:00:00Z'))).toBe('2026-03-15')
  })

  it('a las 03:00 UTC del 16 (medianoche en Buenos Aires) ya es el 16', () => {
    expect(hoyEnBuenosAires(new Date('2026-03-16T03:00:00Z'))).toBe('2026-03-16')
  })
})

describe('aCrearOrdenRequest', () => {
  it('sin técnico no envía tecnicoId; las instrucciones van recortadas y vacías como null', () => {
    const cuerpo = aCrearOrdenRequest({ ...validos, instrucciones: '   ' })
    expect(cuerpo).toEqual({ equipoId: 'e-1', tipoServicioId: 't-1', fechaProgramada: HOY, instrucciones: null })
    expect(cuerpo).not.toHaveProperty('tecnicoId')
  })

  it('con técnico lo envía', () => {
    expect(aCrearOrdenRequest({ ...validos, instrucciones: ' Llevar filtro. ' }, 'tc-1')).toEqual({
      equipoId: 'e-1',
      tipoServicioId: 't-1',
      fechaProgramada: HOY,
      instrucciones: 'Llevar filtro.',
      tecnicoId: 'tc-1',
    })
  })
})

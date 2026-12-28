import { describe, expect, it } from 'vitest'
import {
  aCategoriaRequest,
  datoNuevo,
  esquemaCategoria,
  formularioDesde,
  separarOpciones,
  type DatoFormulario,
  type DatosCategoriaFormulario,
} from './esquemaCategoria'

const OPCIONES_LISTA = 'Una lista necesita entre 2 y 20 opciones distintas, de hasta 60 caracteres.'

const dato = (cambios: Partial<DatoFormulario> = {}): DatoFormulario => ({ ...datoNuevo(), nombre: 'Horómetro', ...cambios })

// Devuelve [campo, mensaje] de cada error, o [] si es válido.
const errores = (datos: Partial<DatosCategoriaFormulario>) => {
  const resultado = esquemaCategoria.safeParse({ nombre: 'Maquinaria pesada', atributos: [], ...datos })
  return resultado.success ? [] : resultado.error.issues.map((i) => [i.path.join('.'), i.message])
}

describe('esquemaCategoria (CU-13)', () => {
  it('acepta un nombre válido sin datos', () => {
    expect(errores({})).toEqual([])
  })

  it('nombre vacío o en blanco: solo "El nombre es obligatorio."', () => {
    expect(errores({ nombre: '' })).toEqual([['nombre', 'El nombre es obligatorio.']])
    expect(errores({ nombre: '   ' })).toEqual([['nombre', 'El nombre es obligatorio.']])
  })

  it('nombre de 80 caracteres es válido y de 81 se rechaza', () => {
    expect(errores({ nombre: 'a'.repeat(80) })).toEqual([])
    expect(errores({ nombre: 'a'.repeat(81) })).toEqual([['nombre', 'El nombre no puede superar 80 caracteres.']])
  })

  it('hasta 15 datos; 16 da "Una categoría admite hasta 15 datos."', () => {
    const datos = (n: number) => Array.from({ length: n }, (_, i) => dato({ nombre: `Dato ${i + 1}` }))
    expect(errores({ atributos: datos(15) })).toEqual([])
    expect(errores({ atributos: datos(16) })).toEqual([['atributos', 'Una categoría admite hasta 15 datos.']])
  })

  it('nombre del dato vacío o de más de 80 caracteres', () => {
    expect(errores({ atributos: [dato({ nombre: ' ' })] })).toEqual([
      ['atributos.0.nombre', 'El nombre del dato es obligatorio.'],
    ])
    expect(errores({ atributos: [dato({ nombre: 'a'.repeat(80) })] })).toEqual([])
    expect(errores({ atributos: [dato({ nombre: 'a'.repeat(81) })] })).toEqual([
      ['atributos.0.nombre', 'El nombre del dato no puede superar 80 caracteres.'],
    ])
  })

  it('dos datos con el mismo nombre (sin distinguir mayúsculas): el error va en el que repite', () => {
    expect(errores({ atributos: [dato({ nombre: 'Horómetro' }), dato({ nombre: ' HORÓMETRO ' })] })).toEqual([
      ['atributos.1.nombre', 'Hay dos datos con el mismo nombre.'],
    ])
  })

  it('tipo fuera de TEXTO, NUMERO, FECHA o LISTA: "El tipo de dato no es válido."', () => {
    expect(errores({ atributos: [dato({ tipoDato: 'COLOR' as DatoFormulario['tipoDato'] })] })).toEqual([
      ['atributos.0.tipoDato', 'El tipo de dato no es válido.'],
    ])
  })

  it('una LISTA necesita entre 2 y 20 opciones distintas de hasta 60 caracteres', () => {
    const lista = (opciones: string) => errores({ atributos: [dato({ tipoDato: 'LISTA', opciones })] })
    expect(lista('Diésel, Nafta')).toEqual([])
    expect(lista('Diésel')).toEqual([['atributos.0.opciones', OPCIONES_LISTA]])
    expect(lista('')).toEqual([['atributos.0.opciones', OPCIONES_LISTA]])
    expect(lista('Diésel, diésel')).toEqual([['atributos.0.opciones', OPCIONES_LISTA]])
    expect(lista(`a, ${'b'.repeat(60)}`)).toEqual([])
    expect(lista(`a, ${'b'.repeat(61)}`)).toEqual([['atributos.0.opciones', OPCIONES_LISTA]])
    const veinte = Array.from({ length: 20 }, (_, i) => `O${i}`)
    expect(lista(veinte.join(', '))).toEqual([])
    expect(lista([...veinte, 'O20'].join(', '))).toEqual([['atributos.0.opciones', OPCIONES_LISTA]])
  })

  it('la unidad de un NUMERO admite hasta 20 caracteres', () => {
    expect(errores({ atributos: [dato({ tipoDato: 'NUMERO', unidad: 'a'.repeat(20) })] })).toEqual([])
    expect(errores({ atributos: [dato({ tipoDato: 'NUMERO', unidad: 'a'.repeat(21) })] })).toEqual([
      ['atributos.0.unidad', 'La unidad no puede superar 20 caracteres.'],
    ])
  })

  it('la unidad y las opciones de otro tipo no se validan: no se envían', () => {
    expect(errores({ atributos: [dato({ tipoDato: 'FECHA', unidad: 'a'.repeat(30), opciones: 'x' })] })).toEqual([])
  })
})

describe('separarOpciones', () => {
  it('separa por comas, recorta y descarta las vacías', () => {
    expect(separarOpciones(' Diésel,Nafta , , Eléctrico ')).toEqual(['Diésel', 'Nafta', 'Eléctrico'])
    expect(separarOpciones('  ')).toEqual([])
  })
})

describe('aCategoriaRequest', () => {
  it('envía id, nombre, tipo, obligatorio; unidad solo en NUMERO y opciones solo en LISTA, en el orden del formulario', () => {
    const pedido = aCategoriaRequest({
      nombre: ' Maquinaria pesada ',
      atributos: [
        dato({ atributoId: 'aa01', nombre: ' Horómetro ', tipoDato: 'NUMERO', unidad: ' h ', obligatorio: true }),
        dato({ nombre: 'Combustible', tipoDato: 'LISTA', opciones: 'Diésel, Nafta, Eléctrico', unidad: 'x' }),
        dato({ nombre: 'Instalación', tipoDato: 'FECHA', unidad: 'h', opciones: 'a, b' }),
        dato({ nombre: 'Potencia', tipoDato: 'NUMERO', unidad: '  ' }),
      ],
    })

    expect(pedido).toEqual({
      nombre: 'Maquinaria pesada',
      atributos: [
        { id: 'aa01', nombre: 'Horómetro', tipoDato: 'NUMERO', unidad: 'h', opciones: null, obligatorio: true },
        { id: null, nombre: 'Combustible', tipoDato: 'LISTA', unidad: null, opciones: ['Diésel', 'Nafta', 'Eléctrico'], obligatorio: false },
        { id: null, nombre: 'Instalación', tipoDato: 'FECHA', unidad: null, opciones: null, obligatorio: false },
        { id: null, nombre: 'Potencia', tipoDato: 'NUMERO', unidad: null, opciones: null, obligatorio: false },
      ],
    })
  })
})

describe('formularioDesde', () => {
  it('sin categoría: nombre vacío y sin datos', () => {
    expect(formularioDesde()).toEqual({ nombre: '', atributos: [] })
  })

  it('con categoría: sus datos en orden, con el id, unidad y opciones como texto', () => {
    expect(
      formularioDesde({
        id: 'c1',
        nombre: 'Maquinaria pesada',
        activo: true,
        atributos: [
          { id: 'aa02', nombre: 'Combustible', tipoDato: 'LISTA', unidad: null, opciones: ['Diésel', 'Nafta'], obligatorio: false, posicion: 2 },
          { id: 'aa01', nombre: 'Horómetro', tipoDato: 'NUMERO', unidad: 'h', opciones: null, obligatorio: true, posicion: 1 },
        ],
      }),
    ).toEqual({
      nombre: 'Maquinaria pesada',
      atributos: [
        { atributoId: 'aa01', nombre: 'Horómetro', tipoDato: 'NUMERO', unidad: 'h', opciones: '', obligatorio: true },
        { atributoId: 'aa02', nombre: 'Combustible', tipoDato: 'LISTA', unidad: '', opciones: 'Diésel, Nafta', obligatorio: false },
      ],
    })
  })
})

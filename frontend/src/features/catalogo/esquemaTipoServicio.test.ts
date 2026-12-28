import { describe, expect, it } from 'vitest'
import {
  aTipoServicioRequest,
  esquemaCrearTipoServicio,
  esquemaEditarTipoServicio,
  formularioTipoServicioDesde,
  itemNuevo,
  type DatosTipoServicioFormulario,
  type ItemFormulario,
} from './esquemaTipoServicio'

const OPCIONES_LISTA = 'Una lista necesita entre 2 y 20 opciones distintas, de hasta 60 caracteres.'
const CHECKLIST = 'El checklist necesita entre 1 y 50 ítems.'
const FOTOS_ANTES = 'Las fotos mínimas de antes deben estar entre 1 y 5.'
const FOTOS_DESPUES = 'Las fotos mínimas de después deben estar entre 1 y 5.'

const item = (cambios: Partial<ItemFormulario> = {}): ItemFormulario => ({ ...itemNuevo(), texto: '¿El filtro está limpio?', ...cambios })

const VALIDO: DatosTipoServicioFormulario = {
  categoriaId: 'c-1',
  nombre: 'Mantenimiento preventivo 250 h',
  fotosAntesMinimas: '1',
  fotosDespuesMinimas: '1',
  items: [item()],
}

type Esquema = typeof esquemaCrearTipoServicio | typeof esquemaEditarTipoServicio

// Devuelve [campo, mensaje] de cada error, o [] si es válido.
const errores = (datos: Partial<DatosTipoServicioFormulario>, esquema: Esquema = esquemaCrearTipoServicio) => {
  const resultado = esquema.safeParse({ ...VALIDO, ...datos })
  return resultado.success ? [] : resultado.error.issues.map((i) => [i.path.join('.'), i.message])
}

describe('esquemaCrearTipoServicio (CU-14)', () => {
  it('acepta una categoría, un nombre, fotos válidas y un ítem válido', () => {
    expect(errores({})).toEqual([])
  })

  it('sin categoría al crear: "La categoría es obligatoria."; al editar no se pide', () => {
    expect(errores({ categoriaId: '' })).toEqual([['categoriaId', 'La categoría es obligatoria.']])
    expect(errores({ categoriaId: '' }, esquemaEditarTipoServicio)).toEqual([])
  })

  it('nombre vacío o de más de 80 caracteres', () => {
    expect(errores({ nombre: '  ' })).toEqual([['nombre', 'El nombre es obligatorio.']])
    expect(errores({ nombre: 'a'.repeat(80) })).toEqual([])
    expect(errores({ nombre: 'a'.repeat(81) })).toEqual([['nombre', 'El nombre no puede superar 80 caracteres.']])
  })

  it('fotos mínimas: enteros de 1 a 5; 0, 6, vacío o decimal se rechazan con el mensaje de cada campo', () => {
    for (const valor of ['1', '5']) {
      expect(errores({ fotosAntesMinimas: valor, fotosDespuesMinimas: valor })).toEqual([])
    }
    for (const valor of ['0', '6', '', '1.5', 'dos']) {
      expect(errores({ fotosAntesMinimas: valor })).toEqual([['fotosAntesMinimas', FOTOS_ANTES]])
      expect(errores({ fotosDespuesMinimas: valor })).toEqual([['fotosDespuesMinimas', FOTOS_DESPUES]])
    }
  })

  it('el checklist necesita entre 1 y 50 ítems', () => {
    const items = (n: number) => Array.from({ length: n }, (_, i) => item({ texto: `Ítem ${i + 1}` }))
    expect(errores({ items: [] })).toEqual([['items', CHECKLIST]])
    expect(errores({ items: items(50) })).toEqual([])
    expect(errores({ items: items(51) })).toEqual([['items', CHECKLIST]])
  })

  it('texto del ítem vacío o de más de 200 caracteres', () => {
    expect(errores({ items: [item({ texto: ' ' })] })).toEqual([['items.0.texto', 'El texto del ítem es obligatorio.']])
    expect(errores({ items: [item({ texto: 'a'.repeat(200) })] })).toEqual([])
    expect(errores({ items: [item({ texto: 'a'.repeat(201) })] })).toEqual([
      ['items.0.texto', 'El texto del ítem no puede superar 200 caracteres.'],
    ])
  })

  it('tipo fuera de SI_NO, OPCION, NUMERO o TEXTO: "El tipo de respuesta no es válido."', () => {
    expect(errores({ items: [item({ tipoRespuesta: 'FOTO' as ItemFormulario['tipoRespuesta'] })] })).toEqual([
      ['items.0.tipoRespuesta', 'El tipo de respuesta no es válido.'],
    ])
  })

  it('un ítem OPCION necesita entre 2 y 20 opciones distintas de hasta 60 caracteres', () => {
    const opcion = (opciones: string) => errores({ items: [item({ tipoRespuesta: 'OPCION', opciones })] })
    expect(opcion('Bueno, Regular, Malo')).toEqual([])
    expect(opcion('Bueno')).toEqual([['items.0.opciones', OPCIONES_LISTA]])
    expect(opcion('Bueno, bueno')).toEqual([['items.0.opciones', OPCIONES_LISTA]])
    expect(opcion(`a, ${'b'.repeat(61)}`)).toEqual([['items.0.opciones', OPCIONES_LISTA]])
  })

  it('la unidad de un NUMERO admite hasta 20 caracteres; en otros tipos no se valida porque no se envía', () => {
    expect(errores({ items: [item({ tipoRespuesta: 'NUMERO', unidad: 'a'.repeat(20) })] })).toEqual([])
    expect(errores({ items: [item({ tipoRespuesta: 'NUMERO', unidad: 'a'.repeat(21) })] })).toEqual([
      ['items.0.unidad', 'La unidad no puede superar 20 caracteres.'],
    ])
    expect(errores({ items: [item({ tipoRespuesta: 'TEXTO', unidad: 'a'.repeat(30), opciones: 'x' })] })).toEqual([])
  })
})

describe('aTipoServicioRequest', () => {
  const formulario: DatosTipoServicioFormulario = {
    categoriaId: 'c-1',
    nombre: ' Mantenimiento ',
    fotosAntesMinimas: ' 2 ',
    fotosDespuesMinimas: '3',
    items: [
      item({ texto: ' ¿Filtro limpio? ', tipoRespuesta: 'SI_NO', unidad: 'x', opciones: 'a, b', obligatorio: true }),
      item({ texto: 'Presión de aceite', tipoRespuesta: 'NUMERO', unidad: ' psi ' }),
      item({ texto: 'Estado de las correas', tipoRespuesta: 'OPCION', opciones: 'Bueno, Regular, Malo' }),
      item({ texto: 'Serie', tipoRespuesta: 'TEXTO' }),
    ],
  }
  const items = [
    { texto: '¿Filtro limpio?', tipoRespuesta: 'SI_NO', opciones: null, unidad: null, obligatorio: true },
    { texto: 'Presión de aceite', tipoRespuesta: 'NUMERO', opciones: null, unidad: 'psi', obligatorio: false },
    { texto: 'Estado de las correas', tipoRespuesta: 'OPCION', opciones: ['Bueno', 'Regular', 'Malo'], unidad: null, obligatorio: false },
    { texto: 'Serie', tipoRespuesta: 'TEXTO', opciones: null, unidad: null, obligatorio: false },
  ]

  it('al crear envía la categoría, las fotos como enteros y los ítems en orden (unidad solo NUMERO, opciones solo OPCION)', () => {
    expect(aTipoServicioRequest(formulario, true)).toEqual({
      categoriaId: 'c-1',
      nombre: 'Mantenimiento',
      fotosAntesMinimas: 2,
      fotosDespuesMinimas: 3,
      items,
    })
  })

  it('al editar no envía categoriaId', () => {
    expect(aTipoServicioRequest(formulario, false)).toEqual({ nombre: 'Mantenimiento', fotosAntesMinimas: 2, fotosDespuesMinimas: 3, items })
  })
})

describe('formularioTipoServicioDesde', () => {
  it('sin tipo de servicio: sin categoría, fotos en 1 y un ítem vacío', () => {
    expect(formularioTipoServicioDesde()).toEqual({
      categoriaId: '',
      nombre: '',
      fotosAntesMinimas: '1',
      fotosDespuesMinimas: '1',
      items: [itemNuevo()],
    })
  })

  it('con tipo de servicio: sus valores y los ítems por posición, con unidad y opciones como texto', () => {
    expect(
      formularioTipoServicioDesde({
        id: 't-1',
        nombre: 'Mantenimiento',
        categoria: { id: 'c-1', nombre: 'Maquinaria pesada' },
        fotosAntesMinimas: 2,
        fotosDespuesMinimas: 3,
        activo: true,
        items: [
          { posicion: 2, texto: 'Estado', tipoRespuesta: 'OPCION', opciones: ['Bueno', 'Malo'], unidad: null, obligatorio: false },
          { posicion: 1, texto: 'Presión', tipoRespuesta: 'NUMERO', opciones: null, unidad: 'psi', obligatorio: true },
        ],
      }),
    ).toEqual({
      categoriaId: 'c-1',
      nombre: 'Mantenimiento',
      fotosAntesMinimas: '2',
      fotosDespuesMinimas: '3',
      items: [
        { texto: 'Presión', tipoRespuesta: 'NUMERO', opciones: '', unidad: 'psi', obligatorio: true },
        { texto: 'Estado', tipoRespuesta: 'OPCION', opciones: 'Bueno, Malo', unidad: '', obligatorio: false },
      ],
    })
  })
})

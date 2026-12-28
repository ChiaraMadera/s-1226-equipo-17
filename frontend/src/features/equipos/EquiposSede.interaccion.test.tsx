// @vitest-environment jsdom
import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { crearQueryClient } from '../../app/queryClient'
import { paginar, parametros, simularApi, type Pedido, type RespuestaFalsa } from '../../test/apiFalsa'
import type { Atributo, Categoria, CategoriaResumen } from '../catalogo/categoriasApi'
import type { Equipo, EquipoRequest } from './equiposApi'
import { EquiposSede } from './EquiposSede'

const DUPLICADO = 'Ya existe un equipo con ese código.'

const dato = (id: string, nombre: string, posicion: number, cambios: Partial<Atributo> = {}): Atributo => ({
  id,
  nombre,
  tipoDato: 'TEXTO',
  unidad: null,
  opciones: null,
  obligatorio: false,
  posicion,
  ...cambios,
})

const MAQUINARIA: Categoria = {
  id: 'c-1',
  nombre: 'Maquinaria pesada',
  activo: true,
  atributos: [
    dato('aa01', 'Horómetro', 1, { tipoDato: 'NUMERO', unidad: 'h', obligatorio: true }),
    dato('aa02', 'Combustible', 2, { tipoDato: 'LISTA', opciones: ['Diésel', 'Nafta', 'Eléctrico'] }),
    dato('aa03', 'Fecha de instalación', 3, { tipoDato: 'FECHA' }),
    dato('aa04', 'Ubicación', 4),
  ],
}
const CLIMA: Categoria = {
  id: 'c-2',
  nombre: 'Climatización',
  activo: true,
  atributos: [
    dato('bb01', 'Frigorías', 1, { tipoDato: 'NUMERO', unidad: 'frig/h' }),
    dato('bb02', 'Gas refrigerante', 2, { tipoDato: 'LISTA', opciones: ['R22', 'R410A'], obligatorio: true }),
  ],
}
const CATEGORIAS = [MAQUINARIA, CLIMA]
const RESUMENES: CategoriaResumen[] = CATEGORIAS.map(({ id, nombre }) => ({ id, nombre, activo: true, cantidadEquipos: 0 }))

/** El equipo como lo devuelve la API: todos los datos activos de su categoría, en orden, con su valor o null. */
function equipo(id: string, codigo: string, nombre: string, categoria: Categoria, valores: Record<string, string | number> = {}, activo = true): Equipo {
  return {
    id,
    sedeId: 's-1',
    codigo,
    nombre,
    marca: null,
    modelo: null,
    numeroSerie: null,
    categoria: { id: categoria.id, nombre: categoria.nombre },
    atributos: categoria.atributos.map((a) => ({
      atributoId: a.id,
      nombre: a.nombre,
      tipoDato: a.tipoDato,
      unidad: a.unidad,
      valor: valores[a.id] ?? null,
    })),
    activo,
  }
}

const COMPRESOR = equipo('e-1', 'COMP-014', 'Compresor de tornillo', MAQUINARIA, { aa01: 4520.5, aa02: 'Diésel', aa03: '2019-05-20' })
const CAMARA = equipo('e-2', 'CAM-002', 'Cámara de frío', CLIMA, { bb02: 'R22' })

interface OpcionesServidor {
  inicial?: Equipo[]
  /** Respuesta al alta o la edición; si no se indica (o devuelve undefined), responde como la API. */
  alGuardar?: (pedido: Pedido) => RespuestaFalsa | undefined
  alDarDeBaja?: (pedido: Pedido) => RespuestaFalsa | undefined
}

// Servidor simulado de /api/categorias (lista y detalle) y de los equipos de la sede s-1: lista filtrada por categoría,
// texto (código o nombre) y activo, ordenada por código; alta (código en mayúsculas, 409 CODIGO_DUPLICADO); edición;
// baja lógica.
function servidor({ inicial = [COMPRESOR, CAMARA], alGuardar, alDarDeBaja }: OpcionesServidor = {}) {
  let equipos = [...inicial]
  let siguiente = 1
  return simularApi((pedido) => {
    const { metodo, url } = pedido
    const cuerpo = pedido.cuerpo as EquipoRequest
    if (metodo === 'GET' && url.startsWith('/api/categorias?')) {
      const p = parametros(url)
      return { status: 200, cuerpo: paginar(RESUMENES, Number(p.get('pagina')), Number(p.get('tamano'))) }
    }
    const categoria = /^\/api\/categorias\/([^/?]+)$/.exec(url)
    if (metodo === 'GET' && categoria) {
      const encontrada = CATEGORIAS.find((c) => c.id === categoria[1])
      return encontrada
        ? { status: 200, cuerpo: encontrada }
        : { status: 404, cuerpo: { codigo: 'CATEGORIA_NO_ENCONTRADA', mensaje: 'La categoría no existe.' } }
    }
    if (metodo === 'GET' && url.startsWith('/api/sedes/s-1/equipos?')) {
      const p = parametros(url)
      const texto = (p.get('texto') ?? '').toLowerCase()
      const categoriaId = p.get('categoriaId')
      const filtrados = equipos
        .filter((e) => String(e.activo) === p.get('activo'))
        .filter((e) => !categoriaId || e.categoria.id === categoriaId)
        .filter((e) => e.codigo.toLowerCase().includes(texto) || e.nombre.toLowerCase().includes(texto))
        .sort((a, b) => a.codigo.localeCompare(b.codigo))
      return { status: 200, cuerpo: paginar(filtrados, Number(p.get('pagina')), Number(p.get('tamano'))) }
    }
    const especial = metodo === 'DELETE' ? alDarDeBaja?.(pedido) : metodo === 'GET' ? undefined : alGuardar?.(pedido)
    if (especial) return especial
    const duplicado = (codigo: string, salvo?: string) => equipos.some((e) => e.id !== salvo && e.codigo === codigo.toUpperCase())
    const conflicto = { status: 409, cuerpo: { codigo: 'CODIGO_DUPLICADO', mensaje: DUPLICADO } }
    const armar = (id: string, cat: Categoria, activo: boolean): Equipo => ({
      ...equipo(id, cuerpo.codigo.toUpperCase(), cuerpo.nombre, cat, Object.fromEntries(Object.entries(cuerpo.atributos).filter(([, v]) => v !== null)) as Record<string, string | number>, activo),
      marca: cuerpo.marca,
      modelo: cuerpo.modelo,
      numeroSerie: cuerpo.numeroSerie,
    })
    if (metodo === 'POST' && url === '/api/sedes/s-1/equipos') {
      if (duplicado(cuerpo.codigo)) return conflicto
      const nuevo = armar(`e-nuevo-${siguiente++}`, CATEGORIAS.find((c) => c.id === cuerpo.categoriaId)!, true)
      equipos = [...equipos, nuevo]
      return { status: 201, cuerpo: nuevo }
    }
    const id = decodeURIComponent(url.split('/').at(-1)!)
    const existente = equipos.find((e) => e.id === id)
    if (!existente) return { status: 404, cuerpo: { codigo: 'EQUIPO_NO_ENCONTRADO', mensaje: 'El equipo no existe.' } }
    if (metodo === 'PUT') {
      if (duplicado(cuerpo.codigo, id)) return conflicto
      const editado = armar(id, CATEGORIAS.find((c) => c.id === existente.categoria.id)!, existente.activo)
      equipos = equipos.map((e) => (e.id === id ? editado : e))
      return { status: 200, cuerpo: editado }
    }
    if (metodo === 'DELETE') {
      equipos = equipos.map((e) => (e.id === id ? { ...e, activo: false } : e))
      return { status: 204 }
    }
    return { status: 200, cuerpo: existente }
  })
}

const renderizar = () =>
  render(
    <QueryClientProvider client={crearQueryClient()}>
      <MemoryRouter>
        <EquiposSede sedeId="s-1" />
      </MemoryRouter>
    </QueryClientProvider>,
  )

type Usuario = ReturnType<typeof userEvent.setup>

const guardados = (pedidos: Pedido[]) => pedidos.filter((p) => p.metodo === 'POST' || p.metodo === 'PUT')
const fila = async (codigo: string) => (await screen.findByRole('cell', { name: codigo })).closest('tr')!

async function abrirNuevo(usuario: Usuario) {
  await screen.findByRole('cell', { name: 'COMP-014' })
  await usuario.click(screen.getByRole('button', { name: 'Nuevo equipo' }))
  const formulario = screen.getByRole('region', { name: 'Nuevo equipo' })
  await within(formulario).findByRole('option', { name: 'Maquinaria pesada' })
  return formulario
}

async function elegirCategoria(usuario: Usuario, formulario: HTMLElement, categoria: string) {
  await usuario.selectOptions(within(formulario).getByLabelText('Categoría *'), categoria)
  return within(formulario).findByRole('group', { name: `Datos de ${categoria}` })
}

async function completarComunes(usuario: Usuario, formulario: HTMLElement, { codigo = 'comp-020', nombre = 'Compresor nuevo' } = {}) {
  if (codigo) await usuario.type(within(formulario).getByLabelText('Código *'), codigo)
  if (nombre) await usuario.type(within(formulario).getByLabelText('Nombre *'), nombre)
}

const guardar = (usuario: Usuario, formulario: HTMLElement) =>
  usuario.click(within(formulario).getByRole('button', { name: 'Guardar equipo' }))

/** El mensaje que se muestra debajo de un campo: el campo lo señala con `aria-errormessage`. */
function errorDe(campo: HTMLElement) {
  const id = campo.getAttribute('aria-errormessage')
  return id ? document.getElementById(id) : null
}

describe('EquiposSede: interacción (CU-04)', () => {
  beforeEach(() => localStorage.clear())
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('lista los equipos de la sede por código, con categoría, estado en texto y "Nuevo equipo", "Editar", historial y "Dar de baja"', async () => {
    const { pedidos } = servidor()
    renderizar()

    expect(screen.getByRole('heading', { name: 'Equipos', level: 2 })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Nuevo equipo' })).toBeInTheDocument()
    const compresor = await fila('COMP-014')
    expect(within(compresor).getByText('Compresor de tornillo')).toBeInTheDocument()
    expect(within(compresor).getByText('Maquinaria pesada')).toBeInTheDocument()
    expect(within(compresor).getByText('Activo')).toBeInTheDocument()
    expect(within(compresor).getByRole('button', { name: 'Editar el equipo COMP-014' })).toHaveTextContent('Editar')
    expect(within(compresor).getByRole('link', { name: 'Historial del equipo COMP-014' })).toHaveAttribute('href', '/admin/equipos/e-1/historial')
    expect(within(compresor).getByRole('button', { name: 'Dar de baja el equipo COMP-014' })).toHaveTextContent('Dar de baja')
    const codigos = screen.getAllByRole('row').slice(1).map((r) => within(r).getAllByRole('cell')[0].textContent)
    expect(codigos).toEqual(['CAM-002', 'COMP-014'])
    expect(pedidos.map((p) => p.url)).toContain('/api/sedes/s-1/equipos?categoriaId=&texto=&activo=true&pagina=0&tamano=20')
  })

  it('filtra por categoría (las activas), por código o nombre y muestra los dados de baja con su estado en texto y su historial', async () => {
    const dadoDeBaja = equipo('e-3', 'GEN-003', 'Grupo electrógeno', MAQUINARIA, {}, false)
    const { pedidos } = servidor({ inicial: [COMPRESOR, CAMARA, dadoDeBaja] })
    const usuario = userEvent.setup()
    renderizar()
    await fila('COMP-014')

    const filtroCategoria = screen.getByLabelText('Categoría')
    await within(filtroCategoria).findByRole('option', { name: 'Climatización' })
    expect(within(filtroCategoria).getAllByRole('option').map((o) => o.textContent)).toEqual(['Todas', 'Maquinaria pesada', 'Climatización'])
    await usuario.selectOptions(filtroCategoria, 'Climatización')
    await screen.findByText('Cámara de frío')
    expect(screen.queryByRole('cell', { name: 'COMP-014' })).not.toBeInTheDocument()
    expect(pedidos.at(-1)!.url).toBe('/api/sedes/s-1/equipos?categoriaId=c-2&texto=&activo=true&pagina=0&tamano=20')

    await usuario.selectOptions(filtroCategoria, 'Todas')
    const buscar = screen.getByLabelText('Buscar')
    expect(buscar).toHaveAttribute('placeholder', 'Código o nombre')
    await usuario.type(buscar, 'tornillo')
    await screen.findByText('Compresor de tornillo')
    expect(screen.queryByRole('cell', { name: 'CAM-002' })).not.toBeInTheDocument()
    expect(parametros(pedidos.at(-1)!.url).get('texto')).toBe('tornillo')

    await usuario.clear(buscar)
    await usuario.selectOptions(screen.getByLabelText('Estado'), 'Dados de baja')
    const baja = await fila('GEN-003')
    expect(within(baja).getByText('Dado de baja')).toBeInTheDocument()
    expect(within(baja).getByRole('link', { name: 'Historial del equipo GEN-003' })).toHaveAttribute('href', '/admin/equipos/e-3/historial')
    expect(within(baja).queryByRole('button', { name: /Editar|Dar de baja/ })).not.toBeInTheDocument()
    expect(parametros(pedidos.at(-1)!.url).get('activo')).toBe('false')
  })

  it('pagina de a 20 equipos', async () => {
    const muchos = Array.from({ length: 21 }, (_, i) => equipo(`e-${i}`, `EQ-${String(i).padStart(3, '0')}`, `Equipo ${i}`, CLIMA))
    const { pedidos } = servidor({ inicial: muchos })
    const usuario = userEvent.setup()
    renderizar()
    await fila('EQ-000')

    const paginacion = screen.getByRole('navigation', { name: 'Paginación de equipos' })
    expect(within(paginacion).getByText('Página 1 de 2')).toBeInTheDocument()
    await usuario.click(within(paginacion).getByRole('button', { name: 'Siguiente' }))
    await fila('EQ-020')
    expect(parametros(pedidos.at(-1)!.url).get('pagina')).toBe('1')
  })

  it('el formulario pide los campos comunes y la categoría; al elegirla muestra solo sus datos, cada uno con el control de su tipo y con asterisco si es obligatorio', async () => {
    servidor()
    const usuario = userEvent.setup()
    renderizar()
    const formulario = await abrirNuevo(usuario)

    for (const etiqueta of ['Código *', 'Nombre *', 'Categoría *', 'Marca', 'Modelo', 'Número de serie']) {
      expect(within(formulario).getByLabelText(etiqueta)).toBeInTheDocument()
    }
    expect(within(formulario).getByText('Los datos cambian según la categoría elegida. Al editar, la categoría no se puede cambiar.')).toBeInTheDocument()
    expect(within(formulario).queryByRole('group', { name: /^Datos de/ })).not.toBeInTheDocument()

    const maquinaria = await elegirCategoria(usuario, formulario, 'Maquinaria pesada')
    const horometro = within(maquinaria).getByLabelText('Horómetro *')
    expect(horometro).toHaveAttribute('type', 'text')
    expect(horometro).toHaveAttribute('inputmode', 'decimal')
    expect(horometro).toHaveAccessibleDescription('h')
    const combustible = within(maquinaria).getByRole('combobox', { name: 'Combustible' })
    expect(within(combustible).getAllByRole('option').map((o) => o.textContent)).toEqual(['Elegir una opción', 'Diésel', 'Nafta', 'Eléctrico'])
    expect(within(maquinaria).getByLabelText('Fecha de instalación')).toHaveAttribute('type', 'date')
    const ubicacion = within(maquinaria).getByLabelText('Ubicación')
    expect(ubicacion).toHaveAttribute('type', 'text')
    expect(ubicacion).not.toHaveAttribute('inputmode')
    expect(within(maquinaria).getAllByRole('textbox').length + within(maquinaria).getAllByRole('combobox').length).toBe(3)
    expect(within(formulario).queryByLabelText(/Frigorías|Gas refrigerante/)).not.toBeInTheDocument()

    // Al cambiar de categoría, desaparecen los datos de la anterior y aparecen solo los de la nueva.
    const clima = await elegirCategoria(usuario, formulario, 'Climatización')
    expect(within(formulario).queryByRole('group', { name: 'Datos de Maquinaria pesada' })).not.toBeInTheDocument()
    expect(within(clima).getByLabelText('Frigorías')).toHaveAccessibleDescription('frig/h')
    expect(within(clima).getByRole('combobox', { name: 'Gas refrigerante *' })).toBeInTheDocument()
    expect(within(formulario).queryByLabelText(/Horómetro|Combustible|Fecha de instalación|Ubicación/)).not.toBeInTheDocument()
  })

  it('crea un equipo con los datos de su categoría: envía solo esos datos y lo muestra con el código en mayúsculas', async () => {
    const { pedidos } = servidor()
    const usuario = userEvent.setup()
    renderizar()
    const formulario = await abrirNuevo(usuario)

    await completarComunes(usuario, formulario, { codigo: 'comp-020', nombre: 'Compresor nuevo' })
    await usuario.type(within(formulario).getByLabelText('Marca'), 'Atlas')
    // Un valor en otra categoría no viaja: solo los datos de la categoría elegida.
    const clima = await elegirCategoria(usuario, formulario, 'Climatización')
    await usuario.type(within(clima).getByLabelText('Frigorías'), '3000')
    const maquinaria = await elegirCategoria(usuario, formulario, 'Maquinaria pesada')
    await usuario.type(within(maquinaria).getByLabelText('Horómetro *'), '4520,5')
    await usuario.selectOptions(within(maquinaria).getByLabelText('Combustible'), 'Diésel')
    await usuario.type(within(maquinaria).getByLabelText('Fecha de instalación'), '2019-05-20')
    await guardar(usuario, formulario)

    expect(await screen.findByRole('status')).toHaveTextContent('Equipo guardado.')
    expect(screen.queryByRole('region', { name: 'Nuevo equipo' })).not.toBeInTheDocument()
    expect(guardados(pedidos)).toEqual([
      {
        metodo: 'POST',
        url: '/api/sedes/s-1/equipos',
        cuerpo: {
          codigo: 'comp-020',
          nombre: 'Compresor nuevo',
          categoriaId: 'c-1',
          marca: 'Atlas',
          modelo: null,
          numeroSerie: null,
          atributos: { aa01: 4520.5, aa02: 'Diésel', aa03: '2019-05-20', aa04: null },
        },
      },
    ])
    expect(within(await fila('COMP-020')).getByText('Compresor nuevo')).toBeInTheDocument()
  })

  it('valida antes de enviar con los mensajes del issue: código con espacios, nombre vacío, dato obligatorio sin valor y número no válido', async () => {
    const { pedidos } = servidor()
    const usuario = userEvent.setup()
    renderizar()
    const formulario = await abrirNuevo(usuario)

    await guardar(usuario, formulario)
    expect(errorDe(within(formulario).getByLabelText('Código *'))).toHaveTextContent('El código es obligatorio.')
    expect(errorDe(within(formulario).getByLabelText('Nombre *'))).toHaveTextContent('El nombre es obligatorio.')
    expect(errorDe(within(formulario).getByLabelText('Categoría *'))).toHaveTextContent('La categoría es obligatoria.')

    await usuario.type(within(formulario).getByLabelText('Código *'), 'COMP 014')
    const maquinaria = await elegirCategoria(usuario, formulario, 'Maquinaria pesada')
    await guardar(usuario, formulario)
    expect(errorDe(within(formulario).getByLabelText('Código *'))).toHaveTextContent('El código no puede tener espacios.')
    expect(within(formulario).getByLabelText('Código *')).toHaveAttribute('aria-invalid', 'true')
    expect(errorDe(within(maquinaria).getByLabelText('Horómetro *'))).toHaveTextContent("El dato 'Horómetro' es obligatorio.")

    await usuario.type(within(maquinaria).getByLabelText('Horómetro *'), 'abc')
    await guardar(usuario, formulario)
    expect(errorDe(within(maquinaria).getByLabelText('Horómetro *'))).toHaveTextContent("El dato 'Horómetro' debe ser un número válido.")
    expect(guardados(pedidos)).toEqual([])
  })

  it('CODIGO_DUPLICADO aparece bajo "Código" y no se crea nada', async () => {
    const { pedidos } = servidor()
    const usuario = userEvent.setup()
    renderizar()
    const formulario = await abrirNuevo(usuario)

    await completarComunes(usuario, formulario, { codigo: 'comp-014' })
    const clima = await elegirCategoria(usuario, formulario, 'Climatización')
    await usuario.selectOptions(within(clima).getByLabelText('Gas refrigerante *'), 'R22')
    await guardar(usuario, formulario)

    expect(await within(formulario).findByText(DUPLICADO)).toBeInTheDocument()
    expect(errorDe(within(formulario).getByLabelText('Código *'))).toHaveTextContent(DUPLICADO)
    expect(screen.getByRole('region', { name: 'Nuevo equipo' })).toBeInTheDocument()
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
    expect(guardados(pedidos)).toHaveLength(1)
    expect(screen.getAllByRole('cell', { name: 'COMP-014' })).toHaveLength(1)
  })

  it('los errores de un dato que devuelve el servidor aparecen bajo ese dato; una clave ajena, arriba', async () => {
    let respuesta: RespuestaFalsa = {
      status: 400,
      cuerpo: {
        codigo: 'VALIDACION',
        mensaje: "El dato 'Combustible' tiene una opción no válida.",
        campos: { 'atributos.aa02': "El dato 'Combustible' tiene una opción no válida.", 'atributos.aa03': "El dato 'Fecha de instalación' debe ser una fecha válida." },
      },
    }
    servidor({ alGuardar: () => respuesta })
    const usuario = userEvent.setup()
    renderizar()
    const formulario = await abrirNuevo(usuario)
    await completarComunes(usuario, formulario)
    const maquinaria = await elegirCategoria(usuario, formulario, 'Maquinaria pesada')
    await usuario.type(within(maquinaria).getByLabelText('Horómetro *'), '1')
    await guardar(usuario, formulario)

    expect(await within(maquinaria).findByText("El dato 'Combustible' tiene una opción no válida.")).toBeInTheDocument()
    expect(errorDe(within(maquinaria).getByLabelText('Combustible'))).toHaveTextContent("El dato 'Combustible' tiene una opción no válida.")
    expect(errorDe(within(maquinaria).getByLabelText('Fecha de instalación'))).toHaveTextContent("El dato 'Fecha de instalación' debe ser una fecha válida.")

    respuesta = {
      status: 400,
      cuerpo: { codigo: 'VALIDACION', mensaje: 'El dato zz99 no pertenece a la categoría.', campos: { 'atributos.zz99': 'El dato zz99 no pertenece a la categoría.' } },
    }
    await guardar(usuario, formulario)
    expect(await within(formulario).findByText('El dato zz99 no pertenece a la categoría.')).toHaveClass('error-general')
  })

  it.each([
    [409, 'CATEGORIA_INACTIVA', 'La categoría está dada de baja.'],
    [404, 'CATEGORIA_NO_ENCONTRADA', 'La categoría no existe.'],
    [409, 'SEDE_INACTIVA', 'La sede está dada de baja.'],
  ])('un %i %s muestra el mensaje del servidor y no cierra el formulario', async (status, codigo, mensaje) => {
    servidor({ alGuardar: () => ({ status, cuerpo: { codigo, mensaje } }) })
    const usuario = userEvent.setup()
    renderizar()
    const formulario = await abrirNuevo(usuario)
    await completarComunes(usuario, formulario)
    const clima = await elegirCategoria(usuario, formulario, 'Climatización')
    await usuario.selectOptions(within(clima).getByLabelText('Gas refrigerante *'), 'R22')
    await guardar(usuario, formulario)

    expect(await within(formulario).findByRole('alert')).toHaveTextContent(mensaje)
    expect(screen.getByRole('region', { name: 'Nuevo equipo' })).toBeInTheDocument()
  })

  it('al editar, la categoría aparece deshabilitada, los datos vienen cargados y se guarda conservando el propio código', async () => {
    const { pedidos } = servidor()
    const usuario = userEvent.setup()
    renderizar()
    await usuario.click(await screen.findByRole('button', { name: 'Editar el equipo COMP-014' }))
    const formulario = screen.getByRole('region', { name: 'Editar equipo' })

    const categoria = within(formulario).getByLabelText('Categoría *')
    expect(categoria).toBeDisabled()
    expect(categoria).toHaveDisplayValue('Maquinaria pesada')
    expect(within(formulario).getByLabelText('Código *')).toHaveValue('COMP-014')
    expect(within(formulario).getByLabelText('Nombre *')).toHaveValue('Compresor de tornillo')
    const maquinaria = await within(formulario).findByRole('group', { name: 'Datos de Maquinaria pesada' })
    expect(within(maquinaria).getByLabelText('Horómetro *')).toHaveValue('4520.5')
    expect(within(maquinaria).getByLabelText('Combustible')).toHaveValue('Diésel')
    expect(within(maquinaria).getByLabelText('Fecha de instalación')).toHaveValue('2019-05-20')

    await usuario.clear(within(maquinaria).getByLabelText('Horómetro *'))
    await usuario.type(within(maquinaria).getByLabelText('Horómetro *'), '4600')
    await guardar(usuario, formulario)

    expect(await screen.findByRole('status')).toHaveTextContent('Equipo guardado.')
    expect(guardados(pedidos)).toEqual([
      {
        metodo: 'PUT',
        url: '/api/equipos/e-1',
        cuerpo: {
          codigo: 'COMP-014',
          nombre: 'Compresor de tornillo',
          marca: null,
          modelo: null,
          numeroSerie: null,
          atributos: { aa01: 4600, aa02: 'Diésel', aa03: '2019-05-20', aa04: null },
        },
      },
    ])
  })

  it('al editar, el error "La categoría no se puede cambiar." del servidor aparece bajo la categoría', async () => {
    const mensaje = 'La categoría no se puede cambiar.'
    servidor({ alGuardar: () => ({ status: 400, cuerpo: { codigo: 'VALIDACION', mensaje, campos: { categoriaId: mensaje } } }) })
    const usuario = userEvent.setup()
    renderizar()
    await usuario.click(await screen.findByRole('button', { name: 'Editar el equipo CAM-002' }))
    const formulario = screen.getByRole('region', { name: 'Editar equipo' })
    await within(formulario).findByRole('group', { name: 'Datos de Climatización' })
    await guardar(usuario, formulario)

    expect(await within(formulario).findByText(mensaje)).toBeInTheDocument()
    expect(errorDe(within(formulario).getByLabelText('Categoría *'))).toHaveTextContent(mensaje)
  })

  it('"Dar de baja" pide confirmación, lo da de baja y deja de aparecer; si se cancela no envía nada', async () => {
    const { pedidos } = servidor()
    const usuario = userEvent.setup()
    const confirmar = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true)
    renderizar()

    await usuario.click(await screen.findByRole('button', { name: 'Dar de baja el equipo COMP-014' }))
    expect(confirmar).toHaveBeenLastCalledWith('¿Dar de baja el equipo COMP-014?')
    expect(pedidos.filter((p) => p.metodo === 'DELETE')).toEqual([])

    await usuario.click(screen.getByRole('button', { name: 'Dar de baja el equipo COMP-014' }))
    await vi.waitFor(() => expect(screen.queryByRole('cell', { name: 'COMP-014' })).not.toBeInTheDocument())
    expect(pedidos.filter((p) => p.metodo === 'DELETE').map((p) => p.url)).toEqual(['/api/equipos/e-1'])
  })

  it('si la baja responde 409 EQUIPO_CON_OT_ABIERTAS muestra el mensaje del servidor y el equipo sigue en la lista', async () => {
    const mensaje = 'No se puede dar de baja: el equipo tiene OT sin finalizar.'
    servidor({ alDarDeBaja: () => ({ status: 409, cuerpo: { codigo: 'EQUIPO_CON_OT_ABIERTAS', mensaje } }) })
    const usuario = userEvent.setup()
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    renderizar()

    await usuario.click(await screen.findByRole('button', { name: 'Dar de baja el equipo COMP-014' }))
    expect(await screen.findByRole('alert')).toHaveTextContent(mensaje)
    expect(screen.getByRole('cell', { name: 'COMP-014' })).toBeInTheDocument()
  })
})

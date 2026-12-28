// @vitest-environment jsdom
import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { crearQueryClient } from '../../app/queryClient'
import { paginar, parametros, simularApi, type Pedido, type RespuestaFalsa } from '../../test/apiFalsa'
import type { Atributo, Categoria, CategoriaRequest } from './categoriasApi'
import { CategoriasPage } from './CategoriasPage'

const AVISO_QUITAR = 'Este dato dejará de pedirse. Los valores ya guardados se conservan.'

const HOROMETRO: Atributo = { id: 'aa01', nombre: 'Horómetro', tipoDato: 'NUMERO', unidad: 'h', opciones: null, obligatorio: true, posicion: 1 }
const COMBUSTIBLE: Atributo = {
  id: 'aa02',
  nombre: 'Combustible',
  tipoDato: 'LISTA',
  unidad: null,
  opciones: ['Diésel', 'Nafta', 'Eléctrico'],
  obligatorio: false,
  posicion: 2,
}

const categoria = (id: string, nombre: string, atributos: Atributo[] = [], activo = true): Categoria => ({ id, nombre, activo, atributos })

const MAQUINARIA = categoria('c-1', 'Maquinaria pesada', [HOROMETRO, COMBUSTIBLE])
const ENERGIA = categoria('c-2', 'Energía')

interface OpcionesServidor {
  inicial?: Categoria[]
  equipos?: Record<string, number>
  /** Respuesta al alta o la edición; si no se indica, se guarda como lo haría la API. */
  alGuardar?: (pedido: Pedido) => RespuestaFalsa | undefined
  alDarDeBaja?: (pedido: Pedido) => RespuestaFalsa | undefined
}

// Servidor simulado de /api/categorias: lista paginada filtrada por texto y activo, detalle, alta, edición y baja lógica.
function servidorCategorias({ inicial = [MAQUINARIA, ENERGIA], equipos = {}, alGuardar, alDarDeBaja }: OpcionesServidor = {}) {
  let categorias = [...inicial]
  const guardada = (id: string, activo: boolean, pedido: CategoriaRequest): Categoria => ({
    id,
    nombre: pedido.nombre,
    activo,
    atributos: pedido.atributos.map((a, i) => ({ ...a, id: a.id ?? `${id}-a${i + 1}`, posicion: i + 1 })),
  })
  return simularApi((pedido) => {
    const { metodo, url, cuerpo } = pedido
    if (metodo === 'GET' && url.startsWith('/api/categorias?')) {
      const p = parametros(url)
      const texto = (p.get('texto') ?? '').toLowerCase()
      const filtradas = categorias
        .filter((c) => String(c.activo) === p.get('activo') && c.nombre.toLowerCase().includes(texto))
        .sort((a, b) => a.nombre.localeCompare(b.nombre))
        .map(({ id, nombre, activo }) => ({ id, nombre, activo, cantidadEquipos: equipos[id] ?? 0 }))
      return { status: 200, cuerpo: paginar(filtradas, Number(p.get('pagina')), Number(p.get('tamano'))) }
    }
    const id = decodeURIComponent(url.split('/').at(-1)!)
    const existente = categorias.find((c) => c.id === id)
    if (metodo === 'POST') {
      const respuesta = alGuardar?.(pedido)
      if (respuesta) return respuesta
      const nueva = guardada('c-nueva', true, cuerpo as CategoriaRequest)
      categorias = [...categorias, nueva]
      return { status: 201, cuerpo: nueva }
    }
    if (!existente) return { status: 404, cuerpo: { codigo: 'CATEGORIA_NO_ENCONTRADA', mensaje: 'La categoría no existe.' } }
    if (metodo === 'GET') return { status: 200, cuerpo: existente }
    if (metodo === 'PUT') {
      const respuesta = alGuardar?.(pedido)
      if (respuesta) return respuesta
      const editada = guardada(id, existente.activo, cuerpo as CategoriaRequest)
      categorias = categorias.map((c) => (c.id === id ? editada : c))
      return { status: 200, cuerpo: editada }
    }
    if (metodo === 'DELETE') {
      const respuesta = alDarDeBaja?.(pedido)
      if (respuesta) return respuesta
      categorias = categorias.map((c) => (c.id === id ? { ...c, activo: false } : c))
      return { status: 204 }
    }
    return { status: 404, cuerpo: { codigo: 'NO_ENCONTRADO', mensaje: 'No existe.' } }
  })
}

const renderizar = () =>
  render(
    <QueryClientProvider client={crearQueryClient()}>
      <CategoriasPage />
    </QueryClientProvider>,
  )

type Usuario = ReturnType<typeof userEvent.setup>

const dato = (formulario: HTMLElement, n: number) => within(formulario).getByRole('group', { name: `Dato ${n}` })

async function agregarDato(
  usuario: Usuario,
  formulario: HTMLElement,
  { nombre, tipo, unidad, opciones, obligatorio = false }: { nombre: string; tipo?: string; unidad?: string; opciones?: string; obligatorio?: boolean },
) {
  await usuario.click(within(formulario).getByRole('button', { name: 'Agregar dato' }))
  const grupos = within(formulario).getAllByRole('group', { name: /^Dato \d+$/ })
  const grupo = grupos.at(-1)!
  await usuario.type(within(grupo).getByLabelText('Nombre del dato *'), nombre)
  if (tipo) await usuario.selectOptions(within(grupo).getByLabelText('Tipo *'), tipo)
  if (unidad) await usuario.type(within(grupo).getByLabelText('Unidad'), unidad)
  if (opciones) await usuario.type(within(grupo).getByLabelText('Opciones'), opciones)
  if (obligatorio) await usuario.click(within(grupo).getByLabelText('Obligatorio'))
  return grupo
}

async function abrirNueva(usuario: Usuario, nombre?: string) {
  await usuario.click(screen.getByRole('button', { name: 'Nueva categoría' }))
  const formulario = screen.getByRole('region', { name: 'Nueva categoría' })
  if (nombre) await usuario.type(within(formulario).getByLabelText('Nombre *'), nombre)
  return formulario
}

async function abrirEdicion(usuario: Usuario, nombre: string) {
  await usuario.click(await screen.findByRole('button', { name: `Editar la categoría ${nombre}` }))
  const formulario = await screen.findByRole('region', { name: 'Editar categoría' })
  await within(formulario).findByRole('group', { name: 'Dato 1' })
  return formulario
}

const guardar = (usuario: Usuario, formulario: HTMLElement) =>
  usuario.click(within(formulario).getByRole('button', { name: 'Guardar categoría' }))

const guardados = (pedidos: Pedido[]) => pedidos.filter((p) => p.metodo === 'POST' || p.metodo === 'PUT')

describe('CategoriasPage: interacción (CU-13)', () => {
  beforeEach(() => localStorage.clear())
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('la lista muestra nombre y cantidad de equipos, con "Nueva categoría", "Editar" y "Dar de baja"', async () => {
    const { pedidos } = servidorCategorias({ equipos: { 'c-1': 14 } })
    renderizar()

    expect(screen.getByRole('heading', { name: 'Categorías de equipo', level: 1 })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Nueva categoría' })).toBeInTheDocument()
    const fila = (await screen.findByText('Maquinaria pesada')).closest('tr')!
    expect(within(fila).getByText('14')).toBeInTheDocument()
    expect(within(fila).getByText('Activa')).toBeInTheDocument()
    expect(within(fila).getByRole('button', { name: 'Editar la categoría Maquinaria pesada' })).toHaveTextContent('Editar')
    expect(within(fila).getByRole('button', { name: 'Dar de baja la categoría Maquinaria pesada' })).toHaveTextContent('Dar de baja')
    expect(within(screen.getByText('Energía').closest('tr')!).getByText('0')).toBeInTheDocument()
    expect(pedidos[0].url).toBe('/api/categorias?texto=&activo=true&pagina=0&tamano=20')
  })

  it('el buscador filtra por texto y el estado muestra las dadas de baja, con su estado en texto y sin acciones', async () => {
    const { pedidos } = servidorCategorias({ inicial: [MAQUINARIA, ENERGIA, categoria('c-3', 'Refrigeración', [], false)] })
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Maquinaria pesada')

    await usuario.type(screen.getByLabelText('Buscar'), 'ener')
    expect(await screen.findByText('Energía')).toBeInTheDocument()
    expect(screen.queryByText('Maquinaria pesada')).not.toBeInTheDocument()
    expect(pedidos.at(-1)!.url).toBe('/api/categorias?texto=ener&activo=true&pagina=0&tamano=20')

    await usuario.clear(screen.getByLabelText('Buscar'))
    await usuario.selectOptions(screen.getByLabelText('Estado'), 'Dadas de baja')
    const fila = (await screen.findByText('Refrigeración')).closest('tr')!
    expect(within(fila).getByText('Dada de baja')).toBeInTheDocument()
    expect(within(fila).queryByRole('button')).not.toBeInTheDocument()
    expect(pedidos.at(-1)!.url).toBe('/api/categorias?texto=&activo=false&pagina=0&tamano=20')
  })

  it('crea una categoría con dos datos en el orden cargado y muestra "Categoría guardada."', async () => {
    const { pedidos } = servidorCategorias()
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Maquinaria pesada')

    const formulario = await abrirNueva(usuario, 'Grupos electrógenos')
    await agregarDato(usuario, formulario, { nombre: 'Horómetro', tipo: 'Número', unidad: 'h', obligatorio: true })
    await agregarDato(usuario, formulario, { nombre: 'Combustible', tipo: 'Lista', opciones: 'Diésel, Nafta, Eléctrico' })
    await guardar(usuario, formulario)

    expect(await screen.findByRole('status')).toHaveTextContent('Categoría guardada.')
    expect(screen.queryByRole('region', { name: 'Nueva categoría' })).not.toBeInTheDocument()
    expect(await screen.findByText('Grupos electrógenos')).toBeInTheDocument()
    expect(guardados(pedidos)).toEqual([
      {
        metodo: 'POST',
        url: '/api/categorias',
        cuerpo: {
          nombre: 'Grupos electrógenos',
          atributos: [
            { id: null, nombre: 'Horómetro', tipoDato: 'NUMERO', unidad: 'h', opciones: null, obligatorio: true },
            { id: null, nombre: 'Combustible', tipoDato: 'LISTA', unidad: null, opciones: ['Diésel', 'Nafta', 'Eléctrico'], obligatorio: false },
          ],
        },
      },
    ])
  })

  it('cada dato tiene nombre, tipo y obligatorio; la unidad aparece solo en NUMERO y las opciones solo en LISTA', async () => {
    servidorCategorias()
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Maquinaria pesada')

    const formulario = await abrirNueva(usuario)
    const grupo = await agregarDato(usuario, formulario, { nombre: 'Dato' })
    const tipo = within(grupo).getByLabelText('Tipo *')
    expect(within(tipo).getAllByRole('option').map((o) => o.textContent)).toEqual(['Texto', 'Número', 'Fecha', 'Lista'])
    expect(within(grupo).getByLabelText('Obligatorio')).not.toBeChecked()
    expect(within(grupo).queryByLabelText('Unidad')).not.toBeInTheDocument()
    expect(within(grupo).queryByLabelText('Opciones')).not.toBeInTheDocument()

    await usuario.selectOptions(tipo, 'Número')
    expect(within(grupo).getByLabelText('Unidad')).toBeInTheDocument()
    expect(within(grupo).queryByLabelText('Opciones')).not.toBeInTheDocument()

    await usuario.selectOptions(tipo, 'Lista')
    expect(within(grupo).queryByLabelText('Unidad')).not.toBeInTheDocument()
    expect(within(grupo).getByLabelText('Opciones')).toBeInTheDocument()

    await usuario.selectOptions(tipo, 'Fecha')
    expect(within(grupo).queryByLabelText('Unidad')).not.toBeInTheDocument()
    expect(within(grupo).queryByLabelText('Opciones')).not.toBeInTheDocument()
  })

  it('antes de enviar avisa nombre vacío, lista con una sola opción y dos datos con el mismo nombre', async () => {
    const { pedidos } = servidorCategorias()
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Maquinaria pesada')

    const formulario = await abrirNueva(usuario)
    const lista = await agregarDato(usuario, formulario, { nombre: 'Combustible', tipo: 'Lista', opciones: 'Diésel' })
    const repetido = await agregarDato(usuario, formulario, { nombre: 'combustible' })
    // Con el error a la vista la etiqueta también lo incluye: el campo se busca antes de guardar.
    const nombre = within(formulario).getByLabelText('Nombre *')
    await guardar(usuario, formulario)

    expect(await within(nombre.closest('label')!).findByText('El nombre es obligatorio.')).toBeInTheDocument()
    expect(
      within(lista).getByText('Una lista necesita entre 2 y 20 opciones distintas, de hasta 60 caracteres.'),
    ).toBeInTheDocument()
    expect(within(repetido).getByText('Hay dos datos con el mismo nombre.')).toBeInTheDocument()
    expect(guardados(pedidos)).toEqual([])
  })

  it('un 400 del servidor muestra cada mensaje en su campo, también atributos[n].campo y atributos', async () => {
    servidorCategorias({
      alGuardar: () => ({
        status: 400,
        cuerpo: {
          codigo: 'VALIDACION',
          mensaje: 'El nombre no puede superar 80 caracteres.',
          campos: {
            nombre: 'El nombre no puede superar 80 caracteres.',
            atributos: 'Una categoría admite hasta 15 datos.',
            'atributos[0].unidad': 'La unidad solo aplica a datos numéricos.',
            'atributos[1].opciones': 'Solo las listas llevan opciones.',
          },
        },
      }),
    })
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Maquinaria pesada')

    const formulario = await abrirNueva(usuario, 'Grupos electrógenos')
    const primero = await agregarDato(usuario, formulario, { nombre: 'Instalación', tipo: 'Fecha' })
    const segundo = await agregarDato(usuario, formulario, { nombre: 'Notas' })
    const nombre = within(formulario).getByLabelText('Nombre *')
    await guardar(usuario, formulario)

    expect(await within(nombre.closest('label')!).findByText('El nombre no puede superar 80 caracteres.')).toBeInTheDocument()
    expect(within(primero).getByText('La unidad solo aplica a datos numéricos.')).toBeInTheDocument()
    expect(within(segundo).getByText('Solo las listas llevan opciones.')).toBeInTheDocument()
    expect(within(formulario).getByText('Una categoría admite hasta 15 datos.')).toBeInTheDocument()
    expect(within(segundo).queryByText('La unidad solo aplica a datos numéricos.')).not.toBeInTheDocument()
    expect(screen.queryByText('Categoría guardada.')).not.toBeInTheDocument()
  })

  it('un 409 CATEGORIA_DUPLICADA aparece arriba del formulario con su mensaje', async () => {
    servidorCategorias({
      alGuardar: () => ({ status: 409, cuerpo: { codigo: 'CATEGORIA_DUPLICADA', mensaje: 'Ya existe una categoría con ese nombre.' } }),
    })
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Maquinaria pesada')

    const formulario = await abrirNueva(usuario, 'MAQUINARIA PESADA')
    await guardar(usuario, formulario)

    const aviso = await within(formulario).findByText('Ya existe una categoría con ese nombre.')
    expect(aviso).toHaveAttribute('role', 'alert')
    const nombre = within(formulario).getByLabelText('Nombre *')
    expect(aviso.compareDocumentPosition(nombre) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(screen.queryByText('Categoría guardada.')).not.toBeInTheDocument()
  })

  it('al editar carga los datos en orden; en un dato ya creado el tipo aparece deshabilitado y en uno nuevo no', async () => {
    const { pedidos } = servidorCategorias()
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirEdicion(usuario, 'Maquinaria pesada')

    expect(pedidos).toContainEqual({ metodo: 'GET', url: '/api/categorias/c-1', cuerpo: undefined })
    expect(within(formulario).getByLabelText('Nombre *')).toHaveValue('Maquinaria pesada')
    const horometro = dato(formulario, 1)
    expect(within(horometro).getByLabelText('Nombre del dato *')).toHaveValue('Horómetro')
    expect(within(horometro).getByLabelText('Tipo *')).toBeDisabled()
    expect(within(horometro).getByLabelText('Tipo *')).toHaveDisplayValue('Número')
    expect(within(horometro).getByLabelText('Unidad')).toHaveValue('h')
    expect(within(horometro).getByLabelText('Obligatorio')).toBeChecked()
    const combustible = dato(formulario, 2)
    expect(within(combustible).getByLabelText('Tipo *')).toBeDisabled()
    expect(within(combustible).getByLabelText('Opciones')).toHaveValue('Diésel, Nafta, Eléctrico')
    expect(within(combustible).getByLabelText('Obligatorio')).not.toBeChecked()

    const nuevo = await agregarDato(usuario, formulario, { nombre: 'Potencia' })
    expect(within(nuevo).getByLabelText('Tipo *')).toBeEnabled()
  })

  it('agregar un dato al editar lo deja al final y se envía sin id, con los existentes por su id', async () => {
    const { pedidos } = servidorCategorias()
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirEdicion(usuario, 'Maquinaria pesada')
    await agregarDato(usuario, formulario, { nombre: 'Fecha de instalación', tipo: 'Fecha' })
    await guardar(usuario, formulario)

    expect(await screen.findByRole('status')).toHaveTextContent('Categoría guardada.')
    expect(guardados(pedidos)).toEqual([
      {
        metodo: 'PUT',
        url: '/api/categorias/c-1',
        cuerpo: {
          nombre: 'Maquinaria pesada',
          atributos: [
            { id: 'aa01', nombre: 'Horómetro', tipoDato: 'NUMERO', unidad: 'h', opciones: null, obligatorio: true },
            { id: 'aa02', nombre: 'Combustible', tipoDato: 'LISTA', unidad: null, opciones: ['Diésel', 'Nafta', 'Eléctrico'], obligatorio: false },
            { id: null, nombre: 'Fecha de instalación', tipoDato: 'FECHA', unidad: null, opciones: null, obligatorio: false },
          ],
        },
      },
    ])
  })

  it('las flechas suben y bajan un dato (deshabilitadas en los extremos) y el orden se envía así', async () => {
    const { pedidos } = servidorCategorias()
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirEdicion(usuario, 'Maquinaria pesada')
    expect(within(formulario).getByRole('button', { name: 'Subir dato 1' })).toBeDisabled()
    expect(within(formulario).getByRole('button', { name: 'Bajar dato 2' })).toBeDisabled()

    await usuario.click(within(formulario).getByRole('button', { name: 'Bajar dato 1' }))
    expect(within(dato(formulario, 1)).getByLabelText('Nombre del dato *')).toHaveValue('Combustible')
    expect(within(dato(formulario, 2)).getByLabelText('Nombre del dato *')).toHaveValue('Horómetro')

    await usuario.click(within(formulario).getByRole('button', { name: 'Subir dato 2' }))
    await usuario.click(within(formulario).getByRole('button', { name: 'Bajar dato 1' }))
    await guardar(usuario, formulario)

    await screen.findByRole('status')
    const cuerpo = guardados(pedidos)[0].cuerpo as CategoriaRequest
    expect(cuerpo.atributos.map((a) => a.id)).toEqual(['aa02', 'aa01'])
  })

  it('al quitar un dato que ya existe avisa que dejará de pedirse; quitar uno nuevo no avisa', async () => {
    const { pedidos } = servidorCategorias()
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirEdicion(usuario, 'Maquinaria pesada')
    await agregarDato(usuario, formulario, { nombre: 'Potencia' })
    await usuario.click(within(formulario).getByRole('button', { name: 'Quitar dato 3' }))
    expect(within(formulario).queryByText(AVISO_QUITAR)).not.toBeInTheDocument()

    await usuario.click(within(formulario).getByRole('button', { name: 'Quitar dato 1' }))
    expect(within(formulario).getByText(AVISO_QUITAR)).toBeInTheDocument()
    expect(within(formulario).queryByRole('group', { name: 'Dato 2' })).not.toBeInTheDocument()
    expect(within(dato(formulario, 1)).getByLabelText('Nombre del dato *')).toHaveValue('Combustible')

    await guardar(usuario, formulario)
    await screen.findByText('Categoría guardada.')
    const cuerpo = guardados(pedidos)[0].cuerpo as CategoriaRequest
    expect(cuerpo.atributos.map((a) => a.id)).toEqual(['aa02'])
  })

  it.each([
    [409, 'ATRIBUTO_TIPO_NO_EDITABLE', 'No se puede cambiar el tipo de un dato ya creado.'],
    [404, 'ATRIBUTO_NO_ENCONTRADO', 'El dato aa01 no pertenece a esta categoría.'],
    [404, 'CATEGORIA_NO_ENCONTRADA', 'La categoría no existe.'],
  ])('un %i %s al editar aparece arriba del formulario con su mensaje', async (status, codigo, mensaje) => {
    servidorCategorias({ alGuardar: () => ({ status, cuerpo: { codigo, mensaje } }) })
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirEdicion(usuario, 'Maquinaria pesada')
    await guardar(usuario, formulario)

    expect(await within(formulario).findByRole('alert')).toHaveTextContent(mensaje)
    expect(screen.queryByText('Categoría guardada.')).not.toBeInTheDocument()
  })

  it('con 15 datos "Agregar dato" queda deshabilitado', async () => {
    const quince = Array.from({ length: 15 }, (_, i): Atributo => ({ ...HOROMETRO, id: `d${i}`, nombre: `Dato ${i}`, posicion: i + 1 }))
    servidorCategorias({ inicial: [categoria('c-9', 'Completa', quince)] })
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirEdicion(usuario, 'Completa')

    expect(within(formulario).getByRole('button', { name: 'Agregar dato' })).toBeDisabled()
    expect(within(formulario).getByText('Hasta 15 datos.')).toBeInTheDocument()
  })

  it('"Dar de baja" pide "¿Dar de baja la categoría {nombre}?"; cancelar no da de baja y aceptar la saca de la lista', async () => {
    const { pedidos } = servidorCategorias()
    const confirmar = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true)
    const usuario = userEvent.setup()
    renderizar()

    const boton = await screen.findByRole('button', { name: 'Dar de baja la categoría Energía' })
    await usuario.click(boton)
    expect(confirmar).toHaveBeenCalledWith('¿Dar de baja la categoría Energía?')
    expect(pedidos.filter((p) => p.metodo === 'DELETE')).toEqual([])

    await usuario.click(boton)
    expect(pedidos).toContainEqual({ metodo: 'DELETE', url: '/api/categorias/c-2', cuerpo: undefined })
    await vi.waitFor(() => expect(screen.queryByText('Energía')).not.toBeInTheDocument())
    expect(screen.getByText('Maquinaria pesada')).toBeInTheDocument()
  })

  it('un 409 CATEGORIA_CON_EQUIPOS al dar de baja muestra su mensaje y la categoría sigue en la lista', async () => {
    const mensaje = 'No se puede dar de baja: la categoría tiene equipos activos.'
    servidorCategorias({
      equipos: { 'c-1': 3 },
      alDarDeBaja: () => ({ status: 409, cuerpo: { codigo: 'CATEGORIA_CON_EQUIPOS', mensaje } }),
    })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const usuario = userEvent.setup()
    renderizar()

    await usuario.click(await screen.findByRole('button', { name: 'Dar de baja la categoría Maquinaria pesada' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(mensaje)
    expect(screen.getByText('Maquinaria pesada')).toBeInTheDocument()
  })
})

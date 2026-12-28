// @vitest-environment jsdom
import { QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { crearQueryClient } from '../../app/queryClient'
import { paginar, parametros, simularApi, type Pedido, type RespuestaFalsa } from '../../test/apiFalsa'
import type { CategoriaResumen } from './categoriasApi'
import type { ItemChecklist, TipoServicio, TipoServicioRequest } from './tiposServicioApi'
import { TiposServicioPage } from './TiposServicioPage'

const AVISO_FIJO = 'Los cambios se aplican a las OT que crees desde ahora. Las OT ya creadas no cambian.'
const DUPLICADO = 'Ya existe un tipo de servicio con ese nombre en la categoría.'

const MAQUINARIA = { id: 'c-1', nombre: 'Maquinaria pesada' }
const CLIMA = { id: 'c-2', nombre: 'Climatización' }
const CATEGORIAS: CategoriaResumen[] = [
  { ...CLIMA, activo: true, cantidadEquipos: 0 },
  { ...MAQUINARIA, activo: true, cantidadEquipos: 0 },
]

const item = (posicion: number, texto: string, cambios: Partial<ItemChecklist> = {}): ItemChecklist => ({
  posicion,
  texto,
  tipoRespuesta: 'SI_NO',
  opciones: null,
  unidad: null,
  obligatorio: true,
  ...cambios,
})

const PREVENTIVO: TipoServicio = {
  id: 't-1',
  nombre: 'Mantenimiento preventivo 250 h',
  categoria: MAQUINARIA,
  fotosAntesMinimas: 1,
  fotosDespuesMinimas: 2,
  activo: true,
  items: [
    item(1, '¿El filtro de aire está limpio?'),
    item(2, 'Presión de aceite', { tipoRespuesta: 'NUMERO', unidad: 'psi' }),
    item(3, 'Estado de las correas', { tipoRespuesta: 'OPCION', opciones: ['Bueno', 'Regular', 'Malo'], obligatorio: false }),
  ],
}
const CARGA_GAS: TipoServicio = {
  id: 't-2',
  nombre: 'Carga de gas',
  categoria: CLIMA,
  fotosAntesMinimas: 1,
  fotosDespuesMinimas: 1,
  activo: true,
  items: [item(1, '¿Hay pérdidas?')],
}

interface OpcionesServidor {
  inicial?: TipoServicio[]
  /** Respuesta al alta, la edición o la clonación; si no se indica, responde como la API. */
  alGuardar?: (pedido: Pedido) => RespuestaFalsa | undefined
}

// Servidor simulado de /api/categorias (solo la lista) y /api/tipos-servicio: lista filtrada por categoría, texto y
// activo; detalle; alta (409 TIPO_SERVICIO_DUPLICADO si el nombre ya está activo en la categoría); edición; baja;
// clonación.
function servidorTipos({ inicial = [PREVENTIVO, CARGA_GAS], alGuardar }: OpcionesServidor = {}) {
  let tipos = [...inicial]
  let siguiente = 1
  const duplicado = (categoriaId: string, nombre: string, salvo?: string) =>
    tipos.some((t) => t.activo && t.id !== salvo && t.categoria.id === categoriaId && t.nombre.toLowerCase() === nombre.toLowerCase())
  const conflicto = { status: 409, cuerpo: { codigo: 'TIPO_SERVICIO_DUPLICADO', mensaje: DUPLICADO } }
  const conPosicion = (items: TipoServicioRequest['items']) => items.map((it, i) => ({ ...it, posicion: i + 1 }))
  return simularApi((pedido) => {
    const { metodo, url } = pedido
    const cuerpo = pedido.cuerpo as TipoServicioRequest & { nombre: string }
    if (metodo === 'GET' && url.startsWith('/api/categorias?')) {
      const p = parametros(url)
      return { status: 200, cuerpo: paginar(CATEGORIAS, Number(p.get('pagina')), Number(p.get('tamano'))) }
    }
    if (metodo === 'GET' && url.startsWith('/api/tipos-servicio?')) {
      const p = parametros(url)
      const texto = (p.get('texto') ?? '').toLowerCase()
      const categoriaId = p.get('categoriaId')
      const filtrados = tipos
        .filter((t) => String(t.activo) === p.get('activo') && t.nombre.toLowerCase().includes(texto))
        .filter((t) => !categoriaId || t.categoria.id === categoriaId)
        .sort((a, b) => a.nombre.localeCompare(b.nombre))
        .map(({ items, ...t }) => ({ ...t, cantidadItems: items.length }))
      return { status: 200, cuerpo: paginar(filtrados, Number(p.get('pagina')), Number(p.get('tamano'))) }
    }
    const respuesta = metodo === 'GET' || metodo === 'DELETE' ? undefined : alGuardar?.(pedido)
    if (respuesta) return respuesta
    if (metodo === 'POST' && url === '/api/tipos-servicio') {
      if (duplicado(cuerpo.categoriaId!, cuerpo.nombre)) return conflicto
      const categoria = [MAQUINARIA, CLIMA].find((c) => c.id === cuerpo.categoriaId)!
      const { categoriaId: _, ...resto } = cuerpo
      const nuevo: TipoServicio = { ...resto, id: `t-nuevo-${siguiente++}`, categoria, activo: true, items: conPosicion(cuerpo.items) }
      tipos = [...tipos, nuevo]
      return { status: 201, cuerpo: nuevo }
    }
    const clonacion = /^\/api\/tipos-servicio\/([^/]+)\/clonaciones$/.exec(url)
    const id = clonacion ? clonacion[1] : decodeURIComponent(url.split('/').at(-1)!)
    const existente = tipos.find((t) => t.id === id)
    if (!existente) return { status: 404, cuerpo: { codigo: 'TIPO_SERVICIO_NO_ENCONTRADO', mensaje: 'El tipo de servicio no existe.' } }
    if (clonacion) {
      if (duplicado(existente.categoria.id, cuerpo.nombre)) return conflicto
      const clon = { ...existente, id: `t-clon-${siguiente++}`, nombre: cuerpo.nombre, activo: true }
      tipos = [...tipos, clon]
      return { status: 201, cuerpo: clon }
    }
    if (metodo === 'GET') return { status: 200, cuerpo: existente }
    if (metodo === 'PUT') {
      if (duplicado(existente.categoria.id, cuerpo.nombre, id)) return conflicto
      const editado = { ...existente, ...cuerpo, items: conPosicion(cuerpo.items) }
      tipos = tipos.map((t) => (t.id === id ? editado : t))
      return { status: 200, cuerpo: editado }
    }
    if (metodo === 'DELETE') {
      tipos = tipos.map((t) => (t.id === id ? { ...t, activo: false } : t))
      return { status: 204 }
    }
    return { status: 404, cuerpo: { codigo: 'NO_ENCONTRADO', mensaje: 'No existe.' } }
  })
}

const renderizar = () =>
  render(
    <QueryClientProvider client={crearQueryClient()}>
      <TiposServicioPage />
    </QueryClientProvider>,
  )

type Usuario = ReturnType<typeof userEvent.setup>

const itemDe = (formulario: HTMLElement, n: number) => within(formulario).getByRole('group', { name: `Ítem ${n}` })
const guardados = (pedidos: Pedido[]) => pedidos.filter((p) => p.metodo === 'POST' || p.metodo === 'PUT')

async function completarItem(
  usuario: Usuario,
  grupo: HTMLElement,
  { texto, tipo, unidad, opciones, obligatorio = false }: { texto: string; tipo?: string; unidad?: string; opciones?: string; obligatorio?: boolean },
) {
  await usuario.type(within(grupo).getByLabelText('Texto del ítem *'), texto)
  if (tipo) await usuario.selectOptions(within(grupo).getByLabelText('Respuesta *'), tipo)
  if (unidad) await usuario.type(within(grupo).getByLabelText('Unidad'), unidad)
  if (opciones) await usuario.type(within(grupo).getByLabelText('Opciones'), opciones)
  if (obligatorio) await usuario.click(within(grupo).getByLabelText('Obligatorio'))
}

async function agregarItem(usuario: Usuario, formulario: HTMLElement, valores: Parameters<typeof completarItem>[2]) {
  await usuario.click(within(formulario).getByRole('button', { name: 'Agregar ítem' }))
  const grupo = within(formulario).getAllByRole('group', { name: /^Ítem \d+$/ }).at(-1)!
  await completarItem(usuario, grupo, valores)
  return grupo
}

async function abrirNuevo(usuario: Usuario) {
  await screen.findByText('Carga de gas')
  await usuario.click(screen.getByRole('button', { name: 'Nuevo tipo de servicio' }))
  const formulario = screen.getByRole('region', { name: 'Nuevo tipo de servicio' })
  // Espera a que lleguen las categorías activas.
  await within(formulario).findByRole('option', { name: 'Maquinaria pesada' })
  return formulario
}

async function abrirEdicion(usuario: Usuario, nombre: string) {
  await usuario.click(await screen.findByRole('button', { name: `Editar el tipo de servicio ${nombre}` }))
  const formulario = await screen.findByRole('region', { name: 'Editar tipo de servicio' })
  await within(formulario).findByRole('group', { name: 'Ítem 1' })
  return formulario
}

const guardar = (usuario: Usuario, formulario: HTMLElement) =>
  usuario.click(within(formulario).getByRole('button', { name: 'Guardar tipo de servicio' }))

describe('TiposServicioPage: interacción (CU-14)', () => {
  beforeEach(() => localStorage.clear())
  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
  })

  it('la lista muestra nombre, categoría y cantidad de ítems, con "Nuevo tipo de servicio", "Editar", "Clonar" y "Dar de baja"', async () => {
    const { pedidos } = servidorTipos()
    renderizar()

    expect(screen.getByRole('heading', { name: 'Tipos de servicio', level: 1 })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Nuevo tipo de servicio' })).toBeInTheDocument()
    const fila = (await screen.findByText('Mantenimiento preventivo 250 h')).closest('tr')!
    expect(within(fila).getByText('Maquinaria pesada')).toBeInTheDocument()
    expect(within(fila).getByText('3')).toBeInTheDocument()
    expect(within(fila).getByText('Activo')).toBeInTheDocument()
    const nombre = 'Mantenimiento preventivo 250 h'
    expect(within(fila).getByRole('button', { name: `Editar el tipo de servicio ${nombre}` })).toHaveTextContent('Editar')
    expect(within(fila).getByRole('button', { name: `Clonar el tipo de servicio ${nombre}` })).toHaveTextContent('Clonar')
    expect(within(fila).getByRole('button', { name: `Dar de baja el tipo de servicio ${nombre}` })).toHaveTextContent('Dar de baja')
    expect(within(screen.getByText('Carga de gas').closest('tr')!).getByText('Climatización')).toBeInTheDocument()
    expect(pedidos.map((p) => p.url)).toContain('/api/tipos-servicio?categoriaId=&texto=&activo=true&pagina=0&tamano=20')
  })

  it('filtra por categoría (las activas), por texto y muestra los dados de baja con su estado en texto', async () => {
    const dadoDeBaja = { ...CARGA_GAS, id: 't-3', nombre: 'Instalación split', activo: false }
    const { pedidos } = servidorTipos({ inicial: [PREVENTIVO, CARGA_GAS, dadoDeBaja] })
    const usuario = userEvent.setup()
    renderizar()
    await screen.findByText('Carga de gas')

    const filtro = screen.getByLabelText('Categoría')
    await within(filtro).findByRole('option', { name: 'Climatización' })
    expect(within(filtro).getAllByRole('option').map((o) => o.textContent)).toEqual(['Todas', 'Climatización', 'Maquinaria pesada'])
    expect(pedidos.map((p) => p.url)).toContain('/api/categorias?texto=&activo=true&pagina=0&tamano=100')

    await usuario.selectOptions(filtro, 'Maquinaria pesada')
    await vi.waitFor(() => expect(screen.queryByText('Carga de gas')).not.toBeInTheDocument())
    expect(screen.getByText('Mantenimiento preventivo 250 h')).toBeInTheDocument()
    expect(pedidos.at(-1)!.url).toBe('/api/tipos-servicio?categoriaId=c-1&texto=&activo=true&pagina=0&tamano=20')

    await usuario.selectOptions(filtro, 'Todas')
    await usuario.type(screen.getByLabelText('Buscar'), 'gas')
    expect(await screen.findByText('Carga de gas')).toBeInTheDocument()
    await vi.waitFor(() => expect(screen.queryByText('Mantenimiento preventivo 250 h')).not.toBeInTheDocument())
    expect(pedidos.at(-1)!.url).toBe('/api/tipos-servicio?categoriaId=&texto=gas&activo=true&pagina=0&tamano=20')

    await usuario.clear(screen.getByLabelText('Buscar'))
    await usuario.selectOptions(screen.getByLabelText('Estado'), 'Dados de baja')
    const fila = (await screen.findByText('Instalación split')).closest('tr')!
    expect(within(fila).getByText('Dado de baja')).toBeInTheDocument()
    expect(within(fila).queryByRole('button')).not.toBeInTheDocument()
  })

  it('crea un tipo de servicio con los ítems en el orden cargado y sus fotos mínimas, y muestra "Tipo de servicio guardado."', async () => {
    const { pedidos } = servidorTipos()
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirNuevo(usuario)
    expect(within(formulario).getByRole('note')).toHaveTextContent(AVISO_FIJO)
    await usuario.selectOptions(within(formulario).getByLabelText('Categoría *'), 'Maquinaria pesada')
    await usuario.type(within(formulario).getByLabelText('Nombre *'), 'Mantenimiento correctivo')
    await usuario.clear(within(formulario).getByLabelText('Fotos mínimas antes *'))
    await usuario.type(within(formulario).getByLabelText('Fotos mínimas antes *'), '2')
    await usuario.clear(within(formulario).getByLabelText('Fotos mínimas después *'))
    await usuario.type(within(formulario).getByLabelText('Fotos mínimas después *'), '3')
    await completarItem(usuario, itemDe(formulario, 1), { texto: '¿El filtro de aire está limpio?', obligatorio: true })
    await agregarItem(usuario, formulario, { texto: 'Presión de aceite', tipo: 'Número', unidad: 'psi', obligatorio: true })
    await agregarItem(usuario, formulario, { texto: 'Estado de las correas', tipo: 'Opción', opciones: 'Bueno, Regular, Malo' })
    await agregarItem(usuario, formulario, { texto: 'Número de serie', tipo: 'Texto' })
    await guardar(usuario, formulario)

    expect(await screen.findByRole('status')).toHaveTextContent('Tipo de servicio guardado.')
    expect(screen.queryByRole('region', { name: 'Nuevo tipo de servicio' })).not.toBeInTheDocument()
    expect(await screen.findByText('Mantenimiento correctivo')).toBeInTheDocument()
    expect(guardados(pedidos)).toEqual([
      {
        metodo: 'POST',
        url: '/api/tipos-servicio',
        cuerpo: {
          categoriaId: 'c-1',
          nombre: 'Mantenimiento correctivo',
          fotosAntesMinimas: 2,
          fotosDespuesMinimas: 3,
          items: [
            { texto: '¿El filtro de aire está limpio?', tipoRespuesta: 'SI_NO', opciones: null, unidad: null, obligatorio: true },
            { texto: 'Presión de aceite', tipoRespuesta: 'NUMERO', opciones: null, unidad: 'psi', obligatorio: true },
            { texto: 'Estado de las correas', tipoRespuesta: 'OPCION', opciones: ['Bueno', 'Regular', 'Malo'], unidad: null, obligatorio: false },
            { texto: 'Número de serie', tipoRespuesta: 'TEXTO', opciones: null, unidad: null, obligatorio: false },
          ],
        },
      },
    ])
  })

  it('el mismo nombre en otra categoría se guarda', async () => {
    servidorTipos()
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirNuevo(usuario)
    await usuario.selectOptions(within(formulario).getByLabelText('Categoría *'), 'Climatización')
    await usuario.type(within(formulario).getByLabelText('Nombre *'), 'Mantenimiento preventivo 250 h')
    await completarItem(usuario, itemDe(formulario, 1), { texto: '¿Hay pérdidas?' })
    await guardar(usuario, formulario)

    expect(await screen.findByRole('status')).toHaveTextContent('Tipo de servicio guardado.')
  })

  it('cada ítem tiene texto, respuesta y obligatorio; la unidad solo en NUMERO y las opciones solo en OPCION', async () => {
    servidorTipos()
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirNuevo(usuario)
    const grupo = itemDe(formulario, 1)
    const tipo = within(grupo).getByLabelText('Respuesta *')
    expect(within(tipo).getAllByRole('option').map((o) => o.textContent)).toEqual(['Sí / No', 'Opción', 'Número', 'Texto'])
    expect(within(grupo).getByLabelText('Texto del ítem *')).toHaveValue('')
    expect(within(grupo).getByLabelText('Obligatorio')).not.toBeChecked()
    expect(within(grupo).queryByLabelText('Unidad')).not.toBeInTheDocument()
    expect(within(grupo).queryByLabelText('Opciones')).not.toBeInTheDocument()

    await usuario.selectOptions(tipo, 'Número')
    expect(within(grupo).getByLabelText('Unidad')).toBeInTheDocument()
    expect(within(grupo).queryByLabelText('Opciones')).not.toBeInTheDocument()
    await usuario.selectOptions(tipo, 'Opción')
    expect(within(grupo).queryByLabelText('Unidad')).not.toBeInTheDocument()
    expect(within(grupo).getByLabelText('Opciones')).toBeInTheDocument()
    await usuario.selectOptions(tipo, 'Texto')
    expect(within(grupo).queryByLabelText('Unidad')).not.toBeInTheDocument()
    expect(within(grupo).queryByLabelText('Opciones')).not.toBeInTheDocument()
  })

  it('antes de enviar avisa categoría, texto vacío, OPCION con una opción y fotos fuera de 1 a 5', async () => {
    const { pedidos } = servidorTipos()
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirNuevo(usuario)
    const categoria = within(formulario).getByLabelText('Categoría *')
    const antes = within(formulario).getByLabelText('Fotos mínimas antes *')
    const despues = within(formulario).getByLabelText('Fotos mínimas después *')
    await usuario.type(within(formulario).getByLabelText('Nombre *'), 'Revisión')
    await usuario.clear(antes)
    await usuario.type(antes, '0')
    await usuario.clear(despues)
    await usuario.type(despues, '6')
    const opcion = await agregarItem(usuario, formulario, { texto: 'Estado', tipo: 'Opción', opciones: 'Bueno' })
    await guardar(usuario, formulario)

    expect(await within(categoria.closest('label')!).findByText('La categoría es obligatoria.')).toBeInTheDocument()
    expect(within(antes.closest('label')!).getByText('Las fotos mínimas de antes deben estar entre 1 y 5.')).toBeInTheDocument()
    expect(within(despues.closest('label')!).getByText('Las fotos mínimas de después deben estar entre 1 y 5.')).toBeInTheDocument()
    expect(within(itemDe(formulario, 1)).getByText('El texto del ítem es obligatorio.')).toBeInTheDocument()
    expect(within(opcion).getByText('Una lista necesita entre 2 y 20 opciones distintas, de hasta 60 caracteres.')).toBeInTheDocument()
    expect(guardados(pedidos)).toEqual([])
  })

  it('sin ítems avisa "El checklist necesita entre 1 y 50 ítems." y no envía', async () => {
    const { pedidos } = servidorTipos()
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirNuevo(usuario)
    await usuario.selectOptions(within(formulario).getByLabelText('Categoría *'), 'Maquinaria pesada')
    await usuario.type(within(formulario).getByLabelText('Nombre *'), 'Revisión')
    await usuario.click(within(formulario).getByRole('button', { name: 'Quitar ítem 1' }))
    await guardar(usuario, formulario)

    expect(await within(formulario).findByText('El checklist necesita entre 1 y 50 ítems.')).toBeInTheDocument()
    expect(guardados(pedidos)).toEqual([])
  })

  it('un 400 del servidor muestra cada mensaje en su campo, también items[n].campo', async () => {
    servidorTipos({
      alGuardar: () => ({
        status: 400,
        cuerpo: {
          codigo: 'VALIDACION',
          mensaje: 'Solo los ítems de opciones llevan opciones.',
          campos: {
            'items[0].opciones': 'Solo los ítems de opciones llevan opciones.',
            'items[1].unidad': 'La unidad solo aplica a ítems numéricos.',
            fotosAntesMinimas: 'Las fotos mínimas de antes deben estar entre 1 y 5.',
            items: 'El checklist necesita entre 1 y 50 ítems.',
          },
        },
      }),
    })
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirNuevo(usuario)
    await usuario.selectOptions(within(formulario).getByLabelText('Categoría *'), 'Maquinaria pesada')
    await usuario.type(within(formulario).getByLabelText('Nombre *'), 'Revisión')
    const antes = within(formulario).getByLabelText('Fotos mínimas antes *')
    await completarItem(usuario, itemDe(formulario, 1), { texto: '¿Funciona?' })
    const segundo = await agregarItem(usuario, formulario, { texto: 'Observación', tipo: 'Texto' })
    await guardar(usuario, formulario)

    expect(await within(itemDe(formulario, 1)).findByText('Solo los ítems de opciones llevan opciones.')).toBeInTheDocument()
    expect(within(segundo).getByText('La unidad solo aplica a ítems numéricos.')).toBeInTheDocument()
    expect(within(antes.closest('label')!).getByText('Las fotos mínimas de antes deben estar entre 1 y 5.')).toBeInTheDocument()
    expect(within(formulario).getByText('El checklist necesita entre 1 y 50 ítems.')).toBeInTheDocument()
    expect(screen.queryByText('Tipo de servicio guardado.')).not.toBeInTheDocument()
  })

  it.each([
    ['TIPO_SERVICIO_DUPLICADO', DUPLICADO],
    ['CATEGORIA_INACTIVA', 'La categoría está dada de baja.'],
  ])('un 409 %s al crear aparece arriba del formulario con su mensaje', async (codigo, mensaje) => {
    servidorTipos({ alGuardar: () => ({ status: 409, cuerpo: { codigo, mensaje } }) })
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirNuevo(usuario)
    await usuario.selectOptions(within(formulario).getByLabelText('Categoría *'), 'Maquinaria pesada')
    const nombre = within(formulario).getByLabelText('Nombre *')
    await usuario.type(nombre, 'Revisión')
    await completarItem(usuario, itemDe(formulario, 1), { texto: '¿Funciona?' })
    await guardar(usuario, formulario)

    const aviso = await within(formulario).findByText(mensaje)
    expect(aviso).toHaveAttribute('role', 'alert')
    expect(aviso.compareDocumentPosition(nombre) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(screen.queryByText('Tipo de servicio guardado.')).not.toBeInTheDocument()
  })

  it('al editar carga sus valores, muestra la categoría sin poder cambiarla y el aviso fijo', async () => {
    const { pedidos } = servidorTipos()
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirEdicion(usuario, 'Mantenimiento preventivo 250 h')

    expect(pedidos).toContainEqual({ metodo: 'GET', url: '/api/tipos-servicio/t-1', cuerpo: undefined })
    expect(within(formulario).getByRole('note')).toHaveTextContent(AVISO_FIJO)
    expect(within(formulario).queryByLabelText('Categoría *')).not.toBeInTheDocument()
    expect(within(formulario).getByText('Maquinaria pesada')).toBeInTheDocument()
    expect(within(formulario).getByLabelText('Nombre *')).toHaveValue('Mantenimiento preventivo 250 h')
    expect(within(formulario).getByLabelText('Fotos mínimas antes *')).toHaveValue(1)
    expect(within(formulario).getByLabelText('Fotos mínimas después *')).toHaveValue(2)
    expect(within(itemDe(formulario, 1)).getByLabelText('Texto del ítem *')).toHaveValue('¿El filtro de aire está limpio?')
    expect(within(itemDe(formulario, 1)).getByLabelText('Obligatorio')).toBeChecked()
    expect(within(itemDe(formulario, 2)).getByLabelText('Respuesta *')).toHaveDisplayValue('Número')
    expect(within(itemDe(formulario, 2)).getByLabelText('Unidad')).toHaveValue('psi')
    expect(within(itemDe(formulario, 3)).getByLabelText('Opciones')).toHaveValue('Bueno, Regular, Malo')
    expect(within(itemDe(formulario, 3)).getByLabelText('Obligatorio')).not.toBeChecked()
  })

  it('al editar se suben, bajan, quitan y agregan ítems; se envía la lista completa en ese orden y sin categoriaId', async () => {
    const { pedidos } = servidorTipos()
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirEdicion(usuario, 'Mantenimiento preventivo 250 h')
    expect(within(formulario).getByRole('button', { name: 'Subir ítem 1' })).toBeDisabled()
    expect(within(formulario).getByRole('button', { name: 'Bajar ítem 3' })).toBeDisabled()
    await usuario.click(within(formulario).getByRole('button', { name: 'Subir ítem 3' }))
    expect(within(itemDe(formulario, 2)).getByLabelText('Texto del ítem *')).toHaveValue('Estado de las correas')
    await usuario.click(within(formulario).getByRole('button', { name: 'Bajar ítem 1' }))
    await usuario.click(within(formulario).getByRole('button', { name: 'Quitar ítem 3' }))
    await agregarItem(usuario, formulario, { texto: 'Temperatura', tipo: 'Número', unidad: '°C' })
    await guardar(usuario, formulario)

    expect(await screen.findByRole('status')).toHaveTextContent('Tipo de servicio guardado.')
    expect(guardados(pedidos)).toEqual([
      {
        metodo: 'PUT',
        url: '/api/tipos-servicio/t-1',
        cuerpo: {
          nombre: 'Mantenimiento preventivo 250 h',
          fotosAntesMinimas: 1,
          fotosDespuesMinimas: 2,
          items: [
            { texto: 'Estado de las correas', tipoRespuesta: 'OPCION', opciones: ['Bueno', 'Regular', 'Malo'], unidad: null, obligatorio: false },
            { texto: '¿El filtro de aire está limpio?', tipoRespuesta: 'SI_NO', opciones: null, unidad: null, obligatorio: true },
            { texto: 'Temperatura', tipoRespuesta: 'NUMERO', opciones: null, unidad: '°C', obligatorio: false },
          ],
        },
      },
    ])
  })

  it('un 400 "La categoría no se puede cambiar." al editar se muestra en el formulario', async () => {
    servidorTipos({
      alGuardar: () => ({
        status: 400,
        cuerpo: { codigo: 'VALIDACION', mensaje: 'La categoría no se puede cambiar.', campos: { categoriaId: 'La categoría no se puede cambiar.' } },
      }),
    })
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirEdicion(usuario, 'Mantenimiento preventivo 250 h')
    await guardar(usuario, formulario)

    expect(await within(formulario).findByText('La categoría no se puede cambiar.')).toHaveAttribute('role', 'alert')
  })

  it('un 404 al abrir la edición muestra "El tipo de servicio no existe."', async () => {
    const fantasma = { ...CARGA_GAS, id: 't-borrado', nombre: 'Fantasma' }
    servidorTipos({ inicial: [PREVENTIVO, CARGA_GAS, fantasma] })
    const usuario = userEvent.setup()
    renderizar()
    // El servidor lo lista pero ya no lo encuentra al consultarlo.
    vi.mocked(fetch).mockImplementationOnce(async () =>
      new Response(JSON.stringify({ codigo: 'TIPO_SERVICIO_NO_ENCONTRADO', mensaje: 'El tipo de servicio no existe.' }), { status: 404 }),
    )

    await usuario.click(await screen.findByRole('button', { name: 'Editar el tipo de servicio Fantasma' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('El tipo de servicio no existe.')
  })

  it('con 50 ítems "Agregar ítem" queda deshabilitado', async () => {
    const cincuenta = { ...PREVENTIVO, items: Array.from({ length: 50 }, (_, i) => item(i + 1, `Ítem ${i + 1}`)) }
    servidorTipos({ inicial: [cincuenta, CARGA_GAS] })
    const usuario = userEvent.setup()
    renderizar()

    const formulario = await abrirEdicion(usuario, 'Mantenimiento preventivo 250 h')

    expect(within(formulario).getByRole('button', { name: 'Agregar ítem' })).toBeDisabled()
    expect(within(formulario).getByText('Entre 1 y 50 ítems. Fotos mínimas entre 1 y 5.')).toBeInTheDocument()
  })

  it('"Clonar" pide el nombre del nuevo servicio y abre el resultado para editarlo, con los mismos ítems y fotos', async () => {
    const doce = { ...PREVENTIVO, items: Array.from({ length: 12 }, (_, i) => item(i + 1, `Ítem ${i + 1}`)) }
    const { pedidos } = servidorTipos({ inicial: [doce, CARGA_GAS] })
    const usuario = userEvent.setup()
    renderizar()

    await usuario.click(await screen.findByRole('button', { name: 'Clonar el tipo de servicio Mantenimiento preventivo 250 h' }))
    const clonar = screen.getByRole('region', { name: 'Clonar tipo de servicio' })
    expect(within(clonar).getByText('Mantenimiento preventivo 250 h')).toBeInTheDocument()
    await usuario.type(within(clonar).getByLabelText('Nombre del nuevo servicio *'), 'Mantenimiento preventivo 500 h')
    await usuario.click(within(clonar).getByRole('button', { name: 'Clonar' }))

    const formulario = await screen.findByRole('region', { name: 'Editar tipo de servicio' })
    expect(await within(formulario).findByRole('group', { name: 'Ítem 12' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Clonar tipo de servicio' })).not.toBeInTheDocument()
    expect(pedidos).toContainEqual({
      metodo: 'POST',
      url: '/api/tipos-servicio/t-1/clonaciones',
      cuerpo: { nombre: 'Mantenimiento preventivo 500 h' },
    })
    expect(within(formulario).getByLabelText('Nombre *')).toHaveValue('Mantenimiento preventivo 500 h')
    expect(within(formulario).getByText('Maquinaria pesada')).toBeInTheDocument()
    expect(within(formulario).getByLabelText('Fotos mínimas después *')).toHaveValue(2)
    expect(within(formulario).queryByRole('group', { name: 'Ítem 13' })).not.toBeInTheDocument()
    // El original sigue en la lista y el clon aparece a su lado.
    expect(await screen.findByText('Mantenimiento preventivo 500 h', { selector: 'td, td *' })).toBeInTheDocument()
    expect(screen.getByText('Mantenimiento preventivo 250 h', { selector: 'td, td *' })).toBeInTheDocument()

    await guardar(usuario, formulario)
    expect(await screen.findByRole('status')).toHaveTextContent('Tipo de servicio guardado.')
    expect(guardados(pedidos).at(-1)!.url).toMatch(/^\/api\/tipos-servicio\/t-clon-/)
  })

  it('"Clonar" con el nombre vacío avisa sin enviar; un 409 TIPO_SERVICIO_DUPLICADO aparece arriba', async () => {
    const { pedidos } = servidorTipos()
    const usuario = userEvent.setup()
    renderizar()

    await usuario.click(await screen.findByRole('button', { name: 'Clonar el tipo de servicio Carga de gas' }))
    const clonar = screen.getByRole('region', { name: 'Clonar tipo de servicio' })
    const nombre = within(clonar).getByLabelText('Nombre del nuevo servicio *')
    await usuario.click(within(clonar).getByRole('button', { name: 'Clonar' }))
    expect(await within(nombre.closest('label')!).findByText('El nombre es obligatorio.')).toBeInTheDocument()
    expect(guardados(pedidos)).toEqual([])

    await usuario.type(nombre, 'carga de GAS')
    await usuario.click(within(clonar).getByRole('button', { name: 'Clonar' }))
    expect(await within(clonar).findByText(DUPLICADO)).toHaveAttribute('role', 'alert')
    expect(screen.queryByRole('region', { name: 'Editar tipo de servicio' })).not.toBeInTheDocument()
  })

  it('"Dar de baja" pide confirmación; cancelar no da de baja y aceptar lo saca de la lista', async () => {
    const { pedidos } = servidorTipos()
    const confirmar = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true)
    const usuario = userEvent.setup()
    renderizar()

    const boton = await screen.findByRole('button', { name: 'Dar de baja el tipo de servicio Carga de gas' })
    await usuario.click(boton)
    expect(confirmar).toHaveBeenCalledWith('¿Dar de baja el tipo de servicio Carga de gas?')
    expect(pedidos.filter((p) => p.metodo === 'DELETE')).toEqual([])

    await usuario.click(boton)
    expect(pedidos).toContainEqual({ metodo: 'DELETE', url: '/api/tipos-servicio/t-2', cuerpo: undefined })
    await vi.waitFor(() => expect(screen.queryByText('Carga de gas')).not.toBeInTheDocument())
    expect(screen.getByText('Mantenimiento preventivo 250 h')).toBeInTheDocument()
  })
})

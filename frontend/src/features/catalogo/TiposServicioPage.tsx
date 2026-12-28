import { useState } from 'react'
import { mensajeDeError } from '../../api/errores'
import { paginaEnRango } from '../../shared/paginacion/paginaEnRango'
import { ClonarTipoServicioForm } from './ClonarTipoServicioForm'
import { confirmacionBajaTipoServicio, MENSAJE_TIPO_GUARDADO } from './textosTipoServicio'
import type { TipoServicio, TipoServicioRequest, TipoServicioResumen } from './tiposServicioApi'
import { TipoServicioForm } from './TipoServicioForm'
import { useCategoriasActivas } from './useCategorias'
import {
  useClonarTipoServicio,
  useDarDeBajaTipoServicio,
  useGuardarTipoServicio,
  useTipoServicio,
  useTiposServicio,
} from './useTiposServicio'

const TAMANO_PAGINA = 20

// null: sin formulario; 'nuevo': alta; { id }: edición de ese tipo de servicio (también el recién clonado).
type Edicion = null | 'nuevo' | { id: string }

const oculto = { position: 'absolute', width: 1, height: 1, overflow: 'hidden', clip: 'rect(0 0 0 0)' } as const

interface PropsEdicion {
  id: string
  guardar: (datos: TipoServicioRequest) => Promise<TipoServicio>
  onGuardado: () => void
  onCancelar: () => void
}

// La lista no trae los ítems: para editar se pide el tipo de servicio completo.
function EdicionTipoServicio({ id, guardar, onGuardado, onCancelar }: PropsEdicion) {
  const tipo = useTipoServicio(id)
  if (tipo.isPending) return <p>Cargando tipo de servicio…</p>
  if (tipo.isError) return <p role="alert" className="error-general">{mensajeDeError(tipo.error)}</p>
  return <TipoServicioForm tipo={tipo.data} guardar={guardar} onGuardado={onGuardado} onCancelar={onCancelar} />
}

/** Lista de tipos de servicio con su checklist (CU-14). */
export function TiposServicioPage() {
  const [categoriaId, setCategoriaId] = useState('')
  const [texto, setTexto] = useState('')
  const [activo, setActivo] = useState(true)
  const [pagina, setPagina] = useState(0)
  const [edicion, setEdicion] = useState<Edicion>(null)
  const [clonando, setClonando] = useState<TipoServicioResumen | null>(null)
  const [aviso, setAviso] = useState<string | null>(null)
  const [errorBaja, setErrorBaja] = useState<string | null>(null)

  const categorias = useCategoriasActivas()
  const lista = useTiposServicio({ categoriaId, texto, activo, pagina, tamano: TAMANO_PAGINA })
  const guardar = useGuardarTipoServicio()
  const darDeBaja = useDarDeBajaTipoServicio()
  const clonar = useClonarTipoServicio()

  const idEditado = edicion !== null && edicion !== 'nuevo' ? edicion.id : undefined
  const totalPaginas = lista.data?.totalPaginas ?? 0

  // Si la página quedó fuera de rango (por ejemplo, tras una baja), vuelve a la última válida.
  // Se ignoran los datos de la página anterior que se muestran mientras carga (placeholder).
  if (lista.data && !lista.isPlaceholderData) {
    const valida = paginaEnRango(pagina, lista.data.totalPaginas)
    if (valida !== pagina) setPagina(valida)
  }

  function limpiarAvisos() {
    setAviso(null)
    setErrorBaja(null)
  }

  function abrir(nueva: Exclude<Edicion, null>) {
    limpiarAvisos()
    setClonando(null)
    setEdicion(nueva)
  }

  function abrirClonacion(tipo: TipoServicioResumen) {
    limpiarAvisos()
    setEdicion(null)
    setClonando(tipo)
  }

  function alGuardar() {
    setEdicion(null)
    setAviso(MENSAJE_TIPO_GUARDADO)
  }

  async function confirmarBaja(tipo: TipoServicioResumen) {
    if (!window.confirm(confirmacionBajaTipoServicio(tipo.nombre))) return
    limpiarAvisos()
    try {
      await darDeBaja.mutateAsync(tipo.id)
      if (idEditado === tipo.id) setEdicion(null)
      if (clonando?.id === tipo.id) setClonando(null)
    } catch (e) {
      // 404, 409 TIPO_SERVICIO_OCUPADO, 401, 403: mensaje del servidor; 500 o red: genérico.
      setErrorBaja(mensajeDeError(e))
    }
  }

  const cambiarFiltro = (aplicar: () => void) => {
    aplicar()
    setPagina(0)
  }

  return (
    <div style={{ display: 'grid', gap: 'var(--espacio)' }}>
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 'var(--espacio)' }}>
        <h1 style={{ margin: 0 }}>Tipos de servicio</h1>
        <button type="button" onClick={() => abrir('nuevo')}>
          Nuevo tipo de servicio
        </button>
      </div>

      {aviso && <p role="status" style={{ margin: 0, padding: '12px var(--espacio)', border: '2px solid var(--color-borde)' }}>{aviso}</p>}
      {errorBaja && <p role="alert" className="error-general">{errorBaja}</p>}

      {edicion === 'nuevo' && (
        <TipoServicioForm
          key="nuevo"
          guardar={(datos) => guardar.mutateAsync({ datos })}
          onGuardado={alGuardar}
          onCancelar={() => setEdicion(null)}
        />
      )}
      {idEditado && (
        <EdicionTipoServicio
          key={idEditado}
          id={idEditado}
          guardar={(datos) => guardar.mutateAsync({ id: idEditado, datos })}
          onGuardado={alGuardar}
          onCancelar={() => setEdicion(null)}
        />
      )}
      {clonando && (
        <ClonarTipoServicioForm
          key={clonando.id}
          original={clonando}
          clonar={(nombre) => clonar.mutateAsync({ id: clonando.id, nombre })}
          onClonado={(clon) => {
            setClonando(null)
            setEdicion({ id: clon.id })
          }}
          onCancelar={() => setClonando(null)}
        />
      )}

      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 'var(--espacio)' }}>
        <label style={{ display: 'grid', gap: 4 }}>
          Categoría
          <select value={categoriaId} onChange={(e) => cambiarFiltro(() => setCategoriaId(e.target.value))}>
            <option value="">Todas</option>
            {categorias.data?.contenido.map((c) => (
              <option key={c.id} value={c.id}>
                {c.nombre}
              </option>
            ))}
          </select>
        </label>
        <label style={{ display: 'grid', gap: 4, flex: '1 1 240px', maxWidth: 480 }}>
          Buscar
          <input
            type="search"
            placeholder="Nombre del tipo de servicio"
            value={texto}
            onChange={(e) => cambiarFiltro(() => setTexto(e.target.value))}
          />
        </label>
        <label style={{ display: 'grid', gap: 4 }}>
          Estado
          <select value={String(activo)} onChange={(e) => cambiarFiltro(() => setActivo(e.target.value === 'true'))}>
            <option value="true">Activos</option>
            <option value="false">Dados de baja</option>
          </select>
        </label>
      </div>

      {lista.isPending && <p>Cargando tipos de servicio…</p>}
      {lista.isError && <p role="alert" className="error-general">{mensajeDeError(lista.error)}</p>}

      {lista.data && lista.data.contenido.length === 0 && <p>No hay tipos de servicio para mostrar.</p>}

      {lista.data && lista.data.contenido.length > 0 && (
        <table style={{ width: '100%', borderCollapse: 'collapse' }}>
          <thead>
            <tr style={{ textAlign: 'left', borderBottom: '2px solid var(--color-borde)' }}>
              <th scope="col">Servicio</th>
              <th scope="col">Categoría</th>
              <th scope="col">Ítems</th>
              <th scope="col">Estado</th>
              <th scope="col">
                <span style={oculto}>Acciones</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {lista.data.contenido.map((tipo) => (
              <tr key={tipo.id} style={{ borderBottom: '1px solid var(--color-suave)' }}>
                <td>
                  {idEditado === tipo.id ? (
                    <>
                      <strong>{tipo.nombre}</strong> (editando)
                    </>
                  ) : (
                    tipo.nombre
                  )}
                </td>
                <td>{tipo.categoria.nombre}</td>
                <td>{tipo.cantidadItems}</td>
                <td>{tipo.activo ? 'Activo' : 'Dado de baja'}</td>
                <td>
                  {tipo.activo && (
                    <span style={{ display: 'flex', gap: 8, justifyContent: 'flex-end', padding: '4px 0' }}>
                      <button type="button" onClick={() => abrir({ id: tipo.id })} aria-label={`Editar el tipo de servicio ${tipo.nombre}`}>
                        Editar
                      </button>
                      <button type="button" onClick={() => abrirClonacion(tipo)} aria-label={`Clonar el tipo de servicio ${tipo.nombre}`}>
                        Clonar
                      </button>
                      <button
                        type="button"
                        onClick={() => confirmarBaja(tipo)}
                        disabled={darDeBaja.isPending}
                        aria-label={`Dar de baja el tipo de servicio ${tipo.nombre}`}
                      >
                        Dar de baja
                      </button>
                    </span>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {totalPaginas > 1 && (
        <nav aria-label="Paginación" style={{ display: 'flex', alignItems: 'center', gap: 'var(--espacio)' }}>
          <button type="button" onClick={() => setPagina((p) => p - 1)} disabled={pagina === 0}>
            Anterior
          </button>
          <span>
            Página {pagina + 1} de {totalPaginas}
          </span>
          <button type="button" onClick={() => setPagina((p) => p + 1)} disabled={pagina + 1 >= totalPaginas}>
            Siguiente
          </button>
        </nav>
      )}
    </div>
  )
}

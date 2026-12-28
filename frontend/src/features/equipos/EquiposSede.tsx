import { useState } from 'react'
import { Link } from 'react-router'
import { mensajeDeError } from '../../api/errores'
import { paginaEnRango } from '../../shared/paginacion/paginaEnRango'
import { useCategoriasActivas } from '../catalogo/useCategorias'
import { enlaceTocable } from '../clientes/estilosCliente'
import type { Equipo } from './equiposApi'
import { EquipoForm } from './EquipoForm'
import { confirmacionBajaEquipo, MENSAJE_EQUIPO_GUARDADO } from './textosEquipo'
import { useDarDeBajaEquipo, useEquipos, useGuardarEquipo } from './useEquipos'

const TAMANO_PAGINA = 20

// null: sin formulario; 'nuevo': alta; Equipo: edición de ese equipo (la lista ya trae el equipo completo).
type Edicion = null | 'nuevo' | Equipo

const oculto = { position: 'absolute', width: 1, height: 1, overflow: 'hidden', clip: 'rect(0 0 0 0)' } as const

/** Equipos de una sede (CU-04). Va dentro del detalle de la sede. */
export function EquiposSede({ sedeId }: { sedeId: string }) {
  const [categoriaId, setCategoriaId] = useState('')
  const [texto, setTexto] = useState('')
  const [activo, setActivo] = useState(true)
  const [pagina, setPagina] = useState(0)
  const [edicion, setEdicion] = useState<Edicion>(null)
  const [aviso, setAviso] = useState<string | null>(null)
  const [errorBaja, setErrorBaja] = useState<string | null>(null)

  const categorias = useCategoriasActivas()
  const lista = useEquipos(sedeId, { categoriaId, texto, activo, pagina, tamano: TAMANO_PAGINA })
  const guardar = useGuardarEquipo(sedeId)
  const darDeBaja = useDarDeBajaEquipo()

  const equipoEditado = edicion !== null && edicion !== 'nuevo' ? edicion : undefined
  const totalPaginas = lista.data?.totalPaginas ?? 0

  // Si la página quedó fuera de rango (por ejemplo, tras una baja), vuelve a la última válida.
  // Se ignoran los datos de la página anterior que se muestran mientras carga (placeholder).
  if (lista.data && !lista.isPlaceholderData) {
    const valida = paginaEnRango(pagina, lista.data.totalPaginas)
    if (valida !== pagina) setPagina(valida)
  }

  function abrir(nueva: Exclude<Edicion, null>) {
    setAviso(null)
    setErrorBaja(null)
    setEdicion(nueva)
  }

  function alGuardar() {
    setEdicion(null)
    setAviso(MENSAJE_EQUIPO_GUARDADO)
  }

  async function confirmarBaja(equipo: Equipo) {
    if (!window.confirm(confirmacionBajaEquipo(equipo.codigo))) return
    setAviso(null)
    setErrorBaja(null)
    try {
      await darDeBaja.mutateAsync(equipo.id)
      if (equipoEditado?.id === equipo.id) setEdicion(null)
    } catch (e) {
      // 404, 409 EQUIPO_CON_OT_ABIERTAS, 401, 403: mensaje del servidor; 500 o red: genérico.
      setErrorBaja(mensajeDeError(e))
    }
  }

  const cambiarFiltro = (aplicar: () => void) => {
    aplicar()
    setPagina(0)
  }

  return (
    <section aria-labelledby="titulo-equipos" style={{ display: 'grid', gap: 'var(--espacio)' }}>
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 'var(--espacio)' }}>
        <h2 id="titulo-equipos" style={{ margin: 0 }}>
          Equipos
        </h2>
        <button type="button" onClick={() => abrir('nuevo')}>
          Nuevo equipo
        </button>
      </div>

      {aviso && <p role="status" style={{ margin: 0, padding: '12px var(--espacio)', border: '2px solid var(--color-borde)' }}>{aviso}</p>}
      {errorBaja && <p role="alert" className="error-general">{errorBaja}</p>}

      {edicion !== null && (
        <EquipoForm
          key={equipoEditado?.id ?? 'nuevo'}
          equipo={equipoEditado}
          categorias={categorias.data?.contenido ?? []}
          guardar={(datos) => guardar.mutateAsync({ id: equipoEditado?.id, datos })}
          onGuardado={alGuardar}
          onCancelar={() => setEdicion(null)}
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
          <input type="search" placeholder="Código o nombre" value={texto} onChange={(e) => cambiarFiltro(() => setTexto(e.target.value))} />
        </label>
        <label style={{ display: 'grid', gap: 4 }}>
          Estado
          <select value={String(activo)} onChange={(e) => cambiarFiltro(() => setActivo(e.target.value === 'true'))}>
            <option value="true">Activos</option>
            <option value="false">Dados de baja</option>
          </select>
        </label>
      </div>

      {lista.isPending && <p>Cargando equipos…</p>}
      {lista.isError && <p role="alert" className="error-general">{mensajeDeError(lista.error)}</p>}

      {lista.data && lista.data.contenido.length === 0 && <p>No hay equipos para mostrar.</p>}

      {lista.data && lista.data.contenido.length > 0 && (
        <table style={{ width: '100%', borderCollapse: 'collapse' }}>
          <thead>
            <tr style={{ textAlign: 'left', borderBottom: '2px solid var(--color-borde)' }}>
              <th scope="col">Código</th>
              <th scope="col">Nombre</th>
              <th scope="col">Categoría</th>
              <th scope="col">Estado</th>
              <th scope="col">
                <span style={oculto}>Acciones</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {lista.data.contenido.map((equipo) => (
              <tr key={equipo.id} style={{ borderBottom: '1px solid var(--color-suave)' }}>
                <td>{equipoEditado?.id === equipo.id ? <strong>{equipo.codigo}</strong> : equipo.codigo}</td>
                <td>
                  {equipo.nombre}
                  {equipoEditado?.id === equipo.id && ' (editando)'}
                </td>
                <td>{equipo.categoria.nombre}</td>
                <td>{equipo.activo ? 'Activo' : 'Dado de baja'}</td>
                <td>
                  <span style={{ display: 'flex', gap: 8, justifyContent: 'flex-end', alignItems: 'center', padding: '4px 0' }}>
                    {equipo.activo && (
                      <button type="button" onClick={() => abrir(equipo)} aria-label={`Editar el equipo ${equipo.codigo}`}>
                        Editar
                      </button>
                    )}
                    {/* El historial (CU-09) se sigue consultando aunque el equipo esté dado de baja. */}
                    <Link to={`/admin/equipos/${encodeURIComponent(equipo.id)}/historial`} style={enlaceTocable} aria-label={`Historial del equipo ${equipo.codigo}`}>
                      Historial
                    </Link>
                    {equipo.activo && (
                      <button
                        type="button"
                        onClick={() => confirmarBaja(equipo)}
                        disabled={darDeBaja.isPending}
                        aria-label={`Dar de baja el equipo ${equipo.codigo}`}
                      >
                        Dar de baja
                      </button>
                    )}
                  </span>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {totalPaginas > 1 && (
        <nav aria-label="Paginación de equipos" style={{ display: 'flex', alignItems: 'center', gap: 'var(--espacio)' }}>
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
    </section>
  )
}

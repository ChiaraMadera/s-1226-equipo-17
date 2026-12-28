import { useState } from 'react'
import { mensajeDeError } from '../../api/errores'
import { paginaEnRango } from '../../shared/paginacion/paginaEnRango'
import type { Categoria, CategoriaRequest, CategoriaResumen } from './categoriasApi'
import { CategoriaForm } from './CategoriaForm'
import { confirmacionBajaCategoria, MENSAJE_CATEGORIA_GUARDADA } from './textosCategoria'
import { useCategoria, useCategorias, useDarDeBajaCategoria, useGuardarCategoria } from './useCategorias'

const TAMANO_PAGINA = 20

// null: sin formulario; 'nuevo': alta; CategoriaResumen: edición de esa categoría.
type Edicion = null | 'nuevo' | CategoriaResumen

const oculto = { position: 'absolute', width: 1, height: 1, overflow: 'hidden', clip: 'rect(0 0 0 0)' } as const

interface PropsEdicion {
  id: string
  guardar: (datos: CategoriaRequest) => Promise<Categoria>
  onGuardado: () => void
  onCancelar: () => void
}

// La lista no trae los datos de la categoría: para editarla se pide la categoría completa.
function EdicionCategoria({ id, guardar, onGuardado, onCancelar }: PropsEdicion) {
  const categoria = useCategoria(id)
  if (categoria.isPending) return <p>Cargando categoría…</p>
  if (categoria.isError) return <p role="alert" className="error-general">{mensajeDeError(categoria.error)}</p>
  return <CategoriaForm categoria={categoria.data} guardar={guardar} onGuardado={onGuardado} onCancelar={onCancelar} />
}

/** Lista de categorías de equipo (CU-13). */
export function CategoriasPage() {
  const [texto, setTexto] = useState('')
  const [activo, setActivo] = useState(true)
  const [pagina, setPagina] = useState(0)
  const [edicion, setEdicion] = useState<Edicion>(null)
  const [aviso, setAviso] = useState<string | null>(null)
  const [errorBaja, setErrorBaja] = useState<string | null>(null)

  const lista = useCategorias({ texto, activo, pagina, tamano: TAMANO_PAGINA })
  const guardar = useGuardarCategoria()
  const darDeBaja = useDarDeBajaCategoria()

  const categoriaEditada = edicion !== null && edicion !== 'nuevo' ? edicion : undefined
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
    setAviso(MENSAJE_CATEGORIA_GUARDADA)
  }

  async function confirmarBaja(categoria: CategoriaResumen) {
    if (!window.confirm(confirmacionBajaCategoria(categoria.nombre))) return
    setAviso(null)
    setErrorBaja(null)
    try {
      await darDeBaja.mutateAsync(categoria.id)
      if (categoriaEditada?.id === categoria.id) setEdicion(null)
    } catch (e) {
      // 409 CATEGORIA_CON_EQUIPOS, 404, 401, 403: mensaje del servidor; 500 o red: genérico.
      setErrorBaja(mensajeDeError(e))
    }
  }

  return (
    <div style={{ display: 'grid', gap: 'var(--espacio)' }}>
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 'var(--espacio)' }}>
        <h1 style={{ margin: 0 }}>Categorías de equipo</h1>
        <button type="button" onClick={() => abrir('nuevo')}>
          Nueva categoría
        </button>
      </div>

      {aviso && <p role="status" style={{ margin: 0, padding: '12px var(--espacio)', border: '2px solid var(--color-borde)' }}>{aviso}</p>}
      {errorBaja && <p role="alert" className="error-general">{errorBaja}</p>}

      {edicion === 'nuevo' && (
        <CategoriaForm
          key="nuevo"
          guardar={(datos) => guardar.mutateAsync({ datos })}
          onGuardado={alGuardar}
          onCancelar={() => setEdicion(null)}
        />
      )}
      {categoriaEditada && (
        <EdicionCategoria
          key={categoriaEditada.id}
          id={categoriaEditada.id}
          guardar={(datos) => guardar.mutateAsync({ id: categoriaEditada.id, datos })}
          onGuardado={alGuardar}
          onCancelar={() => setEdicion(null)}
        />
      )}

      <div style={{ display: 'flex', flexWrap: 'wrap', gap: 'var(--espacio)' }}>
        <label style={{ display: 'grid', gap: 4, flex: '1 1 240px', maxWidth: 480 }}>
          Buscar
          <input
            type="search"
            placeholder="Nombre de la categoría"
            value={texto}
            onChange={(e) => {
              setTexto(e.target.value)
              setPagina(0)
            }}
          />
        </label>
        <label style={{ display: 'grid', gap: 4 }}>
          Estado
          <select
            value={String(activo)}
            onChange={(e) => {
              setActivo(e.target.value === 'true')
              setPagina(0)
            }}
          >
            <option value="true">Activas</option>
            <option value="false">Dadas de baja</option>
          </select>
        </label>
      </div>

      {lista.isPending && <p>Cargando categorías…</p>}
      {lista.isError && <p role="alert" className="error-general">{mensajeDeError(lista.error)}</p>}

      {lista.data && lista.data.contenido.length === 0 && <p>No hay categorías para mostrar.</p>}

      {lista.data && lista.data.contenido.length > 0 && (
        <table style={{ width: '100%', borderCollapse: 'collapse' }}>
          <thead>
            <tr style={{ textAlign: 'left', borderBottom: '2px solid var(--color-borde)' }}>
              <th scope="col">Categoría</th>
              <th scope="col">Equipos</th>
              <th scope="col">Estado</th>
              <th scope="col">
                <span style={oculto}>Acciones</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {lista.data.contenido.map((categoria) => (
              <tr key={categoria.id} style={{ borderBottom: '1px solid var(--color-suave)' }}>
                <td>
                  {categoriaEditada?.id === categoria.id ? (
                    <>
                      <strong>{categoria.nombre}</strong> (editando)
                    </>
                  ) : (
                    categoria.nombre
                  )}
                </td>
                <td>{categoria.cantidadEquipos}</td>
                <td>{categoria.activo ? 'Activa' : 'Dada de baja'}</td>
                <td>
                  {categoria.activo && (
                    <span style={{ display: 'flex', gap: 8, justifyContent: 'flex-end', padding: '4px 0' }}>
                      <button type="button" onClick={() => abrir(categoria)} aria-label={`Editar la categoría ${categoria.nombre}`}>
                        Editar
                      </button>
                      <button
                        type="button"
                        onClick={() => confirmarBaja(categoria)}
                        disabled={darDeBaja.isPending}
                        aria-label={`Dar de baja la categoría ${categoria.nombre}`}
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

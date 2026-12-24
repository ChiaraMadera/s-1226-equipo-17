import { useState } from 'react'
import { mensajeDeError } from '../../api/errores'
import type { DatosTecnico } from './esquemaTecnico'
import { paginaEnRango } from '../../shared/paginacion/paginaEnRango'
import type { Tecnico } from './tecnicosApi'
import { TecnicoForm } from './TecnicoForm'
import { useDarDeBajaTecnico, useGuardarTecnico, useTecnicos } from './useTecnicos'

const TAMANO_PAGINA = 20

// null: sin formulario; 'nuevo': alta; Tecnico: edición de ese técnico.
type Edicion = null | 'nuevo' | Tecnico

export function TecnicosPage() {
  const [texto, setTexto] = useState('')
  const [pagina, setPagina] = useState(0)
  const [edicion, setEdicion] = useState<Edicion>(null)
  const [aviso, setAviso] = useState<string | null>(null)
  const [errorBaja, setErrorBaja] = useState<string | null>(null)

  const lista = useTecnicos({ texto, pagina, tamano: TAMANO_PAGINA })
  const guardar = useGuardarTecnico()
  const darDeBaja = useDarDeBajaTecnico()

  const tecnicoEditado = edicion !== null && edicion !== 'nuevo' ? edicion : undefined
  const totalPaginas = lista.data?.totalPaginas ?? 0

  // Si la página quedó fuera de rango (por ejemplo, tras una baja), vuelve a la última válida.
  // Se ignoran los datos de la página anterior que se muestran mientras carga (placeholder).
  // Se ajusta durante el render (patrón de React para estado derivado), no en un efecto.
  if (lista.data && !lista.isPlaceholderData) {
    const valida = paginaEnRango(pagina, lista.data.totalPaginas)
    if (valida !== pagina) setPagina(valida)
  }

  function abrir(nueva: Exclude<Edicion, null>) {
    setAviso(null)
    setErrorBaja(null)
    setEdicion(nueva)
  }

  async function confirmarBaja(tecnico: Tecnico) {
    if (!window.confirm(`¿Dar de baja al técnico ${tecnico.nombre}?`)) return
    setAviso(null)
    setErrorBaja(null)
    try {
      await darDeBaja.mutateAsync(tecnico.id)
      if (tecnicoEditado?.id === tecnico.id) setEdicion(null)
    } catch (e) {
      setErrorBaja(mensajeDeError(e))
    }
  }

  return (
    <main style={{ padding: 'var(--espacio)', display: 'grid', gap: 'var(--espacio)' }}>
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 'var(--espacio)' }}>
        <h1 style={{ margin: 0 }}>Técnicos</h1>
        <button type="button" onClick={() => abrir('nuevo')}>
          Nuevo técnico
        </button>
      </div>

      {aviso && <p role="status" style={{ margin: 0, padding: '12px var(--espacio)', border: '2px solid var(--color-borde)' }}>{aviso}</p>}
      {errorBaja && <p role="alert" className="error-general">{errorBaja}</p>}

      {edicion !== null && (
        <TecnicoForm
          key={tecnicoEditado?.id ?? 'nuevo'}
          tecnico={tecnicoEditado}
          guardar={(datos: DatosTecnico) => guardar.mutateAsync({ id: tecnicoEditado?.id, datos })}
          onGuardado={() => {
            setEdicion(null)
            setAviso('Técnico guardado.')
          }}
          onCancelar={() => setEdicion(null)}
        />
      )}

      <label style={{ display: 'grid', gap: 4, maxWidth: 480 }}>
        Buscar
        <input
          type="search"
          placeholder="Nombre o email"
          value={texto}
          onChange={(e) => {
            setTexto(e.target.value)
            setPagina(0)
          }}
        />
      </label>

      {lista.isPending && <p>Cargando técnicos…</p>}
      {lista.isError && <p role="alert" className="error-general">{mensajeDeError(lista.error)}</p>}

      {lista.data && lista.data.contenido.length === 0 && <p>No hay técnicos para mostrar.</p>}

      {lista.data && lista.data.contenido.length > 0 && (
        <table style={{ width: '100%', borderCollapse: 'collapse' }}>
          <thead>
            <tr style={{ textAlign: 'left', borderBottom: '2px solid var(--color-borde)' }}>
              <th scope="col">Nombre</th>
              <th scope="col">Email</th>
              <th scope="col">
                <span style={{ position: 'absolute', width: 1, height: 1, overflow: 'hidden', clip: 'rect(0 0 0 0)' }}>
                  Acciones
                </span>
              </th>
            </tr>
          </thead>
          <tbody>
            {lista.data.contenido.map((tecnico) => (
              <tr key={tecnico.id} style={{ borderBottom: '1px solid var(--color-suave)' }}>
                <td>
                  {tecnicoEditado?.id === tecnico.id ? (
                    <>
                      <strong>{tecnico.nombre}</strong> (editando)
                    </>
                  ) : (
                    tecnico.nombre
                  )}
                </td>
                <td>{tecnico.email}</td>
                <td>
                  <span style={{ display: 'flex', gap: 8, justifyContent: 'flex-end', padding: '4px 0' }}>
                    <button type="button" onClick={() => abrir(tecnico)} aria-label={`Editar a ${tecnico.nombre}`}>
                      Editar
                    </button>
                    <button
                      type="button"
                      onClick={() => confirmarBaja(tecnico)}
                      disabled={darDeBaja.isPending}
                      aria-label={`Dar de baja a ${tecnico.nombre}`}
                    >
                      Dar de baja
                    </button>
                  </span>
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
    </main>
  )
}

import { useState } from 'react'
import { Link } from 'react-router'
import { mensajeDeError } from '../../api/errores'
import { enlaceTocable } from './estilosCliente'
import type { DatosSede } from './esquemaSede'
import type { Sede } from './sedesApi'
import { SedeForm } from './SedeForm'
import { confirmacionBajaSede, MENSAJE_SEDE_GUARDADA } from './textosSede'
import { useDarDeBajaSede, useGuardarSede, useSedes } from './useSedes'

const TAMANO_PAGINA = 20

// null: sin formulario; 'nueva': alta; Sede: edición de esa sede.
type Edicion = null | 'nueva' | Sede

const oculto = { position: 'absolute', width: 1, height: 1, overflow: 'hidden', clip: 'rect(0 0 0 0)' } as const

/** Sedes de un cliente (CU-03). Va dentro del detalle del cliente (CU-02). */
export function SedesCliente({ clienteId }: { clienteId: string }) {
  const [pagina, setPagina] = useState(0)
  const [edicion, setEdicion] = useState<Edicion>(null)
  const [aviso, setAviso] = useState<string | null>(null)
  const [errorBaja, setErrorBaja] = useState<string | null>(null)

  const lista = useSedes(clienteId, { pagina, tamano: TAMANO_PAGINA })
  const guardar = useGuardarSede(clienteId)
  const darDeBaja = useDarDeBajaSede(clienteId)

  const sedeEditada = edicion !== null && edicion !== 'nueva' ? edicion : undefined
  const totalPaginas = lista.data?.totalPaginas ?? 0

  // Si la página quedó fuera de rango (por ejemplo, tras una baja), vuelve a la última válida.
  if (lista.data && !lista.isPlaceholderData && totalPaginas > 0 && pagina >= totalPaginas) {
    setPagina(totalPaginas - 1)
  }

  function abrir(nueva: Exclude<Edicion, null>) {
    setAviso(null)
    setErrorBaja(null)
    setEdicion(nueva)
  }

  async function guardarSede(datos: DatosSede) {
    await guardar.mutateAsync({ id: sedeEditada?.id, datos })
    setEdicion(null)
    setAviso(MENSAJE_SEDE_GUARDADA)
  }

  async function confirmarBaja(sede: Sede) {
    if (!window.confirm(confirmacionBajaSede(sede.nombre))) return
    setAviso(null)
    setErrorBaja(null)
    try {
      await darDeBaja.mutateAsync(sede.id)
      if (sedeEditada?.id === sede.id) setEdicion(null)
    } catch (e) {
      setErrorBaja(mensajeDeError(e))
    }
  }

  return (
    <section aria-labelledby="titulo-sedes" style={{ display: 'grid', gap: 'var(--espacio)' }}>
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 'var(--espacio)' }}>
        <h2 id="titulo-sedes" style={{ margin: 0 }}>Sedes</h2>
        <button type="button" onClick={() => abrir('nueva')}>
          Nueva sede
        </button>
      </div>

      {aviso && <p role="status" style={{ margin: 0, padding: '12px var(--espacio)', border: '2px solid var(--color-borde)' }}>{aviso}</p>}
      {errorBaja && <p role="alert" className="error-general">{errorBaja}</p>}

      {edicion !== null && (
        <section aria-labelledby="titulo-form-sede" style={{ border: '2px solid var(--color-borde)', padding: 'var(--espacio)' }}>
          <h3 id="titulo-form-sede" style={{ marginTop: 0 }}>{sedeEditada ? 'Editar sede' : 'Nueva sede'}</h3>
          <SedeForm
            key={sedeEditada?.id ?? 'nueva'}
            valoresIniciales={
              sedeEditada && {
                nombre: sedeEditada.nombre,
                direccion: sedeEditada.direccion,
                contactoNombre: sedeEditada.contactoNombre ?? '',
                contactoTelefono: sedeEditada.contactoTelefono ?? '',
              }
            }
            onGuardar={guardarSede}
            onCancelar={() => setEdicion(null)}
          />
        </section>
      )}

      {lista.isPending && <p>Cargando sedes…</p>}
      {lista.isError && <p role="alert" className="error-general">{mensajeDeError(lista.error)}</p>}

      {lista.data && lista.data.contenido.length === 0 && <p>Este cliente no tiene sedes.</p>}

      {lista.data && lista.data.contenido.length > 0 && (
        <table style={{ width: '100%', borderCollapse: 'collapse' }}>
          <thead>
            <tr style={{ textAlign: 'left', borderBottom: '2px solid var(--color-borde)' }}>
              <th scope="col">Nombre</th>
              <th scope="col">Dirección</th>
              <th scope="col">Contacto</th>
              <th scope="col">
                <span style={oculto}>Acciones</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {lista.data.contenido.map((sede) => (
              <tr key={sede.id} style={{ borderBottom: '1px solid var(--color-suave)' }}>
                <td>
                  {sedeEditada?.id === sede.id ? (
                    <>
                      <strong>{sede.nombre}</strong> (editando)
                    </>
                  ) : (
                    sede.nombre
                  )}
                </td>
                <td>{sede.direccion}</td>
                <td>{[sede.contactoNombre, sede.contactoTelefono].filter(Boolean).join(' · ')}</td>
                <td>
                  <span style={{ display: 'flex', gap: 8, justifyContent: 'flex-end', alignItems: 'center', padding: '4px 0' }}>
                    {/* CU-04: los equipos se ven dentro del detalle de la sede. */}
                    <Link to={`/admin/sedes/${encodeURIComponent(sede.id)}`} style={enlaceTocable} aria-label={`Ver los equipos de la sede ${sede.nombre}`}>
                      Equipos
                    </Link>
                    <button type="button" onClick={() => abrir(sede)} aria-label={`Editar la sede ${sede.nombre}`}>
                      Editar
                    </button>
                    <button
                      type="button"
                      onClick={() => confirmarBaja(sede)}
                      disabled={darDeBaja.isPending}
                      aria-label={`Dar de baja la sede ${sede.nombre}`}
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
        <nav aria-label="Paginación de sedes" style={{ display: 'flex', alignItems: 'center', gap: 'var(--espacio)' }}>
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

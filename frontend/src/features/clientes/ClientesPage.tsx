import { useState } from 'react'
import { Link } from 'react-router'
import { mensajeDeError } from '../../api/errores'
import { paginaEnRango } from '../../shared/paginacion/paginaEnRango'
import type { Cliente } from './clientesApi'
import { ClienteForm } from './ClienteForm'
import { enlaceTocable, SIN_DATO } from './estilosCliente'
import { confirmacionBajaCliente, MENSAJE_CLIENTE_GUARDADO } from './textosCliente'
import { useClientes, useDarDeBajaCliente, useGuardarCliente } from './useClientes'

const TAMANO_PAGINA = 20

// null: sin formulario; 'nuevo': alta; Cliente: edición de ese cliente.
type Edicion = null | 'nuevo' | Cliente

const oculto = { position: 'absolute', width: 1, height: 1, overflow: 'hidden', clip: 'rect(0 0 0 0)' } as const

/** Lista de clientes (CU-02). */
export function ClientesPage() {
  const [texto, setTexto] = useState('')
  const [pagina, setPagina] = useState(0)
  const [edicion, setEdicion] = useState<Edicion>(null)
  const [aviso, setAviso] = useState<string | null>(null)
  const [errorBaja, setErrorBaja] = useState<string | null>(null)

  const lista = useClientes({ texto, pagina, tamano: TAMANO_PAGINA })
  const guardar = useGuardarCliente()
  const darDeBaja = useDarDeBajaCliente()

  const clienteEditado = edicion !== null && edicion !== 'nuevo' ? edicion : undefined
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

  async function confirmarBaja(cliente: Cliente) {
    if (!window.confirm(confirmacionBajaCliente(cliente.nombre))) return
    setAviso(null)
    setErrorBaja(null)
    try {
      await darDeBaja.mutateAsync(cliente.id)
      if (clienteEditado?.id === cliente.id) setEdicion(null)
    } catch (e) {
      // 409 CLIENTE_CON_OT_ABIERTAS (propuesta, CU-06), 404, 401, 403: mensaje del servidor; 500 o red: genérico.
      setErrorBaja(mensajeDeError(e))
    }
  }

  return (
    <main style={{ padding: 'var(--espacio)', display: 'grid', gap: 'var(--espacio)' }}>
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 'var(--espacio)' }}>
        <h1 style={{ margin: 0 }}>Clientes</h1>
        <button type="button" onClick={() => abrir('nuevo')}>
          Nuevo cliente
        </button>
      </div>

      {aviso && <p role="status" style={{ margin: 0, padding: '12px var(--espacio)', border: '2px solid var(--color-borde)' }}>{aviso}</p>}
      {errorBaja && <p role="alert" className="error-general">{errorBaja}</p>}

      {edicion !== null && (
        <ClienteForm
          key={clienteEditado?.id ?? 'nuevo'}
          cliente={clienteEditado}
          guardar={(datos) => guardar.mutateAsync({ id: clienteEditado?.id, datos })}
          onGuardado={() => {
            setEdicion(null)
            setAviso(MENSAJE_CLIENTE_GUARDADO)
          }}
          onCancelar={() => setEdicion(null)}
        />
      )}

      <label style={{ display: 'grid', gap: 4, maxWidth: 480 }}>
        Buscar
        <input
          type="search"
          placeholder="Nombre del cliente"
          value={texto}
          onChange={(e) => {
            setTexto(e.target.value)
            setPagina(0)
          }}
        />
      </label>

      {lista.isPending && <p>Cargando clientes…</p>}
      {lista.isError && <p role="alert" className="error-general">{mensajeDeError(lista.error)}</p>}

      {lista.data && lista.data.contenido.length === 0 && <p>No hay clientes para mostrar.</p>}

      {lista.data && lista.data.contenido.length > 0 && (
        <table style={{ width: '100%', borderCollapse: 'collapse' }}>
          <thead>
            <tr style={{ textAlign: 'left', borderBottom: '2px solid var(--color-borde)' }}>
              <th scope="col">Nombre</th>
              <th scope="col">Email</th>
              <th scope="col">Teléfono</th>
              <th scope="col">
                <span style={oculto}>Acciones</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {lista.data.contenido.map((cliente) => (
              <tr key={cliente.id} style={{ borderBottom: '1px solid var(--color-suave)' }}>
                <td>
                  <Link
                    to={`/admin/clientes/${encodeURIComponent(cliente.id)}`}
                    style={enlaceTocable}
                    aria-label={`Ver el cliente ${cliente.nombre} y sus sedes`}
                  >
                    {cliente.nombre}
                  </Link>
                  {clienteEditado?.id === cliente.id && ' (editando)'}
                </td>
                <td>{cliente.email ?? SIN_DATO}</td>
                <td>{cliente.telefono ?? SIN_DATO}</td>
                <td>
                  <span style={{ display: 'flex', gap: 8, justifyContent: 'flex-end', padding: '4px 0' }}>
                    <button type="button" onClick={() => abrir(cliente)} aria-label={`Editar a ${cliente.nombre}`}>
                      Editar
                    </button>
                    <button
                      type="button"
                      onClick={() => confirmarBaja(cliente)}
                      disabled={darDeBaja.isPending}
                      aria-label={`Dar de baja a ${cliente.nombre}`}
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

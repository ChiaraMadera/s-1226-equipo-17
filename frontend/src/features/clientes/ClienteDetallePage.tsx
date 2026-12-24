import { Link, useParams } from 'react-router'
import { mensajeDeError } from '../../api/errores'
import { enlaceTocable, SIN_DATO } from './estilosCliente'
import { SedesCliente } from './SedesCliente'
import { useCliente } from './useClientes'

/** Detalle del cliente (CU-02) con sus sedes (CU-03): /admin/clientes/:clienteId. */
export function ClienteDetallePage() {
  const { clienteId = '' } = useParams()
  const cliente = useCliente(clienteId)

  return (
    <main style={{ padding: 'var(--espacio)', display: 'grid', gap: 'var(--espacio)' }}>
      <Link to="/admin/clientes" style={enlaceTocable}>
        Volver a clientes
      </Link>

      {cliente.isPending && <p>Cargando cliente…</p>}
      {/* 404 CLIENTE_NO_ENCONTRADO: "El cliente no existe."; 500 o red: mensaje genérico. */}
      {cliente.isError && <p role="alert" className="error-general">{mensajeDeError(cliente.error)}</p>}

      {cliente.data && (
        <>
          <section aria-labelledby="titulo-cliente" style={{ display: 'grid', gap: 8 }}>
            <h1 id="titulo-cliente" style={{ margin: 0 }}>
              {cliente.data.nombre}
            </h1>
            {!cliente.data.activo && <p style={{ margin: 0 }}>Estado: dado de baja</p>}
            <dl style={{ display: 'grid', gridTemplateColumns: 'max-content 1fr', gap: '4px var(--espacio)', margin: 0 }}>
              <dt>Email</dt>
              <dd style={{ margin: 0 }}>{cliente.data.email ?? SIN_DATO}</dd>
              <dt>Teléfono</dt>
              <dd style={{ margin: 0 }}>{cliente.data.telefono ?? SIN_DATO}</dd>
            </dl>
          </section>

          {/* key = el mismo id que se pasa: al pasar a otro cliente se reinicia (página, formulario abierto y avisos). */}
          <SedesCliente key={cliente.data.id} clienteId={cliente.data.id} />
        </>
      )}
    </main>
  )
}

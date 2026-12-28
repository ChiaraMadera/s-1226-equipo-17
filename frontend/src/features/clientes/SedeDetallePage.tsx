import { Link, useParams } from 'react-router'
import { mensajeDeError } from '../../api/errores'
import { EquiposSede } from '../equipos/EquiposSede'
import { enlaceTocable } from './estilosCliente'
import { useCliente } from './useClientes'
import { useSede } from './useSedes'

// El nombre del cliente de la ruta se pide solo cuando ya se conoce la sede.
function EnlaceCliente({ clienteId }: { clienteId: string }) {
  const cliente = useCliente(clienteId)
  return (
    <Link to={`/admin/clientes/${encodeURIComponent(clienteId)}`} style={enlaceTocable}>
      {cliente.data?.nombre ?? 'Cliente'}
    </Link>
  )
}

/** Detalle de la sede (CU-03) con sus equipos (CU-04): /admin/sedes/:sedeId. */
export function SedeDetallePage() {
  const { sedeId = '' } = useParams()
  const sede = useSede(sedeId)

  return (
    <main style={{ padding: 'var(--espacio)', display: 'grid', gap: 'var(--espacio)' }}>
      <nav aria-label="Ruta" style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: 8 }}>
        <Link to="/admin/clientes" style={enlaceTocable}>
          Clientes
        </Link>
        {sede.data && (
          <>
            <span aria-hidden="true">/</span>
            <EnlaceCliente clienteId={sede.data.clienteId} />
            <span aria-hidden="true">/</span>
            <span>{sede.data.nombre}</span>
          </>
        )}
      </nav>

      {sede.isPending && <p>Cargando sede…</p>}
      {/* 404 SEDE_NO_ENCONTRADA: "La sede no existe."; 500 o red: mensaje genérico. */}
      {sede.isError && <p role="alert" className="error-general">{mensajeDeError(sede.error)}</p>}

      {sede.data && (
        <>
          <section aria-labelledby="titulo-sede" style={{ display: 'grid', gap: 8 }}>
            <h1 id="titulo-sede" style={{ margin: 0 }}>
              {sede.data.nombre}
            </h1>
            {!sede.data.activo && <p style={{ margin: 0 }}>Estado: dada de baja</p>}
            <p style={{ margin: 0 }}>{sede.data.direccion}</p>
          </section>

          {/* key = id de la sede: al pasar a otra sede se reinician filtros, página, formulario y avisos. */}
          <EquiposSede key={sede.data.id} sedeId={sede.data.id} />
        </>
      )}
    </main>
  )
}

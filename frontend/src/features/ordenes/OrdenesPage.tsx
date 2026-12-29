import { Link, useLocation } from 'react-router'

/** Estado de navegación con el que vuelve "Crear OT" (CU-06) al crear una OT. */
export interface EstadoOrdenes {
  aviso?: string
}

const enlaceComoBoton = {
  display: 'inline-flex',
  alignItems: 'center',
  minHeight: 'var(--toque-minimo)',
  padding: '0 var(--espacio)',
  border: '2px solid var(--color-borde)',
  color: 'var(--color-texto)',
} as const

/**
 * Órdenes de trabajo del admin. Por ahora solo tiene la entrada a "Nueva OT" (CU-06) y el aviso "OT {numero} creada."
 * al volver de crearla; el listado y el detalle de las OT siguen pendientes (CU-07, CU-08).
 */
export function OrdenesPage() {
  const aviso = (useLocation().state as EstadoOrdenes | null)?.aviso
  return (
    <main style={{ padding: 'var(--espacio)', display: 'grid', gap: 'var(--espacio)' }}>
      <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 'var(--espacio)' }}>
        <h1 style={{ margin: 0 }}>Órdenes de trabajo</h1>
        <Link to="/admin/ordenes/nueva" style={enlaceComoBoton}>
          Nueva OT
        </Link>
      </div>
      {aviso && (
        <p role="status" style={{ margin: 0, padding: '12px var(--espacio)', border: '2px solid var(--color-borde)' }}>
          {aviso}
        </p>
      )}
      <p style={{ margin: 0 }}>Pendiente: listado de OT (CU-07, CU-08).</p>
    </main>
  )
}

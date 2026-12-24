import { useParams } from 'react-router'
import { SedesCliente } from './SedesCliente'

// Ruta temporal /admin/clientes/:clienteId/sedes hasta que exista el detalle del cliente (CU-02).
export function SedesClientePage() {
  const { clienteId = '' } = useParams()
  return (
    <main style={{ padding: 'var(--espacio)' }}>
      <SedesCliente clienteId={clienteId} />
    </main>
  )
}

import { BotonCerrarSesion } from '../features/auth/BotonCerrarSesion'
import { Link, NavLink, Outlet } from 'react-router'

export function AdminLayout() {
  return (
    <>
      <header style={{ display: 'flex', gap: 'var(--espacio)', padding: 'var(--espacio)', borderBottom: '2px solid var(--color-borde)' }}>
        <strong>FieldFlow</strong>
        <nav style={{ display: 'flex', gap: 'var(--espacio)' }}>
          <Link to="/admin/ordenes">Órdenes</Link>
          <Link to="/admin/clientes">Clientes</Link>
          <Link to="/admin/tecnicos">Técnicos</Link>
          <Link to="/admin/configuracion">Configuración</Link>
        </nav>
        <div style={{ marginLeft: 'auto' }}>
          <BotonCerrarSesion />
        </div>
      </header>
      <Outlet />
    </>
  )
}

// Submenú de Configuración: categorías de equipo (CU-13) y tipos de servicio (CU-14), como en el wireframe 12.
export function ConfiguracionLayout() {
  return (
    <main style={{ padding: 'var(--espacio)', display: 'grid', gap: 'var(--espacio)' }}>
      <nav aria-label="Configuración" style={{ display: 'flex', gap: 'var(--espacio)' }}>
        <NavLink to="categorias">Categorías de equipo</NavLink>
        <NavLink to="tipos-servicio">Tipos de servicio</NavLink>
      </nav>
      <Outlet />
    </main>
  )
}

export function TecnicoLayout() {
  return (
    <div style={{ maxWidth: 480, margin: '0 auto' }}>
      <header style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: 'var(--espacio)' }}>
        <strong>FieldFlow</strong>
        <BotonCerrarSesion />
      </header>
      <Outlet />
    </div>
  )
}

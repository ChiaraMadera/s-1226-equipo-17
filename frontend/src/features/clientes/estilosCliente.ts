// Un enlace también se toca con guantes: mide al menos lo mismo que un botón.
export const enlaceTocable = {
  display: 'inline-flex',
  alignItems: 'center',
  minHeight: 'var(--toque-minimo)',
  color: 'var(--color-texto)',
} as const

// Dato opcional ausente (email o teléfono en null), como en el wireframe.
export const SIN_DATO = '—'

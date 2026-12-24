export type Rol = 'ADMIN' | 'TECNICO'

export interface Usuario {
  id: string
  nombre: string
  email: string
  rol: Rol
}

// Lo mismo que devuelve POST /api/auth/login (CU-01).
export interface Sesion {
  token: string
  expiraEn: string // ISO-8601 UTC
  usuario: Usuario
}

const CLAVE = 'fieldflow.sesion'

function esSesion(valor: unknown): valor is Sesion {
  const s = valor as Sesion | null
  return (
    typeof s?.token === 'string' &&
    typeof s.expiraEn === 'string' &&
    (s.usuario?.rol === 'ADMIN' || s.usuario?.rol === 'TECNICO')
  )
}

// localStorage puede fallar (modo privado, almacenamiento lleno): nunca rompe la app.
// Un token vencido se conserva: el técnico sigue trabajando sin conexión y la API pedirá
// iniciar sesión de nuevo al sincronizar (401), sin borrar nada.
export function leerSesion(): Sesion | null {
  try {
    const crudo = localStorage.getItem(CLAVE)
    const valor: unknown = crudo ? JSON.parse(crudo) : null
    return esSesion(valor) ? valor : null
  } catch {
    return null
  }
}

// Vencida si expiraEn ya pasó (o no se puede leer). Solo decide si /login muestra el formulario:
// la sesión vencida no se borra y RequireRol/Inicio siguen dejando trabajar sin conexión.
export function sesionVencida(sesion: Sesion, ahora: Date = new Date()): boolean {
  const expira = Date.parse(sesion.expiraEn)
  return !(expira > ahora.getTime())
}

export function guardarSesion(sesion: Sesion): void {
  try {
    localStorage.setItem(CLAVE, JSON.stringify(sesion))
  } catch {
    /* sin almacenamiento: la sesión dura lo que la pestaña */
  }
}

export function cerrarSesion(): void {
  try {
    localStorage.removeItem(CLAVE)
  } catch {
    /* nada que hacer */
  }
}

export function rutaInicial(rol: Rol): string {
  return rol === 'ADMIN' ? '/admin/ordenes' : '/tecnico/mis-ot'
}

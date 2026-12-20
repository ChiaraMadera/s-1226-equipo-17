import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { Navigate, useNavigate } from 'react-router'
import { api, ApiError } from '../../api/cliente'
import { esquemaLogin, type DatosLogin as Datos } from './esquemaLogin'
import { guardarSesion, leerSesion, rutaInicial, sesionVencida, type Sesion } from './sesion'

const MENSAJE_INESPERADO = 'Ocurrió un error inesperado. Intenta nuevamente.'

export function LoginPage() {
  const navigate = useNavigate()
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<Datos>({ resolver: zodResolver(esquemaLogin) })

  // Con sesión vencida se muestra el formulario para volver a entrar; la sesión guardada no se borra.
  const sesion = leerSesion()
  if (sesion && !sesionVencida(sesion)) return <Navigate to={rutaInicial(sesion.usuario.rol)} replace />

  async function ingresar(datos: Datos) {
    setErrorGeneral(null)
    try {
      const respuesta = await api<Sesion>('/api/auth/login', { method: 'POST', body: JSON.stringify(datos) })
      guardarSesion(respuesta)
      navigate(rutaInicial(respuesta.usuario.rol), { replace: true })
    } catch (e) {
      if (e instanceof ApiError && e.status === 400 && e.error.campos) {
        for (const [campo, mensaje] of Object.entries(e.error.campos)) {
          if (campo === 'email' || campo === 'password') setError(campo, { message: mensaje })
        }
      } else if (e instanceof ApiError && e.status !== 500) {
        setErrorGeneral(e.error.mensaje)
      } else {
        setErrorGeneral(MENSAJE_INESPERADO)
      }
    }
  }

  return (
    <main style={{ padding: 'var(--espacio)', maxWidth: 400, margin: '0 auto' }}>
      <h1>Iniciar sesión</h1>
      <form onSubmit={handleSubmit(ingresar)} noValidate style={{ display: 'grid', gap: 'var(--espacio)' }}>
        {errorGeneral && <p role="alert" className="error-general">{errorGeneral}</p>}

        <label style={{ display: 'grid', gap: 4 }}>
          Email
          <input type="email" autoComplete="username" aria-invalid={!!errors.email} {...register('email')} />
          {errors.email && <span role="alert" className="error-campo">{errors.email.message}</span>}
        </label>

        <label style={{ display: 'grid', gap: 4 }}>
          Contraseña
          <input
            type="password"
            autoComplete="current-password"
            aria-invalid={!!errors.password}
            {...register('password')}
          />
          {errors.password && <span role="alert" className="error-campo">{errors.password.message}</span>}
        </label>

        <button type="submit" disabled={isSubmitting}>
          Ingresar
        </button>
      </form>
    </main>
  )
}

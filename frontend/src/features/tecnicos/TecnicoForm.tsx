import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { ApiError } from '../../api/cliente'
import { mensajeDeError } from '../../api/errores'
import {
  esquemaCrearTecnico,
  esquemaEditarTecnico,
  MAXIMO_CARACTERES_PASSWORD,
  MINIMO_CARACTERES_PASSWORD,
  type DatosTecnico,
} from './esquemaTecnico'
import type { Tecnico } from './tecnicosApi'

const AYUDA_EDICION = 'Dejar vacío para no cambiarla'
const CAMPOS: (keyof DatosTecnico)[] = ['nombre', 'email', 'password']

interface Props {
  /** Si viene, el formulario edita ese técnico; si no, crea uno nuevo. */
  tecnico?: Tecnico
  guardar: (datos: DatosTecnico) => Promise<Tecnico>
  onGuardado: (tecnico: Tecnico) => void
  onCancelar: () => void
}

export function TecnicoForm({ tecnico, guardar, onGuardado, onCancelar }: Props) {
  const editando = !!tecnico
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  // En la edición la contraseña empieza vacía: vacía = conservar la actual.
  const iniciales: DatosTecnico = { nombre: tecnico?.nombre ?? '', email: tecnico?.email ?? '', password: '' }
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<DatosTecnico>({
    resolver: zodResolver(editando ? esquemaEditarTecnico : esquemaCrearTecnico),
    defaultValues: iniciales,
  })

  async function enviar(datos: DatosTecnico) {
    setErrorGeneral(null)
    try {
      onGuardado(await guardar(datos))
    } catch (e) {
      if (e instanceof ApiError && e.status === 400 && e.error.campos) {
        const campos = Object.entries(e.error.campos).filter(([campo]) => CAMPOS.includes(campo as keyof DatosTecnico))
        for (const [campo, mensaje] of campos) setError(campo as keyof DatosTecnico, { message: mensaje })
        if (campos.length === 0) setErrorGeneral(e.error.mensaje)
      } else {
        // 404 TECNICO_NO_ENCONTRADO, 409 EMAIL_DUPLICADO, 401, 403...; 500 o red: mensaje genérico.
        setErrorGeneral(mensajeDeError(e))
      }
    }
  }

  return (
    <section aria-labelledby="titulo-form-tecnico" style={{ border: '2px solid var(--color-borde)', padding: 'var(--espacio)' }}>
      <h2 id="titulo-form-tecnico" style={{ marginTop: 0 }}>
        {editando ? 'Editar técnico' : 'Nuevo técnico'}
      </h2>
      <form onSubmit={handleSubmit(enviar)} noValidate style={{ display: 'grid', gap: 'var(--espacio)' }}>
        {errorGeneral && <p role="alert" className="error-general">{errorGeneral}</p>}

        <label style={{ display: 'grid', gap: 4 }}>
          Nombre *
          <input
            type="text"
            autoComplete="off"
            defaultValue={iniciales.nombre}
            aria-invalid={!!errors.nombre}
            {...register('nombre')}
          />
          {errors.nombre && <span role="alert" className="error-campo">{errors.nombre.message}</span>}
        </label>

        <label style={{ display: 'grid', gap: 4 }}>
          Email *
          <input
            type="email"
            autoComplete="off"
            defaultValue={iniciales.email}
            aria-invalid={!!errors.email}
            {...register('email')}
          />
          {errors.email && <span role="alert" className="error-campo">{errors.email.message}</span>}
        </label>

        <label style={{ display: 'grid', gap: 4 }}>
          {editando ? 'Contraseña' : 'Contraseña *'}
          <input
            type="password"
            autoComplete="new-password"
            aria-invalid={!!errors.password}
            placeholder={editando ? AYUDA_EDICION : undefined}
            aria-describedby={editando ? 'ayuda-password-edicion ayuda-password' : 'ayuda-password'}
            {...register('password')}
          />
          {editando && (
            <span id="ayuda-password-edicion" style={{ color: 'var(--color-suave)' }}>
              {AYUDA_EDICION}
            </span>
          )}
          <span id="ayuda-password" style={{ color: 'var(--color-suave)' }}>
            Entre {MINIMO_CARACTERES_PASSWORD} y {MAXIMO_CARACTERES_PASSWORD} caracteres, con letras y números.
          </span>
          {errors.password && <span role="alert" className="error-campo">{errors.password.message}</span>}
        </label>

        <div style={{ display: 'flex', gap: 'var(--espacio)', justifyContent: 'flex-end' }}>
          <button type="button" onClick={onCancelar} disabled={isSubmitting}>
            Cancelar
          </button>
          <button type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Guardando…' : 'Guardar técnico'}
          </button>
        </div>
      </form>
    </section>
  )
}

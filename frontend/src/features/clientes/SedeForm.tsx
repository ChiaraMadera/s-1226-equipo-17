import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { separarErroresSede } from './erroresSede'
import { esquemaSede, type DatosSede, type DatosSedeFormulario } from './esquemaSede'

type Props = {
  valoresIniciales?: Partial<DatosSedeFormulario>
  /** Si falla, el error del servidor se muestra en el campo (400) o arriba del formulario (resto). */
  onGuardar: (datos: DatosSede) => Promise<void>
  onCancelar?: () => void
}

const campo = { display: 'grid', gap: 4 } as const

// Formulario de crear/editar sede (CU-03).
export function SedeForm({ valoresIniciales, onGuardar, onCancelar }: Props) {
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  const iniciales: DatosSedeFormulario = {
    nombre: '',
    direccion: '',
    contactoNombre: '',
    contactoTelefono: '',
    ...valoresIniciales,
  }
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<DatosSedeFormulario, unknown, DatosSede>({
    resolver: zodResolver(esquemaSede),
    defaultValues: iniciales,
  })
  // defaultValue también en el input: así el HTML inicial ya trae los valores (RHF los asigna recién al montar).
  const registrar = (nombre: keyof DatosSedeFormulario) => ({
    defaultValue: iniciales[nombre],
    ...register(nombre),
  })

  async function enviar(datos: DatosSede) {
    setErrorGeneral(null)
    try {
      await onGuardar(datos)
    } catch (e) {
      const { campos, general } = separarErroresSede(e)
      for (const [nombre, mensaje] of campos) setError(nombre, { message: mensaje })
      setErrorGeneral(general)
    }
  }

  return (
    <form onSubmit={handleSubmit(enviar)} noValidate style={{ display: 'grid', gap: 'var(--espacio)' }}>
      {errorGeneral && <p role="alert" className="error-general">{errorGeneral}</p>}

      <label style={campo}>
        Nombre
        <input type="text" aria-invalid={!!errors.nombre} {...registrar('nombre')} />
        {errors.nombre && <span role="alert" className="error-campo">{errors.nombre.message}</span>}
      </label>

      <label style={campo}>
        Dirección
        <input type="text" aria-invalid={!!errors.direccion} {...registrar('direccion')} />
        {errors.direccion && <span role="alert" className="error-campo">{errors.direccion.message}</span>}
      </label>

      <label style={campo}>
        Nombre de contacto
        <input type="text" aria-invalid={!!errors.contactoNombre} {...registrar('contactoNombre')} />
        {errors.contactoNombre && (
          <span role="alert" className="error-campo">{errors.contactoNombre.message}</span>
        )}
      </label>

      <label style={campo}>
        Teléfono de contacto
        <input type="tel" aria-invalid={!!errors.contactoTelefono} {...registrar('contactoTelefono')} />
        {errors.contactoTelefono && (
          <span role="alert" className="error-campo">{errors.contactoTelefono.message}</span>
        )}
      </label>

      <div style={{ display: 'flex', gap: 'var(--espacio)', justifyContent: 'flex-end' }}>
        {onCancelar && (
          <button type="button" onClick={onCancelar} disabled={isSubmitting}>
            Cancelar
          </button>
        )}
        <button type="submit" disabled={isSubmitting}>
          Guardar
        </button>
      </div>
    </form>
  )
}

import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { separarErroresClonacion } from './erroresTipoServicio'
import { esquemaClonacion, type DatosClonacion } from './esquemaTipoServicio'
import { MensajeError } from './MensajeError'
import type { TipoServicio, TipoServicioResumen } from './tiposServicioApi'

interface Props {
  original: TipoServicioResumen
  clonar: (nombre: string) => Promise<TipoServicio>
  onClonado: (clon: TipoServicio) => void
  onCancelar: () => void
}

/** "Clonar" pide el nombre del nuevo servicio (CU-14); el resultado se abre para editarlo. */
export function ClonarTipoServicioForm({ original, clonar, onClonado, onCancelar }: Props) {
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<DatosClonacion>({ resolver: zodResolver(esquemaClonacion), defaultValues: { nombre: '' } })

  async function enviar({ nombre }: DatosClonacion) {
    setErrorGeneral(null)
    try {
      onClonado(await clonar(nombre))
    } catch (e) {
      // 409 TIPO_SERVICIO_DUPLICADO o CATEGORIA_INACTIVA, 404: arriba con su mensaje.
      const { campos, general } = separarErroresClonacion(e)
      for (const [, mensaje] of campos) setError('nombre', { message: mensaje })
      setErrorGeneral(general)
    }
  }

  return (
    <section aria-labelledby="titulo-clonar-tipo" style={{ border: '2px solid var(--color-borde)', padding: 'var(--espacio)' }}>
      <h2 id="titulo-clonar-tipo" style={{ marginTop: 0 }}>
        Clonar tipo de servicio
      </h2>
      <form onSubmit={handleSubmit(enviar)} noValidate style={{ display: 'grid', gap: 'var(--espacio)' }}>
        {errorGeneral && <p role="alert" className="error-general">{errorGeneral}</p>}
        <p style={{ margin: 0 }}>
          Original: <strong>{original.nombre}</strong> ({original.categoria.nombre})
        </p>
        <label style={{ display: 'grid', gap: 4, maxWidth: 480 }}>
          Nombre del nuevo servicio *
          <input type="text" autoComplete="off" aria-invalid={!!errors.nombre} {...register('nombre')} />
          <MensajeError mensaje={errors.nombre?.message} />
        </label>
        <div style={{ display: 'flex', gap: 'var(--espacio)', justifyContent: 'flex-end' }}>
          <button type="button" onClick={onCancelar} disabled={isSubmitting}>
            Cancelar
          </button>
          <button type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Clonando…' : 'Clonar'}
          </button>
        </div>
      </form>
    </section>
  )
}

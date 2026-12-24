import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { ApiError } from '../../api/cliente'
import { mensajeDeError } from '../../api/errores'
import type { Cliente } from './clientesApi'
import { esquemaCliente, type DatosCliente, type DatosClienteFormulario } from './esquemaCliente'

type CampoCliente = keyof DatosClienteFormulario
const CAMPOS: CampoCliente[] = ['nombre', 'email', 'telefono']

interface Props {
  /** Si viene, el formulario edita ese cliente; si no, crea uno nuevo. */
  cliente?: Cliente
  guardar: (datos: DatosCliente) => Promise<Cliente>
  onGuardado: (cliente: Cliente) => void
  onCancelar: () => void
}

const campo = { display: 'grid', gap: 4 } as const

// Formulario de crear/editar cliente (CU-02).
export function ClienteForm({ cliente, guardar, onGuardado, onCancelar }: Props) {
  const editando = !!cliente
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  const iniciales: DatosClienteFormulario = {
    nombre: cliente?.nombre ?? '',
    email: cliente?.email ?? '',
    telefono: cliente?.telefono ?? '',
  }
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<DatosClienteFormulario, unknown, DatosCliente>({
    resolver: zodResolver(esquemaCliente),
    defaultValues: iniciales,
  })
  // defaultValue también en el input: así el HTML inicial ya trae los valores (RHF los asigna recién al montar).
  const registrar = (nombre: CampoCliente) => ({ defaultValue: iniciales[nombre], ...register(nombre) })

  async function enviar(datos: DatosCliente) {
    setErrorGeneral(null)
    try {
      onGuardado(await guardar(datos))
    } catch (e) {
      if (e instanceof ApiError && e.status === 400) {
        const campos = Object.entries(e.error.campos ?? {}).filter((par): par is [CampoCliente, string] =>
          CAMPOS.includes(par[0] as CampoCliente),
        )
        for (const [nombre, mensaje] of campos) setError(nombre, { message: mensaje })
        if (campos.length === 0) setErrorGeneral(e.error.mensaje)
      } else {
        // 404 CLIENTE_NO_ENCONTRADO, 401, 403...; 500 o red: mensaje genérico.
        setErrorGeneral(mensajeDeError(e))
      }
    }
  }

  return (
    <section aria-labelledby="titulo-form-cliente" style={{ border: '2px solid var(--color-borde)', padding: 'var(--espacio)' }}>
      <h2 id="titulo-form-cliente" style={{ marginTop: 0 }}>
        {editando ? 'Editar cliente' : 'Nuevo cliente'}
      </h2>
      <form onSubmit={handleSubmit(enviar)} noValidate style={{ display: 'grid', gap: 'var(--espacio)' }}>
        {errorGeneral && <p role="alert" className="error-general">{errorGeneral}</p>}

        <label style={campo}>
          Nombre *
          <input type="text" autoComplete="off" aria-invalid={!!errors.nombre} {...registrar('nombre')} />
          {errors.nombre && <span role="alert" className="error-campo">{errors.nombre.message}</span>}
        </label>

        <label style={campo}>
          Email
          <input type="email" autoComplete="off" aria-invalid={!!errors.email} {...registrar('email')} />
          {errors.email && <span role="alert" className="error-campo">{errors.email.message}</span>}
        </label>

        <label style={campo}>
          Teléfono
          <input type="tel" autoComplete="off" aria-invalid={!!errors.telefono} {...registrar('telefono')} />
          {errors.telefono && <span role="alert" className="error-campo">{errors.telefono.message}</span>}
        </label>

        <div style={{ display: 'flex', gap: 'var(--espacio)', justifyContent: 'flex-end' }}>
          <button type="button" onClick={onCancelar} disabled={isSubmitting}>
            Cancelar
          </button>
          <button type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Guardando…' : 'Guardar cliente'}
          </button>
        </div>
      </form>
    </section>
  )
}

import { useState } from 'react'
import { useNavigate } from 'react-router'
import { cerrarSesionConservandoDatos, cerrarSesionSinPendientes, hayDatosSinSubir } from './cierreSesion'

export function BotonCerrarSesion() {
  const navigate = useNavigate()
  const [advertir, setAdvertir] = useState(false)

  async function pedirCierre() {
    if (await hayDatosSinSubir()) {
      setAdvertir(true)
      return
    }
    await cerrarSesionSinPendientes()
    navigate('/login', { replace: true })
  }

  async function confirmar() {
    await cerrarSesionConservandoDatos()
    navigate('/login', { replace: true })
  }

  return (
    <>
      <button type="button" onClick={pedirCierre}>
        Cerrar sesión
      </button>
      {advertir && (
        <div role="alertdialog" aria-modal="true" aria-labelledby="aviso-datos-sin-subir" style={estiloDialogo}>
          <div style={{ background: 'var(--color-fondo)', border: '2px solid var(--color-borde)', padding: 'var(--espacio)', maxWidth: 420 }}>
            <p id="aviso-datos-sin-subir">
              Tienes datos sin subir. Si cierras sesión ahora, quedarán guardados en este celular hasta que vuelvas a
              entrar.
            </p>
            <div style={{ display: 'flex', gap: 'var(--espacio)', justifyContent: 'flex-end' }}>
              <button type="button" onClick={() => setAdvertir(false)} autoFocus>
                Cancelar
              </button>
              <button type="button" onClick={confirmar}>
                Cerrar sesión
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  )
}

const estiloDialogo = {
  position: 'fixed',
  inset: 0,
  display: 'grid',
  placeItems: 'center',
  padding: 'var(--espacio)',
  background: 'rgb(0 0 0 / 0.4)',
} as const

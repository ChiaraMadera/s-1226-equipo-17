/**
 * Error de un campo de los formularios de catálogo: texto explícito, el color solo lo refuerza. Con `id`, el campo lo
 * puede señalar con `aria-errormessage` (equipos, CU-04).
 */
export function MensajeError({ mensaje, id }: { mensaje?: string; id?: string }) {
  return mensaje ? (
    <span id={id} role="alert" className="error-campo">
      {mensaje}
    </span>
  ) : null
}

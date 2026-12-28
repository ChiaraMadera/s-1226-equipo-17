/** Error de un campo de los formularios de catálogo: texto explícito, el color solo lo refuerza. */
export function MensajeError({ mensaje }: { mensaje?: string }) {
  return mensaje ? (
    <span role="alert" className="error-campo">
      {mensaje}
    </span>
  ) : null
}

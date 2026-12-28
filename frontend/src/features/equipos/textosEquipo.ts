// Textos de la pantalla de equipos (CU-04). El issue #4 no define mensaje de guardado ni texto de confirmación de la
// baja: siguen el mismo formato que sedes (CU-03) y categorías (CU-13). La ayuda del formulario es la del wireframe 10.
export const MENSAJE_EQUIPO_GUARDADO = 'Equipo guardado.'
export const AYUDA_DATOS_CATEGORIA = 'Los datos cambian según la categoría elegida. Al editar, la categoría no se puede cambiar.'

export const confirmacionBajaEquipo = (codigo: string) => `¿Dar de baja el equipo ${codigo}?`

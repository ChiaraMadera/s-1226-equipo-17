// Textos de la pantalla Crear OT (CU-06). El aviso de OT creada es el del issue #6.
export const mensajeOrdenCreada = (numero: number) => `OT ${numero} creada.`

// El issue #6 pide confirmar antes de salir ("Salir antes de confirmar descarta todo, previa confirmación") pero no trae
// el texto: es una propuesta, con el mismo estilo que las confirmaciones de baja.
export const CONFIRMACION_SALIR = '¿Salir sin crear la OT? Se descarta todo lo cargado.'

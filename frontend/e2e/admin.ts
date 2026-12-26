import { expect, type Page } from '@playwright/test'

// Admin inicial que crea el backend con ADMIN_INICIAL_EMAIL y ADMIN_INICIAL_PASSWORD.
export const ADMIN_EMAIL = process.env.E2E_ADMIN_EMAIL ?? 'admin@fieldflow.local'
export const ADMIN_PASSWORD = process.env.E2E_ADMIN_PASSWORD ?? 'admin12345'

export async function iniciarSesion(page: Page, email: string, password: string) {
  await page.goto('/login')
  await page.getByLabel('Email').fill(email)
  await page.getByLabel('Contraseña').fill(password)
  await page.getByRole('button', { name: 'Ingresar' }).click()
}

export async function iniciarSesionComoAdmin(page: Page) {
  await iniciarSesion(page, ADMIN_EMAIL, ADMIN_PASSWORD)
  await expect(page).toHaveURL(/\/admin\/ordenes$/)
}

/**
 * Ejecuta `disparar` (por ejemplo, el clic en "Dar de baja"), acepta el diálogo que abre y
 * devuelve su tipo y su texto para que el test los compare.
 * El diálogo se acepta antes de comparar: un texto equivocado falla en el `expect` del test
 * con el texto real a la vista, en lugar de dejar el diálogo abierto hasta el timeout.
 */
export async function aceptarConfirmacion(page: Page, disparar: () => Promise<unknown>) {
  const dialogoAbierto = page.waitForEvent('dialog')
  // Si la acción falla antes de abrir el diálogo, el error que importa es el de la acción.
  dialogoAbierto.catch(() => {})
  // Con un diálogo abierto el clic no termina hasta aceptarlo: no se espera la acción primero.
  const accion = disparar()
  const dialogo = await Promise.race([dialogoAbierto, accion.then(() => dialogoAbierto)])
  const confirmacion = { tipo: dialogo.type(), mensaje: dialogo.message() }
  await dialogo.accept()
  await accion
  return confirmacion
}

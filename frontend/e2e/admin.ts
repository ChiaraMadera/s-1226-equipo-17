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

/** Acepta el próximo `window.confirm` y comprueba su texto exacto. */
export function aceptarConfirmacion(page: Page, texto: string) {
  page.once('dialog', async (dialogo) => {
    expect(dialogo.type()).toBe('confirm')
    expect(dialogo.message()).toBe(texto)
    await dialogo.accept()
  })
}

import { expect, test } from '@playwright/test'
import { ADMIN_EMAIL, iniciarSesion } from './admin.ts'

// CU-01: con credenciales malas se queda en el login y muestra el 401 arriba del formulario.
test('login con contraseña incorrecta muestra "Email o contraseña incorrectos."', async ({ page }) => {
  await iniciarSesion(page, ADMIN_EMAIL, `incorrecta-${Date.now()}`)

  await expect(page.getByRole('alert')).toHaveText('Email o contraseña incorrectos.')
  await expect(page).toHaveURL(/\/login$/)
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
})

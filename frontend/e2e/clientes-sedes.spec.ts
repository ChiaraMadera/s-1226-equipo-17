import { expect, test } from '@playwright/test'
import { aceptarConfirmacion, iniciarSesionComoAdmin } from './admin.ts'

// Flujo principal del admin (CU-01, CU-02 y CU-03) contra el backend real.
// Los nombres llevan la hora para que el test se pueda repetir contra la misma base.
test('admin crea un cliente, le agrega una sede, la edita, la da de baja y da de baja al cliente', async ({ page }) => {
  const sufijo = `${Date.now()}`
  const cliente = `Cliente E2E ${sufijo}`
  const sede = `Sede E2E ${sufijo}`
  const sedeEditada = `Sede E2E editada ${sufijo}`

  await iniciarSesionComoAdmin(page)

  // Crear cliente (CU-02).
  await page.getByRole('link', { name: 'Clientes', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Clientes', level: 1 })).toBeVisible()
  await page.getByRole('button', { name: 'Nuevo cliente' }).click()
  const formCliente = page.getByRole('region', { name: 'Nuevo cliente' })
  await formCliente.getByLabel('Nombre *').fill(cliente)
  await formCliente.getByLabel('Email').fill(`e2e-${sufijo}@fieldflow.test`)
  await formCliente.getByRole('button', { name: 'Guardar cliente' }).click()
  await expect(page.getByRole('status')).toHaveText('Cliente guardado.')

  // Abrir su detalle.
  await page.getByLabel('Buscar').fill(cliente)
  await page.getByRole('link', { name: `Ver el cliente ${cliente} y sus sedes` }).click()
  await expect(page.getByRole('heading', { name: cliente, level: 1 })).toBeVisible()
  await expect(page.getByText('Este cliente no tiene sedes.')).toBeVisible()

  // Crear sede (CU-03).
  await page.getByRole('button', { name: 'Nueva sede' }).click()
  const formSede = page.getByRole('region', { name: 'Nueva sede' })
  await formSede.getByLabel('Nombre', { exact: true }).fill(sede)
  await formSede.getByLabel('Dirección').fill('Av. Siempre Viva 742')
  await formSede.getByRole('button', { name: 'Guardar' }).click()
  await expect(page.getByRole('status')).toHaveText('Sede guardada.')
  await expect(page.getByRole('cell', { name: sede, exact: true })).toBeVisible()

  // Editarla.
  await page.getByRole('button', { name: `Editar la sede ${sede}` }).click()
  const formEdicion = page.getByRole('region', { name: 'Editar sede' })
  await expect(formEdicion.getByLabel('Nombre', { exact: true })).toHaveValue(sede)
  await formEdicion.getByLabel('Nombre', { exact: true }).fill(sedeEditada)
  await formEdicion.getByRole('button', { name: 'Guardar' }).click()
  await expect(page.getByRole('status')).toHaveText('Sede guardada.')
  await expect(page.getByRole('cell', { name: sedeEditada, exact: true })).toBeVisible()
  await expect(page.getByRole('cell', { name: sede, exact: true })).toHaveCount(0)

  // Dar de baja la sede.
  const bajaSede = await aceptarConfirmacion(page, () =>
    page.getByRole('button', { name: `Dar de baja la sede ${sedeEditada}` }).click(),
  )
  expect(bajaSede).toEqual({ tipo: 'confirm', mensaje: `¿Dar de baja la sede ${sedeEditada}?` })
  await expect(page.getByText('Este cliente no tiene sedes.')).toBeVisible()

  // Dar de baja el cliente: deja de aparecer en la lista.
  await page.getByRole('link', { name: 'Volver a clientes' }).click()
  await page.getByLabel('Buscar').fill(cliente)
  const bajaCliente = await aceptarConfirmacion(page, () =>
    page.getByRole('button', { name: `Dar de baja a ${cliente}` }).click(),
  )
  expect(bajaCliente).toEqual({ tipo: 'confirm', mensaje: `¿Dar de baja a ${cliente}? Sus OT anteriores se conservan.` })
  await expect(page.getByText('No hay clientes para mostrar.')).toBeVisible()
})

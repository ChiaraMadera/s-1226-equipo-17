import { expect, test } from '@playwright/test'
import { aceptarConfirmacion, iniciarSesionComoAdmin } from './admin.ts'

// Flujo principal de categorías de equipo (CU-13) contra el backend real.
// El nombre lleva la hora para que el test se pueda repetir contra la misma base.
test('admin crea una categoría con datos, la edita y la da de baja', async ({ page }) => {
  const sufijo = `${Date.now()}`
  const categoria = `Categoría E2E ${sufijo}`
  const categoriaEditada = `Categoría E2E editada ${sufijo}`

  await iniciarSesionComoAdmin(page)

  // Configuración abre las categorías de equipo.
  await page.getByRole('link', { name: 'Configuración', exact: true }).click()
  await expect(page.getByRole('heading', { name: 'Categorías de equipo', level: 1 })).toBeVisible()

  // Crear con dos datos: un número con unidad y una lista.
  await page.getByRole('button', { name: 'Nueva categoría' }).click()
  const formNueva = page.getByRole('region', { name: 'Nueva categoría' })
  await formNueva.getByLabel('Nombre *', { exact: true }).fill(categoria)
  await formNueva.getByRole('button', { name: 'Agregar dato' }).click()
  const horometro = formNueva.getByRole('group', { name: 'Dato 1' })
  await horometro.getByLabel('Nombre del dato *').fill('Horómetro')
  await horometro.getByLabel('Tipo *').selectOption({ label: 'Número' })
  await horometro.getByLabel('Unidad').fill('h')
  await horometro.getByLabel('Obligatorio').check()
  await formNueva.getByRole('button', { name: 'Agregar dato' }).click()
  const combustible = formNueva.getByRole('group', { name: 'Dato 2' })
  await combustible.getByLabel('Nombre del dato *').fill('Combustible')
  await combustible.getByLabel('Tipo *').selectOption({ label: 'Lista' })
  await combustible.getByLabel('Opciones').fill('Diésel, Nafta, Eléctrico')
  await formNueva.getByRole('button', { name: 'Guardar categoría' }).click()
  await expect(page.getByRole('status')).toHaveText('Categoría guardada.')

  // Editarla: los datos vuelven en orden, con el tipo deshabilitado.
  await page.getByLabel('Buscar').fill(categoria)
  await page.getByRole('button', { name: `Editar la categoría ${categoria}` }).click()
  const formEdicion = page.getByRole('region', { name: 'Editar categoría' })
  const primero = formEdicion.getByRole('group', { name: 'Dato 1' })
  await expect(primero.getByLabel('Nombre del dato *')).toHaveValue('Horómetro')
  await expect(primero.getByLabel('Tipo *')).toBeDisabled()
  await expect(formEdicion.getByRole('group', { name: 'Dato 2' }).getByLabel('Opciones')).toHaveValue('Diésel, Nafta, Eléctrico')

  // Cambiar el nombre, subir "Combustible", quitar "Horómetro" (avisa) y agregar un dato nuevo.
  await formEdicion.getByLabel('Nombre *', { exact: true }).fill(categoriaEditada)
  await formEdicion.getByRole('button', { name: 'Subir dato 2' }).click()
  await expect(formEdicion.getByRole('group', { name: 'Dato 1' }).getByLabel('Nombre del dato *')).toHaveValue('Combustible')
  await formEdicion.getByRole('button', { name: 'Quitar dato 2' }).click()
  await expect(formEdicion.getByText('Este dato dejará de pedirse. Los valores ya guardados se conservan.')).toBeVisible()
  await formEdicion.getByRole('button', { name: 'Agregar dato' }).click()
  const instalacion = formEdicion.getByRole('group', { name: 'Dato 2' })
  await instalacion.getByLabel('Nombre del dato *').fill('Fecha de instalación')
  await instalacion.getByLabel('Tipo *').selectOption({ label: 'Fecha' })
  await formEdicion.getByRole('button', { name: 'Guardar categoría' }).click()
  await expect(page.getByRole('status')).toHaveText('Categoría guardada.')

  // Lo guardado vuelve así al abrirla de nuevo.
  await page.getByLabel('Buscar').fill(categoriaEditada)
  await page.getByRole('button', { name: `Editar la categoría ${categoriaEditada}` }).click()
  const formRevision = page.getByRole('region', { name: 'Editar categoría' })
  await expect(formRevision.getByRole('group', { name: 'Dato 1' }).getByLabel('Nombre del dato *')).toHaveValue('Combustible')
  await expect(formRevision.getByRole('group', { name: 'Dato 2' }).getByLabel('Nombre del dato *')).toHaveValue('Fecha de instalación')
  await expect(formRevision.getByRole('group', { name: 'Dato 3' })).toHaveCount(0)
  await formRevision.getByRole('button', { name: 'Cancelar' }).click()

  // Darla de baja: deja de aparecer en la lista por defecto.
  const baja = await aceptarConfirmacion(page, () =>
    page.getByRole('button', { name: `Dar de baja la categoría ${categoriaEditada}` }).click(),
  )
  expect(baja).toEqual({ tipo: 'confirm', mensaje: `¿Dar de baja la categoría ${categoriaEditada}?` })
  await expect(page.getByText('No hay categorías para mostrar.')).toBeVisible()
})

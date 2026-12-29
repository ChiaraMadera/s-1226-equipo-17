import { expect, test } from '@playwright/test'
import { aceptarConfirmacion, iniciarSesionComoAdmin } from './admin.ts'

// Flujo principal de equipos (CU-04) contra el backend real: categoría con datos (CU-13), cliente (CU-02) y sede
// (CU-03) nuevos; en el detalle de la sede, crear un equipo con los datos de su categoría, editarlo y darlo de baja.
// Nombres y código llevan la hora para que el test se pueda repetir contra la misma base (el código es único).
test('admin crea un equipo con los datos de su categoría, lo edita y lo da de baja', async ({ page }) => {
  const sufijo = `${Date.now()}`
  const categoria = `Categoría E2E equipos ${sufijo}`
  const cliente = `Cliente E2E equipos ${sufijo}`
  const sede = `Sede E2E equipos ${sufijo}`
  const codigo = `e2e-${sufijo}`
  const codigoGuardado = codigo.toUpperCase()

  await iniciarSesionComoAdmin(page)

  // Categoría con un número obligatorio con unidad y una lista (CU-13).
  await page.getByRole('link', { name: 'Configuración', exact: true }).click()
  await page.getByRole('button', { name: 'Nueva categoría' }).click()
  const formCategoria = page.getByRole('region', { name: 'Nueva categoría' })
  await formCategoria.getByLabel('Nombre *', { exact: true }).fill(categoria)
  await formCategoria.getByRole('button', { name: 'Agregar dato' }).click()
  const horometro = formCategoria.getByRole('group', { name: 'Dato 1' })
  await horometro.getByLabel('Nombre del dato *').fill('Horómetro')
  await horometro.getByLabel('Tipo *').selectOption({ label: 'Número' })
  await horometro.getByLabel('Unidad').fill('h')
  await horometro.getByLabel('Obligatorio').check()
  await formCategoria.getByRole('button', { name: 'Agregar dato' }).click()
  const combustible = formCategoria.getByRole('group', { name: 'Dato 2' })
  await combustible.getByLabel('Nombre del dato *').fill('Combustible')
  await combustible.getByLabel('Tipo *').selectOption({ label: 'Lista' })
  await combustible.getByLabel('Opciones').fill('Diésel, Nafta')
  await formCategoria.getByRole('button', { name: 'Guardar categoría' }).click()
  await expect(page.getByRole('status')).toHaveText('Categoría guardada.')

  // Cliente y sede (CU-02, CU-03).
  await page.getByRole('link', { name: 'Clientes', exact: true }).click()
  await page.getByRole('button', { name: 'Nuevo cliente' }).click()
  const formCliente = page.getByRole('region', { name: 'Nuevo cliente' })
  await formCliente.getByLabel('Nombre *').fill(cliente)
  await formCliente.getByRole('button', { name: 'Guardar cliente' }).click()
  await expect(page.getByRole('status')).toHaveText('Cliente guardado.')
  await page.getByLabel('Buscar').fill(cliente)
  await page.getByRole('link', { name: `Ver el cliente ${cliente} y sus sedes` }).click()
  await page.getByRole('button', { name: 'Nueva sede' }).click()
  const formSede = page.getByRole('region', { name: 'Nueva sede' })
  await formSede.getByLabel('Nombre', { exact: true }).fill(sede)
  await formSede.getByLabel('Dirección').fill('Av. Calchaquí 1200')
  await formSede.getByRole('button', { name: 'Guardar' }).click()
  await expect(page.getByRole('status')).toHaveText('Sede guardada.')

  // Detalle de la sede con sus equipos (CU-04).
  await page.getByRole('link', { name: `Ver los equipos de la sede ${sede}` }).click()
  await expect(page.getByRole('heading', { name: sede, level: 1 })).toBeVisible()
  await expect(page.getByRole('navigation', { name: 'Ruta' }).getByRole('link', { name: cliente })).toBeVisible()
  await expect(page.getByText('No hay equipos para mostrar.')).toBeVisible()

  // Crear: al elegir la categoría aparecen solo sus datos, con el control de su tipo.
  await page.getByRole('button', { name: 'Nuevo equipo' }).click()
  const formNuevo = page.getByRole('region', { name: 'Nuevo equipo' })
  await formNuevo.getByLabel('Código *').fill(codigo)
  await formNuevo.getByLabel('Nombre *').fill('Compresor de tornillo')
  await formNuevo.getByLabel('Marca').fill('Atlas')
  await formNuevo.getByLabel('Categoría *').selectOption({ label: categoria })
  const datos = formNuevo.getByRole('group', { name: `Datos de ${categoria}` })
  await expect(datos.getByLabel('Horómetro *')).toHaveAccessibleDescription('h')
  await expect(datos.getByRole('combobox', { name: 'Combustible' })).toBeVisible()
  await expect(datos.getByRole('textbox')).toHaveCount(1)
  await datos.getByLabel('Horómetro *').fill('4520,5')
  await datos.getByLabel('Combustible').selectOption('Diésel')
  await formNuevo.getByRole('button', { name: 'Guardar equipo' }).click()
  await expect(page.getByRole('status')).toHaveText('Equipo guardado.')
  const fila = page.getByRole('row').filter({ has: page.getByRole('cell', { name: codigoGuardado, exact: true }) })
  await expect(fila.getByRole('cell', { name: 'Compresor de tornillo' })).toBeVisible()
  await expect(fila.getByRole('cell', { name: categoria })).toBeVisible()
  await expect(fila.getByRole('cell', { name: 'Activo', exact: true })).toBeVisible()

  // Editar: la categoría aparece deshabilitada y los datos vuelven guardados; se conserva el propio código.
  await page.getByRole('button', { name: `Editar el equipo ${codigoGuardado}` }).click()
  const formEdicion = page.getByRole('region', { name: 'Editar equipo' })
  await expect(formEdicion.getByLabel('Categoría *')).toBeDisabled()
  await expect(formEdicion.getByLabel('Código *')).toHaveValue(codigoGuardado)
  const datosEdicion = formEdicion.getByRole('group', { name: `Datos de ${categoria}` })
  await expect(datosEdicion.getByLabel('Horómetro *')).toHaveValue('4520.5')
  await expect(datosEdicion.getByLabel('Combustible')).toHaveValue('Diésel')
  await formEdicion.getByLabel('Nombre *').fill('Compresor de tornillo editado')
  await datosEdicion.getByLabel('Horómetro *').fill('4600')
  await formEdicion.getByRole('button', { name: 'Guardar equipo' }).click()
  await expect(page.getByRole('status')).toHaveText('Equipo guardado.')
  await expect(fila.getByRole('cell', { name: 'Compresor de tornillo editado' })).toBeVisible()

  // Lo guardado vuelve así al abrirlo de nuevo.
  await page.getByRole('button', { name: `Editar el equipo ${codigoGuardado}` }).click()
  await expect(page.getByRole('region', { name: 'Editar equipo' }).getByLabel('Horómetro *')).toHaveValue('4600')
  await page.getByRole('region', { name: 'Editar equipo' }).getByRole('button', { name: 'Cancelar' }).click()

  // Dar de baja: deja de aparecer entre los activos y sigue entre los dados de baja, con su historial.
  const baja = await aceptarConfirmacion(page, () => page.getByRole('button', { name: `Dar de baja el equipo ${codigoGuardado}` }).click())
  expect(baja).toEqual({ tipo: 'confirm', mensaje: `¿Dar de baja el equipo ${codigoGuardado}?` })
  await expect(page.getByText('No hay equipos para mostrar.')).toBeVisible()
  await page.getByLabel('Estado').selectOption({ label: 'Dados de baja' })
  await expect(fila.getByRole('cell', { name: 'Dado de baja' })).toBeVisible()
  await expect(fila.getByRole('link', { name: `Historial del equipo ${codigoGuardado}` })).toBeVisible()
})

import { expect, test } from '@playwright/test'
import { aceptarConfirmacion, iniciarSesionComoAdmin } from './admin.ts'

// Flujo principal de tipos de servicio (CU-14) contra el backend real: crear, editar, clonar y dar de baja.
// Usa una categoría propia (creada en el mismo test) para no depender de las de ejemplo.
// Los nombres llevan la hora para que el test se pueda repetir contra la misma base.
test('admin crea un tipo de servicio con su checklist, lo edita, lo clona y los da de baja', async ({ page }) => {
  const sufijo = `${Date.now()}`
  const categoria = `Categoría TS E2E ${sufijo}`
  const tipo = `Servicio E2E ${sufijo}`
  const clon = `Servicio E2E clon ${sufijo}`

  await iniciarSesionComoAdmin(page)
  await page.getByRole('link', { name: 'Configuración', exact: true }).click()

  // Categoría donde se crea el tipo de servicio (CU-13).
  await page.getByRole('button', { name: 'Nueva categoría' }).click()
  await page.getByRole('region', { name: 'Nueva categoría' }).getByLabel('Nombre *', { exact: true }).fill(categoria)
  await page.getByRole('button', { name: 'Guardar categoría' }).click()
  await expect(page.getByRole('status')).toHaveText('Categoría guardada.')

  // Tipos de servicio.
  await page.getByRole('navigation', { name: 'Configuración' }).getByRole('link', { name: 'Tipos de servicio' }).click()
  await expect(page.getByRole('heading', { name: 'Tipos de servicio', level: 1 })).toBeVisible()

  // Crear con tres ítems.
  await page.getByRole('button', { name: 'Nuevo tipo de servicio' }).click()
  const formNuevo = page.getByRole('region', { name: 'Nuevo tipo de servicio' })
  await expect(formNuevo.getByRole('note')).toHaveText(
    'Los cambios se aplican a las OT que crees desde ahora. Las OT ya creadas no cambian.',
  )
  await formNuevo.getByLabel('Categoría *').selectOption({ label: categoria })
  await formNuevo.getByLabel('Nombre *', { exact: true }).fill(tipo)
  await formNuevo.getByLabel('Fotos mínimas antes *').fill('2')
  const primero = formNuevo.getByRole('group', { name: 'Ítem 1' })
  await primero.getByLabel('Texto del ítem *').fill('¿El filtro de aire está limpio?')
  await primero.getByLabel('Obligatorio').check()
  await formNuevo.getByRole('button', { name: 'Agregar ítem' }).click()
  const segundo = formNuevo.getByRole('group', { name: 'Ítem 2' })
  await segundo.getByLabel('Texto del ítem *').fill('Presión de aceite')
  await segundo.getByLabel('Respuesta *').selectOption({ label: 'Número' })
  await segundo.getByLabel('Unidad').fill('psi')
  await formNuevo.getByRole('button', { name: 'Agregar ítem' }).click()
  const tercero = formNuevo.getByRole('group', { name: 'Ítem 3' })
  await tercero.getByLabel('Texto del ítem *').fill('Estado de las correas')
  await tercero.getByLabel('Respuesta *').selectOption({ label: 'Opción' })
  await tercero.getByLabel('Opciones').fill('Bueno, Regular, Malo')
  await formNuevo.getByRole('button', { name: 'Guardar tipo de servicio' }).click()
  await expect(page.getByRole('status')).toHaveText('Tipo de servicio guardado.')

  // En la lista, con su categoría y la cantidad de ítems.
  await page.getByLabel('Buscar').fill(sufijo)
  const fila = page.getByRole('row').filter({ hasText: tipo })
  await expect(fila.getByRole('cell').nth(1)).toHaveText(categoria)
  await expect(fila.getByRole('cell').nth(2)).toHaveText('3')

  // Editar: la categoría se muestra sin poder cambiarla; subir el último ítem y agregar uno.
  await page.getByRole('button', { name: `Editar el tipo de servicio ${tipo}` }).click()
  const formEdicion = page.getByRole('region', { name: 'Editar tipo de servicio' })
  await expect(formEdicion.getByText(categoria, { exact: true })).toBeVisible()
  await expect(formEdicion.getByLabel('Categoría *')).toHaveCount(0)
  await expect(formEdicion.getByLabel('Fotos mínimas antes *')).toHaveValue('2')
  await formEdicion.getByRole('button', { name: 'Subir ítem 3' }).click()
  await expect(formEdicion.getByRole('group', { name: 'Ítem 2' }).getByLabel('Texto del ítem *')).toHaveValue('Estado de las correas')
  await formEdicion.getByRole('button', { name: 'Agregar ítem' }).click()
  await formEdicion.getByRole('group', { name: 'Ítem 4' }).getByLabel('Texto del ítem *').fill('Número de serie del filtro')
  await formEdicion.getByRole('group', { name: 'Ítem 4' }).getByLabel('Respuesta *').selectOption({ label: 'Texto' })
  await formEdicion.getByRole('button', { name: 'Guardar tipo de servicio' }).click()
  await expect(page.getByRole('status')).toHaveText('Tipo de servicio guardado.')
  await expect(fila.getByRole('cell').nth(2)).toHaveText('4')

  // Clonar: pide el nombre y abre el clon para editarlo, con los mismos ítems y fotos.
  await page.getByRole('button', { name: `Clonar el tipo de servicio ${tipo}` }).click()
  const formClonar = page.getByRole('region', { name: 'Clonar tipo de servicio' })
  await formClonar.getByLabel('Nombre del nuevo servicio *').fill(clon)
  await formClonar.getByRole('button', { name: 'Clonar' }).click()
  const formClon = page.getByRole('region', { name: 'Editar tipo de servicio' })
  await expect(formClon.getByLabel('Nombre *', { exact: true })).toHaveValue(clon)
  await expect(formClon.getByLabel('Fotos mínimas antes *')).toHaveValue('2')
  await expect(formClon.getByRole('group', { name: 'Ítem 2' }).getByLabel('Texto del ítem *')).toHaveValue('Estado de las correas')
  await expect(formClon.getByRole('group', { name: 'Ítem 4' })).toBeVisible()
  await formClon.getByRole('button', { name: 'Guardar tipo de servicio' }).click()
  await expect(page.getByRole('status')).toHaveText('Tipo de servicio guardado.')
  await expect(page.getByRole('row').filter({ hasText: clon }).getByRole('cell').nth(2)).toHaveText('4')

  // Dar de baja los dos: dejan de aparecer en la lista por defecto.
  for (const nombre of [clon, tipo]) {
    const baja = await aceptarConfirmacion(page, () =>
      page.getByRole('button', { name: `Dar de baja el tipo de servicio ${nombre}` }).click(),
    )
    expect(baja).toEqual({ tipo: 'confirm', mensaje: `¿Dar de baja el tipo de servicio ${nombre}?` })
  }
  await expect(page.getByText('No hay tipos de servicio para mostrar.')).toBeVisible()
})

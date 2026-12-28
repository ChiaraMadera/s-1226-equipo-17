import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useFieldArray, useForm, useWatch, type FieldPath, type UseFormRegisterReturn } from 'react-hook-form'
import { mensajeDeError } from '../../api/errores'
import { separarErroresTipoServicio } from './erroresTipoServicio'
import {
  aTipoServicioRequest,
  esquemaCrearTipoServicio,
  esquemaEditarTipoServicio,
  ETIQUETAS_RESPUESTA,
  formularioTipoServicioDesde,
  itemNuevo,
  MAXIMO_ITEMS,
  type DatosTipoServicioFormulario,
} from './esquemaTipoServicio'
import { MensajeError } from './MensajeError'
import { AVISO_CAMBIOS_OT } from './textosTipoServicio'
import { TIPOS_RESPUESTA, type TipoServicio, type TipoServicioRequest } from './tiposServicioApi'
import { useCategoriasActivas } from './useCategorias'

interface Props {
  /** Si viene, el formulario edita ese tipo de servicio; si no, crea uno nuevo. */
  tipo?: TipoServicio
  guardar: (datos: TipoServicioRequest) => Promise<TipoServicio>
  onGuardado: (tipo: TipoServicio) => void
  onCancelar: () => void
}

const campo = { display: 'grid', gap: 4 } as const
const ayuda = { color: 'var(--color-suave)' } as const

// Solo al crear: las categorías activas para elegir.
function SelectorCategoria({ registro, error }: { registro: UseFormRegisterReturn; error?: string }) {
  const categorias = useCategoriasActivas()
  return (
    <label style={campo}>
      Categoría *
      <select aria-invalid={!!error} {...registro}>
        <option value="">Elegir una categoría</option>
        {categorias.data?.contenido.map((c) => (
          <option key={c.id} value={c.id}>
            {c.nombre}
          </option>
        ))}
      </select>
      {categorias.isError && <span className="error-campo">{mensajeDeError(categorias.error)}</span>}
      <MensajeError mensaje={error} />
    </label>
  )
}

/**
 * Formulario de crear y editar tipo de servicio (CU-14): categoría (solo al crear), nombre, fotos mínimas de antes
 * y de después, y el checklist con sus ítems en orden.
 */
export function TipoServicioForm({ tipo, guardar, onGuardado, onCancelar }: Props) {
  const editando = !!tipo
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  const iniciales = formularioTipoServicioDesde(tipo)
  const {
    control,
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<DatosTipoServicioFormulario, unknown, DatosTipoServicioFormulario>({
    resolver: zodResolver(editando ? esquemaEditarTipoServicio : esquemaCrearTipoServicio),
    defaultValues: iniciales,
  })
  const { fields, append, remove, swap } = useFieldArray({ control, name: 'items' })
  const items = useWatch({ control, name: 'items' })

  async function enviar(valores: DatosTipoServicioFormulario) {
    setErrorGeneral(null)
    try {
      onGuardado(await guardar(aTipoServicioRequest(valores, !editando)))
    } catch (e) {
      const { campos, general } = separarErroresTipoServicio(e)
      for (const [ruta, mensaje] of campos) setError(ruta as FieldPath<DatosTipoServicioFormulario>, { message: mensaje })
      setErrorGeneral(general)
    }
  }

  const erroresItems = errors.items
  const errorLista = erroresItems?.root?.message ?? erroresItems?.message

  return (
    <section aria-labelledby="titulo-form-tipo" style={{ border: '2px solid var(--color-borde)', padding: 'var(--espacio)' }}>
      <h2 id="titulo-form-tipo" style={{ marginTop: 0 }}>
        {editando ? 'Editar tipo de servicio' : 'Nuevo tipo de servicio'}
      </h2>
      <form onSubmit={handleSubmit(enviar)} noValidate style={{ display: 'grid', gap: 'var(--espacio)' }}>
        <p role="note" style={{ margin: 0, padding: '12px var(--espacio)', border: '1px solid var(--color-suave)' }}>
          {AVISO_CAMBIOS_OT}
        </p>
        {errorGeneral && <p role="alert" className="error-general">{errorGeneral}</p>}

        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 'var(--espacio)', alignItems: 'flex-start' }}>
          {editando ? (
            // La categoría no se puede cambiar: se muestra como texto.
            <div style={campo}>
              <span>
                Categoría: <strong>{tipo.categoria.nombre}</strong>
              </span>
              <MensajeError mensaje={errors.categoriaId?.message} />
            </div>
          ) : (
            <SelectorCategoria registro={register('categoriaId')} error={errors.categoriaId?.message} />
          )}

          <label style={{ ...campo, flex: '1 1 240px' }}>
            Nombre *
            <input type="text" autoComplete="off" defaultValue={iniciales.nombre} aria-invalid={!!errors.nombre} {...register('nombre')} />
            <MensajeError mensaje={errors.nombre?.message} />
          </label>

          <label style={campo}>
            Fotos mínimas antes *
            <input
              type="number"
              inputMode="numeric"
              min={1}
              max={5}
              step={1}
              defaultValue={iniciales.fotosAntesMinimas}
              aria-invalid={!!errors.fotosAntesMinimas}
              {...register('fotosAntesMinimas')}
            />
            <MensajeError mensaje={errors.fotosAntesMinimas?.message} />
          </label>

          <label style={campo}>
            Fotos mínimas después *
            <input
              type="number"
              inputMode="numeric"
              min={1}
              max={5}
              step={1}
              defaultValue={iniciales.fotosDespuesMinimas}
              aria-invalid={!!errors.fotosDespuesMinimas}
              {...register('fotosDespuesMinimas')}
            />
            <MensajeError mensaje={errors.fotosDespuesMinimas?.message} />
          </label>
        </div>

        <div style={{ display: 'grid', gap: 'var(--espacio)' }}>
          <h3 style={{ margin: 0 }}>Checklist</h3>
          {fields.length === 0 && <p style={{ margin: 0 }}>El checklist no tiene ítems.</p>}

          {fields.map((it, i) => {
            const tipoRespuesta = items?.[i]?.tipoRespuesta ?? it.tipoRespuesta
            const errores = erroresItems?.[i]
            const idAyuda = `ayuda-opciones-${it.id}`
            return (
              <fieldset
                key={it.id}
                style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'flex-start', gap: 'var(--espacio)', border: '1px solid var(--color-suave)' }}
              >
                <legend>Ítem {i + 1}</legend>

                <span style={{ display: 'flex', gap: 4 }}>
                  <button type="button" aria-label={`Subir ítem ${i + 1}`} onClick={() => swap(i, i - 1)} disabled={i === 0}>
                    ↑
                  </button>
                  <button
                    type="button"
                    aria-label={`Bajar ítem ${i + 1}`}
                    onClick={() => swap(i, i + 1)}
                    disabled={i === fields.length - 1}
                  >
                    ↓
                  </button>
                </span>

                <label style={{ ...campo, flex: '1 1 240px' }}>
                  Texto del ítem *
                  <input type="text" autoComplete="off" aria-invalid={!!errores?.texto} {...register(`items.${i}.texto`)} />
                  <MensajeError mensaje={errores?.texto?.message} />
                </label>

                <label style={campo}>
                  Respuesta *
                  <select aria-invalid={!!errores?.tipoRespuesta} {...register(`items.${i}.tipoRespuesta`)}>
                    {TIPOS_RESPUESTA.map((t) => (
                      <option key={t} value={t}>
                        {ETIQUETAS_RESPUESTA[t]}
                      </option>
                    ))}
                  </select>
                  <MensajeError mensaje={errores?.tipoRespuesta?.message} />
                </label>

                {/* Según el tipo: la unidad solo en NUMERO y las opciones solo en OPCION. Sus errores se muestran siempre. */}
                <div style={campo}>
                  {tipoRespuesta === 'NUMERO' && (
                    <label style={campo}>
                      Unidad
                      <input type="text" autoComplete="off" aria-invalid={!!errores?.unidad} {...register(`items.${i}.unidad`)} />
                    </label>
                  )}
                  {tipoRespuesta === 'OPCION' && (
                    <>
                      <label style={campo}>
                        Opciones
                        <input
                          type="text"
                          autoComplete="off"
                          aria-invalid={!!errores?.opciones}
                          aria-describedby={idAyuda}
                          {...register(`items.${i}.opciones`)}
                        />
                      </label>
                      <span id={idAyuda} style={ayuda}>
                        Separadas por comas.
                      </span>
                    </>
                  )}
                  <MensajeError mensaje={errores?.unidad?.message} />
                  <MensajeError mensaje={errores?.opciones?.message} />
                </div>

                <span style={campo}>
                  <label style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                    <input type="checkbox" {...register(`items.${i}.obligatorio`)} />
                    Obligatorio
                  </label>
                  <MensajeError mensaje={errores?.obligatorio?.message} />
                </span>

                <button type="button" aria-label={`Quitar ítem ${i + 1}`} onClick={() => remove(i)}>
                  Quitar
                </button>
              </fieldset>
            )
          })}

          {errorLista && <p role="alert" className="error-campo" style={{ margin: 0 }}>{errorLista}</p>}

          <span style={{ display: 'flex', alignItems: 'center', gap: 'var(--espacio)' }}>
            <button type="button" onClick={() => append(itemNuevo())} disabled={fields.length >= MAXIMO_ITEMS}>
              Agregar ítem
            </button>
            <span style={ayuda}>Entre 1 y {MAXIMO_ITEMS} ítems. Fotos mínimas entre 1 y 5.</span>
          </span>
        </div>

        <div style={{ display: 'flex', gap: 'var(--espacio)', justifyContent: 'flex-end' }}>
          <button type="button" onClick={onCancelar} disabled={isSubmitting}>
            Cancelar
          </button>
          <button type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Guardando…' : 'Guardar tipo de servicio'}
          </button>
        </div>
      </form>
    </section>
  )
}

import { zodResolver } from '@hookform/resolvers/zod'
import { useState } from 'react'
import { useFieldArray, useForm, useWatch, type FieldPath } from 'react-hook-form'
import { TIPOS_DATO, type Categoria, type CategoriaRequest } from './categoriasApi'
import { separarErroresCategoria } from './erroresCategoria'
import {
  aCategoriaRequest,
  datoNuevo,
  esquemaCategoria,
  ETIQUETAS_TIPO,
  formularioDesde,
  MAXIMO_DATOS,
  type DatosCategoriaFormulario,
} from './esquemaCategoria'
import { AVISO_QUITAR_DATO } from './textosCategoria'

interface Props {
  /** Si viene, el formulario edita esa categoría; si no, crea una nueva. */
  categoria?: Categoria
  guardar: (datos: CategoriaRequest) => Promise<Categoria>
  onGuardado: (categoria: Categoria) => void
  onCancelar: () => void
}

const campo = { display: 'grid', gap: 4 } as const
const ayuda = { color: 'var(--color-suave)' } as const

const MensajeError = ({ mensaje }: { mensaje?: string }) =>
  mensaje ? (
    <span role="alert" className="error-campo">
      {mensaje}
    </span>
  ) : null

/** Formulario de crear y editar categoría (CU-13): el nombre y debajo la lista ordenada de datos del equipo. */
export function CategoriaForm({ categoria, guardar, onGuardado, onCancelar }: Props) {
  const editando = !!categoria
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  const [avisoQuitar, setAvisoQuitar] = useState(false)
  const iniciales = formularioDesde(categoria)
  const {
    control,
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<DatosCategoriaFormulario, unknown, DatosCategoriaFormulario>({
    resolver: zodResolver(esquemaCategoria),
    defaultValues: iniciales,
  })
  const { fields, append, remove, swap } = useFieldArray({ control, name: 'atributos' })
  const datos = useWatch({ control, name: 'atributos' })

  async function enviar(valores: DatosCategoriaFormulario) {
    setErrorGeneral(null)
    try {
      onGuardado(await guardar(aCategoriaRequest(valores)))
    } catch (e) {
      const { campos, general } = separarErroresCategoria(e)
      for (const [ruta, mensaje] of campos) setError(ruta as FieldPath<DatosCategoriaFormulario>, { message: mensaje })
      setErrorGeneral(general)
    }
  }

  function quitar(indice: number) {
    // Un dato ya creado se da de baja al guardar: los valores guardados en los equipos se conservan.
    if (fields[indice].atributoId) setAvisoQuitar(true)
    remove(indice)
  }

  const erroresDatos = errors.atributos
  const errorLista = erroresDatos?.root?.message ?? erroresDatos?.message

  return (
    <section aria-labelledby="titulo-form-categoria" style={{ border: '2px solid var(--color-borde)', padding: 'var(--espacio)' }}>
      <h2 id="titulo-form-categoria" style={{ marginTop: 0 }}>
        {editando ? 'Editar categoría' : 'Nueva categoría'}
      </h2>
      <form onSubmit={handleSubmit(enviar)} noValidate style={{ display: 'grid', gap: 'var(--espacio)' }}>
        {errorGeneral && <p role="alert" className="error-general">{errorGeneral}</p>}

        <label style={{ ...campo, maxWidth: 480 }}>
          Nombre *
          <input type="text" autoComplete="off" defaultValue={iniciales.nombre} aria-invalid={!!errors.nombre} {...register('nombre')} />
          <MensajeError mensaje={errors.nombre?.message} />
        </label>

        <div style={{ display: 'grid', gap: 'var(--espacio)' }}>
          <h3 style={{ margin: 0 }}>Datos del equipo</h3>
          {fields.length === 0 && <p style={{ margin: 0 }}>Esta categoría no tiene datos.</p>}

          {fields.map((dato, i) => {
            const tipo = datos?.[i]?.tipoDato ?? dato.tipoDato
            const errores = erroresDatos?.[i]
            const idAyuda = `ayuda-opciones-${dato.id}`
            return (
              <fieldset
                key={dato.id}
                style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'flex-start', gap: 'var(--espacio)', border: '1px solid var(--color-suave)' }}
              >
                <legend>Dato {i + 1}</legend>

                <span style={{ display: 'flex', gap: 4 }}>
                  <button type="button" aria-label={`Subir dato ${i + 1}`} onClick={() => swap(i, i - 1)} disabled={i === 0}>
                    ↑
                  </button>
                  <button
                    type="button"
                    aria-label={`Bajar dato ${i + 1}`}
                    onClick={() => swap(i, i + 1)}
                    disabled={i === fields.length - 1}
                  >
                    ↓
                  </button>
                </span>

                <label style={campo}>
                  Nombre del dato *
                  <input
                    type="text"
                    autoComplete="off"
                    aria-invalid={!!errores?.nombre}
                    {...register(`atributos.${i}.nombre`)}
                  />
                  <MensajeError mensaje={errores?.nombre?.message} />
                </label>

                <label style={campo}>
                  Tipo *
                  {dato.atributoId ? (
                    // En un dato ya creado el tipo no se puede cambiar: se muestra deshabilitado y no se edita.
                    <select disabled defaultValue={dato.tipoDato}>
                      {TIPOS_DATO.map((t) => (
                        <option key={t} value={t}>
                          {ETIQUETAS_TIPO[t]}
                        </option>
                      ))}
                    </select>
                  ) : (
                    <select aria-invalid={!!errores?.tipoDato} {...register(`atributos.${i}.tipoDato`)}>
                      {TIPOS_DATO.map((t) => (
                        <option key={t} value={t}>
                          {ETIQUETAS_TIPO[t]}
                        </option>
                      ))}
                    </select>
                  )}
                  <MensajeError mensaje={errores?.tipoDato?.message} />
                </label>

                {/* Según el tipo: la unidad solo en NUMERO y las opciones solo en LISTA. Sus errores se muestran siempre. */}
                <div style={campo}>
                  {tipo === 'NUMERO' && (
                    <label style={campo}>
                      Unidad
                      <input type="text" autoComplete="off" aria-invalid={!!errores?.unidad} {...register(`atributos.${i}.unidad`)} />
                    </label>
                  )}
                  {tipo === 'LISTA' && (
                    <>
                      <label style={campo}>
                        Opciones
                        <input
                          type="text"
                          autoComplete="off"
                          aria-invalid={!!errores?.opciones}
                          aria-describedby={idAyuda}
                          {...register(`atributos.${i}.opciones`)}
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
                    <input type="checkbox" {...register(`atributos.${i}.obligatorio`)} />
                    Obligatorio
                  </label>
                  <MensajeError mensaje={errores?.obligatorio?.message} />
                </span>

                <button type="button" aria-label={`Quitar dato ${i + 1}`} onClick={() => quitar(i)}>
                  Quitar
                </button>

                <MensajeError mensaje={errores?.atributoId?.message} />
              </fieldset>
            )
          })}

          {errorLista && <p role="alert" className="error-campo" style={{ margin: 0 }}>{errorLista}</p>}
          {avisoQuitar && (
            <p role="status" style={{ margin: 0 }}>
              {AVISO_QUITAR_DATO}
            </p>
          )}

          <span style={{ display: 'flex', alignItems: 'center', gap: 'var(--espacio)' }}>
            <button type="button" onClick={() => append(datoNuevo())} disabled={fields.length >= MAXIMO_DATOS}>
              Agregar dato
            </button>
            <span style={ayuda}>Hasta {MAXIMO_DATOS} datos.</span>
          </span>
        </div>

        <div style={{ display: 'flex', gap: 'var(--espacio)', justifyContent: 'flex-end' }}>
          <button type="button" onClick={onCancelar} disabled={isSubmitting}>
            Cancelar
          </button>
          <button type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Guardando…' : 'Guardar categoría'}
          </button>
        </div>
      </form>
    </section>
  )
}

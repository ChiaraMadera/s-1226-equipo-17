import { zodResolver } from '@hookform/resolvers/zod'
import { useQueryClient } from '@tanstack/react-query'
import { useId, useState } from 'react'
import { useForm, useWatch, type FieldPath, type Resolver, type UseFormRegisterReturn } from 'react-hook-form'
import { mensajeDeError } from '../../api/errores'
import type { Atributo, Categoria, CategoriaResumen } from '../catalogo/categoriasApi'
import { MensajeError } from '../catalogo/MensajeError'
import { claveCategoria, useCategoria } from '../catalogo/useCategorias'
import type { Equipo, EquipoRequest } from './equiposApi'
import { separarErroresEquipo } from './erroresEquipo'
import { aEquipoRequest, esquemaEquipo, formularioDesde, type DatosEquipoFormulario } from './esquemaEquipo'
import { AYUDA_DATOS_CATEGORIA } from './textosEquipo'

interface Props {
  /** Si viene, el formulario edita ese equipo (sin cambiar su categoría); si no, crea uno nuevo. */
  equipo?: Equipo
  /** Categorías activas que se ofrecen al crear. */
  categorias: CategoriaResumen[]
  guardar: (datos: EquipoRequest) => Promise<Equipo>
  onGuardado: () => void
  onCancelar: () => void
}

const campo = { display: 'grid', gap: 4 } as const
const fila = { display: 'flex', flexWrap: 'wrap', alignItems: 'flex-start', gap: 'var(--espacio)' } as const
const ayuda = { color: 'var(--color-suave)' } as const

/** El campo señala su error con `aria-errormessage`, y el error se muestra debajo con ese id. */
/** Los datos activos de la categoría, en su orden (vacío mientras no se eligió o no llegó). */
const datosDe = (categoria?: Categoria) => (categoria ? [...categoria.atributos].sort((a, b) => a.posicion - b.posicion) : [])

const idError = (id: string) => `${id}-error`
const accesible = (id: string, mensaje?: string) => ({
  id,
  'aria-invalid': !!mensaje,
  'aria-errormessage': mensaje ? idError(id) : undefined,
})

interface PropsDato {
  dato: Atributo
  id: string
  registro: UseFormRegisterReturn
  error?: string
  /** Valor guardado del equipo: si ya no es una opción de la lista, se muestra igual para no perderlo de vista. */
  valorInicial?: string
}

/** Un dato de la categoría con el control de su tipo: texto, número con su unidad al lado, fecha o lista. */
function ControlDato({ dato, id, registro, error, valorInicial }: PropsDato) {
  const idUnidad = `${id}-unidad`
  const opciones = dato.opciones ?? []
  const control = accesible(id, error)
  return (
    <div style={campo}>
      <label htmlFor={id}>
        {dato.nombre}
        {dato.obligatorio && ' *'}
      </label>
      {dato.tipoDato === 'TEXTO' && <input type="text" autoComplete="off" {...control} {...registro} />}
      {dato.tipoDato === 'NUMERO' && (
        <span style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
          <input
            type="text"
            inputMode="decimal"
            autoComplete="off"
            aria-describedby={dato.unidad ? idUnidad : undefined}
            {...control}
            {...registro}
          />
          {dato.unidad && <span id={idUnidad}>{dato.unidad}</span>}
        </span>
      )}
      {dato.tipoDato === 'FECHA' && <input type="date" {...control} {...registro} />}
      {dato.tipoDato === 'LISTA' && (
        <select {...control} {...registro}>
          <option value="">Elegir una opción</option>
          {valorInicial && !opciones.includes(valorInicial) && <option value={valorInicial}>{valorInicial}</option>}
          {opciones.map((o) => (
            <option key={o} value={o}>
              {o}
            </option>
          ))}
        </select>
      )}
      <MensajeError id={idError(id)} mensaje={error} />
    </div>
  )
}

/**
 * Formulario de crear y editar equipo (CU-04): primero los campos comunes y la categoría; al elegirla aparecen sus
 * datos activos, en su orden. Al editar, la categoría aparece deshabilitada.
 */
export function EquipoForm({ equipo, categorias, guardar, onGuardado, onCancelar }: Props) {
  const editando = !!equipo
  const prefijo = useId()
  const [errorGeneral, setErrorGeneral] = useState<string | null>(null)
  const [iniciales] = useState(() => formularioDesde(equipo))

  // El esquema depende de los datos de la categoría elegida: el resolver los toma de la misma consulta que los muestra.
  const queryClient = useQueryClient()
  const resolver: Resolver<DatosEquipoFormulario> = (valores, contexto, opciones) => {
    const datos = datosDe(queryClient.getQueryData<Categoria>(claveCategoria(valores.categoriaId)))
    return zodResolver(esquemaEquipo(datos, editando))(valores, contexto, opciones) as ReturnType<Resolver<DatosEquipoFormulario>>
  }

  const {
    control,
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<DatosEquipoFormulario>({ resolver, defaultValues: iniciales })

  const categoriaId = useWatch({ control, name: 'categoriaId' })
  const categoria = useCategoria(categoriaId)
  const datos = datosDe(categoria.data)
  const datosListos = categoriaId === '' || !!categoria.data

  async function enviar(valores: DatosEquipoFormulario) {
    setErrorGeneral(null)
    try {
      await guardar(aEquipoRequest(valores, datos, editando))
      onGuardado()
    } catch (e) {
      const { campos, general } = separarErroresEquipo(
        e,
        datos.map((d) => d.id),
      )
      for (const [ruta, mensaje] of campos) setError(ruta as FieldPath<DatosEquipoFormulario>, { message: mensaje })
      setErrorGeneral(general)
    }
  }

  const id = (nombre: string) => `${prefijo}-${nombre}`
  // La etiqueta no envuelve el error: así el nombre del campo sigue siendo solo su etiqueta.
  const comun = (nombre: 'codigo' | 'nombre' | 'marca' | 'modelo' | 'numeroSerie', etiqueta: string) => (
    <div style={campo}>
      <label htmlFor={id(nombre)}>{etiqueta}</label>
      <input type="text" autoComplete="off" {...accesible(id(nombre), errors[nombre]?.message)} {...register(nombre)} />
      <MensajeError id={idError(id(nombre))} mensaje={errors[nombre]?.message} />
    </div>
  )
  const errorCategoria = errors.categoriaId?.message

  return (
    <section aria-labelledby={id('titulo')} style={{ border: '2px solid var(--color-borde)', padding: 'var(--espacio)' }}>
      <h3 id={id('titulo')} style={{ marginTop: 0 }}>
        {editando ? 'Editar equipo' : 'Nuevo equipo'}
      </h3>
      <form onSubmit={handleSubmit(enviar)} noValidate style={{ display: 'grid', gap: 'var(--espacio)' }}>
        {errorGeneral && <p role="alert" className="error-general">{errorGeneral}</p>}

        <div style={fila}>
          {comun('codigo', 'Código *')}
          {comun('nombre', 'Nombre *')}
          <div style={campo}>
            <label htmlFor={id('categoriaId')}>Categoría *</label>
            {equipo ? (
              <select disabled defaultValue={equipo.categoria.id} {...accesible(id('categoriaId'), errorCategoria)}>
                <option value={equipo.categoria.id}>{equipo.categoria.nombre}</option>
              </select>
            ) : (
              <select {...accesible(id('categoriaId'), errorCategoria)} {...register('categoriaId')}>
                <option value="">Elegir una categoría</option>
                {categorias.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.nombre}
                  </option>
                ))}
              </select>
            )}
            <MensajeError id={idError(id('categoriaId'))} mensaje={errorCategoria} />
          </div>
          {comun('marca', 'Marca')}
          {comun('modelo', 'Modelo')}
          {comun('numeroSerie', 'Número de serie')}
        </div>

        {categoriaId !== '' && categoria.isPending && <p style={{ margin: 0 }}>Cargando datos de la categoría…</p>}
        {categoriaId !== '' && categoria.isError && (
          <p role="alert" className="error-general">
            {mensajeDeError(categoria.error)}
          </p>
        )}
        {categoria.data && (
          <fieldset style={{ ...fila, border: '1px solid var(--color-suave)' }}>
            <legend>Datos de {categoria.data.nombre}</legend>
            {datos.length === 0 && <p style={{ margin: 0 }}>Esta categoría no tiene datos.</p>}
            {datos.map((dato) => (
              <ControlDato
                key={dato.id}
                dato={dato}
                id={id(`dato-${dato.id}`)}
                registro={register(`atributos.${dato.id}`)}
                error={errors.atributos?.[dato.id]?.message}
                valorInicial={iniciales.atributos[dato.id]}
              />
            ))}
          </fieldset>
        )}
        <span style={ayuda}>{AYUDA_DATOS_CATEGORIA}</span>

        <div style={{ display: 'flex', gap: 'var(--espacio)', justifyContent: 'flex-end' }}>
          <button type="button" onClick={onCancelar} disabled={isSubmitting}>
            Cancelar
          </button>
          <button type="submit" disabled={isSubmitting || !datosListos}>
            {isSubmitting ? 'Guardando…' : 'Guardar equipo'}
          </button>
        </div>
      </form>
    </section>
  )
}

package com.fieldflow.equipos;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fieldflow.catalogo.Categoria;
import com.fieldflow.catalogo.CategoriaService;
import com.fieldflow.catalogo.dto.CategoriaReferenciaResponse;
import com.fieldflow.clientes.Sede;
import com.fieldflow.clientes.SedeService;
import com.fieldflow.comun.error.NegocioException;
import com.fieldflow.comun.paginacion.PaginaRequest;
import com.fieldflow.comun.paginacion.PaginaResponse;
import com.fieldflow.equipos.dto.EquipoRequest;
import com.fieldflow.equipos.dto.EquipoResponse;

import jakarta.persistence.EntityManager;

/** CU-04: alta, edición, consulta, listado por sede y baja lógica de equipos con los datos de su categoría. */
@Service
public class EquipoService {

    private static final Sort POR_CODIGO = Sort.by(Sort.Order.asc("codigo"), Sort.Order.asc("id"));

    /** Índice único de V8 sobre el código. */
    static final String INDICE_CODIGO_UNICO = "equipos_codigo_unico";

    static final String CATEGORIA_NO_EDITABLE = "La categoría no se puede cambiar.";

    private final EquipoRepository equipos;
    private final SedeService sedes;
    private final CategoriaService categorias;
    private final EntityManager entityManager;

    public EquipoService(EquipoRepository equipos, SedeService sedes, CategoriaService categorias,
            EntityManager entityManager) {
        this.equipos = equipos;
        this.sedes = sedes;
        this.categorias = categorias;
        this.entityManager = entityManager;
    }

    /**
     * Los equipos de la sede (aunque esté de baja), ordenados por código. {@code categoriaId} null no filtra;
     * {@code texto} busca dentro del código y del nombre sin distinguir mayúsculas.
     */
    @Transactional(readOnly = true)
    public PaginaResponse<EquipoResponse> listar(UUID sedeId, UUID categoriaId, String texto, boolean activo,
            PaginaRequest pagina) {
        sedes.buscarSede(sedeId);
        return PaginaResponse.de(equipos.buscar(sedeId, categoriaId, activo, patron(texto),
                pagina.aPageRequest(POR_CODIGO)), EquipoService::respuesta);
    }

    @Transactional(readOnly = true)
    public EquipoResponse consultar(UUID id) {
        return respuesta(buscarEquipo(id));
    }

    /**
     * La sede tiene que existir (404) y estar activa (409 SEDE_INACTIVA); la categoría, existir (404) y estar activa
     * (409 CATEGORIA_INACTIVA). La categoría se carga bloqueada ({@link CategoriaService#buscarParaModificar}), como
     * en su edición y su baja: si se está dando de baja, el alta espera y ve el estado confirmado (y la baja que llegue
     * después espera al alta y cuenta este equipo, 409 CATEGORIA_CON_EQUIPOS). Así nunca queda un equipo activo en una
     * categoría dada de baja. Si la espera vence, 409 CATEGORIA_OCUPADA. Después se validan los datos de la categoría
     * (400) y el código único (409 CODIGO_DUPLICADO).
     */
    @Transactional
    public EquipoResponse crear(UUID sedeId, EquipoRequest pedido) {
        Sede sede = sedes.buscarSede(sedeId);
        if (!sede.isActivo()) {
            throw new NegocioException(HttpStatus.CONFLICT, "SEDE_INACTIVA", "La sede está dada de baja.");
        }
        Categoria categoria = categorias.buscarParaModificar(pedido.categoriaId());
        if (!categoria.isActivo()) {
            throw new NegocioException(HttpStatus.CONFLICT, "CATEGORIA_INACTIVA", "La categoría está dada de baja.");
        }
        Map<String, Object> valores = DatosDeEquipo.validar(categoria, pedido.atributos(), Map.of());
        Equipo equipo = new Equipo(sede.getId(), categoria, pedido.codigo(), pedido.nombre(), pedido.marca(),
                pedido.modelo(), pedido.numeroSerie(), valores);
        verificarCodigoLibre(pedido.codigo(), equipo.getId());
        return respuesta(guardar(equipo));
    }

    /**
     * PUT reemplaza todos los campos: los opcionales omitidos quedan vacíos y los datos de la categoría que no vienen
     * quedan sin valor. La sede, la categoría y el estado no se tocan; si el pedido trae otra categoría, 400 VALIDACION
     * en {@code categoriaId}. Los valores de datos que la categoría quitó se conservan ({@link DatosDeEquipo#validar}).
     * La categoría no se bloquea: editar no cambia el estado del equipo ni su categoría, y una edición simultánea de
     * los datos de la categoría deja el mismo resultado que si una hubiera ido antes que la otra (ver
     * docs/arquitectura.md).
     * <p>
     * L5: editar nunca escribe {@code activo} ({@code @DynamicUpdate} en {@link Equipo}), así que una baja simultánea
     * del equipo (o la de su categoría, que exige darlo de baja antes) nunca se deshace. Después de guardar se relee
     * la fila ({@code refresh}): si una baja confirmó mientras tanto, la respuesta muestra {@code activo: false}.
     */
    @Transactional
    public EquipoResponse editar(UUID id, EquipoRequest pedido) {
        Equipo equipo = buscarEquipo(id);
        Categoria categoria = equipo.getCategoria();
        if (pedido.categoriaId() != null && !pedido.categoriaId().equals(categoria.getId())) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "VALIDACION", CATEGORIA_NO_EDITABLE,
                    Map.of("categoriaId", CATEGORIA_NO_EDITABLE));
        }
        Map<String, Object> valores = DatosDeEquipo.validar(categoria, pedido.atributos(), equipo.getAtributos());
        verificarCodigoLibre(pedido.codigo(), equipo.getId());
        equipo.actualizar(pedido.codigo(), pedido.nombre(), pedido.marca(), pedido.modelo(), pedido.numeroSerie(),
                valores);
        Equipo guardado = guardar(equipo);
        entityManager.refresh(guardado);
        return respuesta(guardado);
    }

    /**
     * Baja lógica; si ya estaba de baja no cambia nada. Falta 409 EQUIPO_CON_OT_ABIERTAS (propuesta), que espera a que
     * existan las OT (CU-06).
     */
    @Transactional
    public void darDeBaja(UUID id) {
        buscarEquipo(id).darDeBaja();
    }

    private void verificarCodigoLibre(String codigo, UUID id) {
        if (equipos.existsByCodigoAndIdNot(codigo, id)) {
            throw codigoDuplicado();
        }
    }

    /**
     * Si dos pedidos con el mismo código llegan a la vez, ambos pasan {@link #verificarCodigoLibre} y la base rechaza
     * el segundo por el índice único: se responde el mismo 409 que en el caso normal. Otros errores siguen igual.
     */
    private Equipo guardar(Equipo equipo) {
        try {
            return equipos.saveAndFlush(equipo);
        } catch (DataIntegrityViolationException ex) {
            if (violaIndiceCodigo(ex)) {
                throw codigoDuplicado();
            }
            throw ex;
        }
    }

    private static boolean violaIndiceCodigo(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t.getMessage() != null && t.getMessage().contains(INDICE_CODIGO_UNICO)) {
                return true;
            }
        }
        return false;
    }

    private static NegocioException codigoDuplicado() {
        return new NegocioException(HttpStatus.CONFLICT, "CODIGO_DUPLICADO", "Ya existe un equipo con ese código.");
    }

    private Equipo buscarEquipo(UUID id) {
        return equipos.findById(id).orElseThrow(
                () -> new NegocioException(HttpStatus.NOT_FOUND, "EQUIPO_NO_ENCONTRADO", "El equipo no existe."));
    }

    /** El equipo con todos los datos activos de su categoría, en su orden, y el valor guardado de cada uno (o null). */
    private static EquipoResponse respuesta(Equipo e) {
        Map<String, Object> guardados = e.getAtributos();
        return new EquipoResponse(e.getId(), e.getSedeId(), e.getCodigo(), e.getNombre(), e.getMarca(), e.getModelo(),
                e.getNumeroSerie(), CategoriaReferenciaResponse.de(e.getCategoria()),
                e.getCategoria().getAtributosActivos().stream()
                        .map(a -> new EquipoResponse.ValorAtributo(a.getId(), a.getNombre(), a.getTipoDato(),
                                a.getUnidad(), DatosDeEquipo.presentar(a.getTipoDato(),
                                        guardados.get(a.getId().toString()))))
                        .toList(),
                e.isActivo());
    }

    /** Texto en minúsculas con % y _ escapados, para buscar "contiene" sin distinguir mayúsculas. */
    private static String patron(String texto) {
        if (texto == null || texto.isBlank()) {
            return "%";
        }
        String escapado = texto.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escapado + "%";
    }
}

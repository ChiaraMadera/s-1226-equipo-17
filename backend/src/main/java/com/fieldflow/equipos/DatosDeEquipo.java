package com.fieldflow.equipos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;

import com.fieldflow.catalogo.AtributoCategoria;
import com.fieldflow.catalogo.Categoria;
import com.fieldflow.catalogo.TipoDato;
import com.fieldflow.comun.error.NegocioException;

import tools.jackson.databind.JsonNode;

/**
 * Reglas de los valores de los datos de la categoría de un equipo (CU-04), en un solo lugar. Solo se aceptan los datos
 * activos de la categoría; cada error va en {@code atributos.{id del dato}} con el mensaje del issue. Un valor
 * {@code null}, vacío o en blanco equivale a "sin dato". Los textos se recortan antes de validar y se guardan así.
 */
final class DatosDeEquipo {

    static final int MAXIMO_TEXTO = 200;
    static final int MAXIMO_DECIMALES = 3;
    static final int MAXIMO_ENTEROS = 9;

    private static final Pattern FECHA = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

    private DatosDeEquipo() {
    }

    /**
     * Valida {@code pedido} (clave = id del dato) contra los datos activos de {@code categoria} y devuelve los valores a
     * guardar: los del pedido ya normalizados (sin los vacíos) más los {@code guardados} de datos que ya no están activos
     * en la categoría, que se conservan (ADR 0004). Si algo no cumple, 400 VALIDACION con un campo por dato: primero
     * los datos de la categoría en su orden y después las claves ajenas, en el orden del pedido; el mensaje general es
     * el del primero. Un dato obligatorio se exige siempre que se crea o edita el equipo, también si la categoría lo
     * agregó después de crearlo (propuesta del issue #4).
     */
    static Map<String, Object> validar(Categoria categoria, Map<String, JsonNode> pedido,
            Map<String, Object> guardados) {
        Map<String, AtributoCategoria> activos = new LinkedHashMap<>();
        categoria.getAtributosActivos().forEach(a -> activos.put(a.getId().toString(), a));

        Map<String, String> errores = new LinkedHashMap<>();
        Map<String, Object> valores = new LinkedHashMap<>();
        guardados.forEach((clave, valor) -> {
            if (!activos.containsKey(clave)) {
                valores.put(clave, valor);
            }
        });
        activos.forEach((id, dato) -> {
            JsonNode valor = pedido.get(id);
            if (vacio(valor)) {
                if (dato.isObligatorio()) {
                    errores.put(campo(id), "El dato '" + dato.getNombre() + "' es obligatorio.");
                }
                return;
            }
            Object normalizado = normalizar(dato, valor);
            if (normalizado == null) {
                errores.put(campo(id), mensajeInvalido(dato, valor));
            } else {
                valores.put(id, normalizado);
            }
        });
        List<String> ajenas = new ArrayList<>(pedido.keySet());
        ajenas.removeAll(activos.keySet());
        ajenas.forEach(clave -> errores.put(campo(clave), "El dato " + clave + " no pertenece a la categoría."));

        if (!errores.isEmpty()) {
            throw new NegocioException(HttpStatus.BAD_REQUEST, "VALIDACION", errores.values().iterator().next(),
                    errores);
        }
        return valores;
    }

    /** El valor a mostrar de un dato guardado: los números sin ceros de más y sin notación científica. */
    static Object presentar(TipoDato tipo, Object guardado) {
        if (tipo == TipoDato.NUMERO && guardado instanceof Number numero) {
            return sinCerosDeMas(new BigDecimal(numero.toString()));
        }
        return guardado;
    }

    private static String campo(String clave) {
        return "atributos." + clave;
    }

    private static boolean vacio(JsonNode valor) {
        return valor == null || valor.isNull() || (valor.isString() && valor.asString().isBlank());
    }

    /** El valor a guardar según el tipo del dato, o null si no es válido. */
    private static Object normalizar(AtributoCategoria dato, JsonNode valor) {
        if (dato.getTipoDato() == TipoDato.NUMERO) {
            return valor.isNumber() ? numero(valor.decimalValue()) : null;
        }
        if (!valor.isString()) {
            return null;
        }
        String texto = valor.asString().trim();
        return switch (dato.getTipoDato()) {
            case TEXTO -> texto.length() <= MAXIMO_TEXTO ? texto : null;
            case FECHA -> fechaValida(texto) ? texto : null;
            case LISTA -> dato.getOpciones() != null && dato.getOpciones().contains(texto) ? texto : null;
            case NUMERO -> null;
        };
    }

    /** Hasta 3 decimales y 9 dígitos enteros; los ceros a la derecha de la coma no cuentan. */
    private static BigDecimal numero(BigDecimal valor) {
        BigDecimal limpio = valor.stripTrailingZeros();
        if (limpio.scale() > MAXIMO_DECIMALES || limpio.precision() - limpio.scale() > MAXIMO_ENTEROS) {
            return null;
        }
        return sinCerosDeMas(limpio);
    }

    private static BigDecimal sinCerosDeMas(BigDecimal valor) {
        BigDecimal limpio = valor.stripTrailingZeros();
        return limpio.scale() < 0 ? limpio.setScale(0) : limpio;
    }

    /** AAAA-MM-DD y una fecha que existe (2019-02-30 no). */
    private static boolean fechaValida(String texto) {
        if (!FECHA.matcher(texto).matches()) {
            return false;
        }
        try {
            LocalDate.parse(texto);
            return true;
        } catch (DateTimeParseException ex) {
            return false;
        }
    }

    /**
     * El mensaje de un valor que no cumple su tipo. Para TEXTO con un valor que no es un texto JSON el issue no define
     * mensaje: "El dato '{nombre}' debe ser un texto." (señalarlo en el PR).
     */
    private static String mensajeInvalido(AtributoCategoria dato, JsonNode valor) {
        String nombre = "'" + dato.getNombre() + "'";
        return switch (dato.getTipoDato()) {
            case TEXTO -> valor.isString()
                    ? "El dato " + nombre + " no puede superar " + MAXIMO_TEXTO + " caracteres."
                    : "El dato " + nombre + " debe ser un texto.";
            case NUMERO -> "El dato " + nombre + " debe ser un número válido.";
            case FECHA -> "El dato " + nombre + " debe ser una fecha válida.";
            case LISTA -> "El dato " + nombre + " tiene una opción no válida.";
        };
    }
}

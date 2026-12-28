package com.fieldflow.equipos.dto;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.fieldflow.clientes.dto.MaximoCaracteres;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.annotation.JsonDeserialize;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Datos de crear y editar un equipo (CU-04). La sede no viaja en el cuerpo: viene de la ruta. {@code categoriaId} se
 * envía solo al crear: es obligatorio en el grupo {@link AlCrear}; al editar, si viene y es otra categoría, el servicio
 * responde 400 "La categoría no se puede cambiar.". Los textos se recortan antes de validar y el código se pasa a
 * mayúsculas (constructor compacto), así se valida lo mismo que se guarda. Marca, modelo y número de serie en blanco
 * cuentan como ausentes. {@code atributos} (clave = id del dato) lo valida el servicio contra la categoría, porque
 * depende de sus datos; omitirlo equivale a un objeto vacío. Los números se leen exactos ({@link ValorExacto}).
 */
public record EquipoRequest(
        @CodigoValido
        String codigo,

        @NotBlank(message = "El nombre es obligatorio.")
        @MaximoCaracteres(value = 120, message = "El nombre no puede superar 120 caracteres.")
        String nombre,

        @NotNull(groups = EquipoRequest.AlCrear.class, message = "La categoría es obligatoria.")
        UUID categoriaId,

        @Size(max = 80, message = "La marca no puede superar 80 caracteres.")
        String marca,

        @Size(max = 80, message = "El modelo no puede superar 80 caracteres.")
        String modelo,

        @Size(max = 80, message = "El número de serie no puede superar 80 caracteres.")
        String numeroSerie,

        @JsonDeserialize(contentUsing = ValorExacto.class)
        Map<String, JsonNode> atributos) {

    /** Reglas que solo se aplican al crear. */
    public interface AlCrear {
    }

    public EquipoRequest {
        codigo = codigo == null ? null : codigo.trim().toUpperCase(Locale.ROOT);
        nombre = nombre == null ? null : nombre.trim();
        marca = opcional(marca);
        modelo = opcional(modelo);
        numeroSerie = opcional(numeroSerie);
        atributos = atributos == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(atributos));
    }

    /** Opcional: se recorta y, si queda vacío, es ausente (null). */
    private static String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}

package com.fieldflow.catalogo.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/**
 * Reglas de la lista de datos de {@link CategoriaRequest} que miran a más de un elemento (CU-13). Se informan en
 * el elemento que repite a uno anterior: {@code atributos[n].nombre} "Hay dos datos con el mismo nombre." (sin
 * distinguir mayúsculas) y {@code atributos[n].id} "Hay dos datos con el mismo id.". Un elemento null da
 * {@code atributos[n]} "El dato no puede estar vacío.". Los dos últimos mensajes no están en el issue. Los nombres
 * en blanco o demasiado largos no se comparan: ya tienen su propio mensaje.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = AtributosSinRepetir.Validador.class)
public @interface AtributosSinRepetir {

    String NOMBRE_REPETIDO = "Hay dos datos con el mismo nombre.";
    String ID_REPETIDO = "Hay dos datos con el mismo id.";
    String DATO_VACIO = "El dato no puede estar vacío.";
    int MAXIMO_NOMBRE = 80;

    String message() default NOMBRE_REPETIDO;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<AtributosSinRepetir, CategoriaRequest> {

        @Override
        public boolean isValid(CategoriaRequest pedido, ConstraintValidatorContext contexto) {
            if (pedido == null || pedido.atributos() == null) {
                return true;
            }
            contexto.disableDefaultConstraintViolation();
            List<AtributoRequest> atributos = pedido.atributos();
            Set<String> nombres = new HashSet<>();
            Set<UUID> ids = new HashSet<>();
            boolean valido = true;
            for (int i = 0; i < atributos.size(); i++) {
                AtributoRequest dato = atributos.get(i);
                if (dato == null) {
                    contexto.buildConstraintViolationWithTemplate(DATO_VACIO).addPropertyNode("atributos")
                            .addBeanNode().inIterable().atIndex(i).addConstraintViolation();
                    valido = false;
                    continue;
                }
                String nombre = dato.nombre();
                if (nombre != null && !nombre.isBlank() && nombre.length() <= MAXIMO_NOMBRE
                        && !nombres.add(nombre.toLowerCase(Locale.ROOT))) {
                    valido = violacion(contexto, i, "nombre", NOMBRE_REPETIDO);
                }
                if (dato.id() != null && !ids.add(dato.id())) {
                    valido = violacion(contexto, i, "id", ID_REPETIDO);
                }
            }
            return valido;
        }

        private static boolean violacion(ConstraintValidatorContext contexto, int indice, String campo,
                String mensaje) {
            contexto.buildConstraintViolationWithTemplate(mensaje).addPropertyNode("atributos")
                    .addPropertyNode(campo).inIterable().atIndex(indice).addConstraintViolation();
            return false;
        }
    }
}

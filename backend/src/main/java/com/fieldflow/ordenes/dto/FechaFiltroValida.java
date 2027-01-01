package com.fieldflow.ordenes.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.LocalDate;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/**
 * Un filtro de fecha opcional (CU-08, {@code desde} y {@code hasta}): ausente vale; si viene, tiene que ser una fecha
 * {@code AAAA-MM-DD} que exista. Lee la fecha con la misma regla que {@link FechaProgramadaValida} (CU-06).
 */
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = FechaFiltroValida.Validador.class)
public @interface FechaFiltroValida {

    String message();

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<FechaFiltroValida, String> {

        /** La fecha del texto, o null si falta, no es AAAA-MM-DD o no existe. */
        public static LocalDate leer(String texto) {
            return FechaProgramadaValida.Validador.leer(texto);
        }

        @Override
        public boolean isValid(String valor, ConstraintValidatorContext contexto) {
            return valor == null || leer(valor) != null;
        }
    }
}

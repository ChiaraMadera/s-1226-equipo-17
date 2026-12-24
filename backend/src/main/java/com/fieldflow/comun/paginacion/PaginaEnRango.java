package com.fieldflow.comun.paginacion;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/**
 * CU-05 S7 (R4-002): el desplazamiento {@code pagina * tamano} tiene que caber en un int; si no, la consulta
 * fallaría con un 500. Se informa en {@code campos.pagina}. El mensaje no está en ningún issue (señalarlo en el PR).
 * Solo se evalúa con {@code pagina} y {@code tamano} ya válidos, así cada campo recibe un único mensaje.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PaginaEnRango.Validador.class)
public @interface PaginaEnRango {

    String message() default "La página está fuera de rango.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<PaginaEnRango, PaginaRequest> {

        @Override
        public boolean isValid(PaginaRequest valor, ConstraintValidatorContext contexto) {
            if (valor == null || valor.pagina() < 0 || valor.tamano() < PaginaRequest.TAMANO_MINIMO
                    || valor.tamano() > PaginaRequest.TAMANO_MAXIMO) {
                return true;
            }
            if ((long) valor.pagina() * valor.tamano() <= Integer.MAX_VALUE) {
                return true;
            }
            contexto.disableDefaultConstraintViolation();
            contexto.buildConstraintViolationWithTemplate(contexto.getDefaultConstraintMessageTemplate())
                    .addPropertyNode("pagina").addConstraintViolation();
            return false;
        }
    }
}

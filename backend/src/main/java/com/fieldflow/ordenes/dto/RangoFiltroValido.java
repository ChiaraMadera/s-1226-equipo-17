package com.fieldflow.ordenes.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.LocalDate;

import com.fieldflow.comun.paginacion.PaginaEnRango;
import com.fieldflow.comun.paginacion.PaginaRequest;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/**
 * Reglas de {@link FiltroOrdenesRequest} que miran dos parámetros juntos, cada una en su campo y solo con los dos ya
 * válidos (así cada campo recibe un único mensaje):
 * <ul>
 * <li>{@code hasta} no anterior a {@code desde} → "La fecha 'hasta' no puede ser anterior a 'desde'." (issue #8).
 * Iguales vale.</li>
 * <li>{@code pagina * tamano} tiene que caber en un int → "La página está fuera de rango." en {@code pagina}, la misma
 * regla que {@link PaginaEnRango} para {@link PaginaRequest}.</li>
 * </ul>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = RangoFiltroValido.Validador.class)
public @interface RangoFiltroValido {

    String HASTA_ANTERIOR = "La fecha 'hasta' no puede ser anterior a 'desde'.";
    String PAGINA_FUERA_DE_RANGO = "La página está fuera de rango.";

    String message() default HASTA_ANTERIOR;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<RangoFiltroValido, FiltroOrdenesRequest> {

        @Override
        public boolean isValid(FiltroOrdenesRequest f, ConstraintValidatorContext contexto) {
            if (f == null) {
                return true;
            }
            boolean valido = true;
            contexto.disableDefaultConstraintViolation();
            LocalDate desde = f.desdeFiltro();
            LocalDate hasta = f.hastaFiltro();
            if (desde != null && hasta != null && hasta.isBefore(desde)) {
                contexto.buildConstraintViolationWithTemplate(HASTA_ANTERIOR).addPropertyNode("hasta")
                        .addConstraintViolation();
                valido = false;
            }
            if (f.pagina() >= 0 && f.tamano() >= PaginaRequest.TAMANO_MINIMO
                    && f.tamano() <= PaginaRequest.TAMANO_MAXIMO
                    && (long) f.pagina() * f.tamano() > Integer.MAX_VALUE) {
                contexto.buildConstraintViolationWithTemplate(PAGINA_FUERA_DE_RANGO).addPropertyNode("pagina")
                        .addConstraintViolation();
                valido = false;
            }
            return valido;
        }
    }
}

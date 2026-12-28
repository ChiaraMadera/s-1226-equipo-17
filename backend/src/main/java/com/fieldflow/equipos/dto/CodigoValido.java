package com.fieldflow.equipos.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/**
 * Código de un equipo (CU-04): obligatorio, hasta 40 caracteres y sin espacios (ningún carácter de espacio en blanco,
 * también tabulaciones). Un solo mensaje por valor, en el orden de la tabla del issue: obligatorio, largo y espacios.
 * Llega ya recortado y en mayúsculas ({@link EquipoRequest}), así que se valida lo que se guarda.
 */
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = CodigoValido.Validador.class)
public @interface CodigoValido {

    String OBLIGATORIO = "El código es obligatorio.";
    String LARGO = "El código no puede superar 40 caracteres.";
    String ESPACIOS = "El código no puede tener espacios.";
    int MAXIMO = 40;

    String message() default OBLIGATORIO;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<CodigoValido, String> {

        @Override
        public boolean isValid(String codigo, ConstraintValidatorContext contexto) {
            String mensaje = mensaje(codigo);
            if (mensaje == null) {
                return true;
            }
            contexto.disableDefaultConstraintViolation();
            contexto.buildConstraintViolationWithTemplate(mensaje).addConstraintViolation();
            return false;
        }

        private static String mensaje(String codigo) {
            if (codigo == null || codigo.isBlank()) {
                return OBLIGATORIO;
            }
            if (codigo.length() > MAXIMO) {
                return LARGO;
            }
            if (codigo.chars().anyMatch(Character::isWhitespace)) {
                return ESPACIOS;
            }
            return null;
        }
    }
}

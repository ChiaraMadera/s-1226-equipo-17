package com.fieldflow.ordenes.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/**
 * Regla de {@code fechaProgramada} (CU-06), con un solo mensaje por caso: falta → "La fecha es obligatoria."; no es
 * una fecha AAAA-MM-DD que exista → "La fecha no es válida."; es anterior a hoy → "La fecha no puede ser anterior a
 * hoy.". Se recibe como texto para poder responder el mensaje de campo en vez de un cuerpo ilegible.
 * <p>
 * "Hoy" sale del {@link Clock} de la aplicación ({@link com.fieldflow.comun.config.RelojConfig}), que está en
 * America/Argentina/Buenos_Aires: el servidor trabaja en UTC, que a la noche del administrador ya es mañana. El
 * validador lo recibe por constructor (Spring crea los ConstraintValidator), así los tests pueden fijar el día.
 */
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = FechaProgramadaValida.Validador.class)
public @interface FechaProgramadaValida {

    String OBLIGATORIA = "La fecha es obligatoria.";
    String INVALIDA = "La fecha no es válida.";
    String ANTERIOR_A_HOY = "La fecha no puede ser anterior a hoy.";

    String message() default OBLIGATORIA;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<FechaProgramadaValida, String> {

        private static final Pattern FORMATO = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");

        private final Clock reloj;

        public Validador(Clock reloj) {
            this.reloj = reloj;
        }

        /** La fecha del texto, o null si no es AAAA-MM-DD o no existe (2026-02-30 no). */
        public static LocalDate leer(String texto) {
            if (texto == null || !FORMATO.matcher(texto).matches()) {
                return null;
            }
            try {
                return LocalDate.parse(texto);
            } catch (DateTimeParseException ex) {
                return null;
            }
        }

        @Override
        public boolean isValid(String valor, ConstraintValidatorContext contexto) {
            String mensaje = mensaje(valor);
            if (mensaje == null) {
                return true;
            }
            contexto.disableDefaultConstraintViolation();
            contexto.buildConstraintViolationWithTemplate(mensaje).addConstraintViolation();
            return false;
        }

        private String mensaje(String valor) {
            if (valor == null || valor.isBlank()) {
                return OBLIGATORIA;
            }
            LocalDate fecha = leer(valor);
            if (fecha == null) {
                return INVALIDA;
            }
            return fecha.isBefore(LocalDate.now(reloj)) ? ANTERIOR_A_HOY : null;
        }
    }
}

package com.fieldflow.auth.dto;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

/**
 * CU-05: entre {@link #MINIMO} y {@link #MAXIMO} caracteres, con al menos una letra y un número, y como máximo
 * {@link LoginRequest#MAXIMO_BYTES_PASSWORD} bytes UTF-8 (BCrypt usa solo esos).
 * Null y vacía son válidas: al crear lo informa {@code @NotBlank}; al editar significan "conservar la actual".
 * Con {@link #blancoEsValido()} en true (al crear) una contraseña de solo espacios también pasa, así recibe solo
 * el mensaje de obligatoria; al editar se pone en false y se rechaza con el mensaje de la regla.
 */
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PasswordValida.Validador.class)
public @interface PasswordValida {

    int MINIMO = 8;
    int MAXIMO = 72;

    // Se arma con las constantes (expresión constante en compilación): los límites viven en un solo lugar.
    String message() default "La contraseña debe tener entre " + MINIMO + " y " + MAXIMO
            + " caracteres, con letras y números.";

    boolean blancoEsValido() default true;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validador implements ConstraintValidator<PasswordValida, String> {

        private boolean blancoEsValido;

        @Override
        public void initialize(PasswordValida anotacion) {
            blancoEsValido = anotacion.blancoEsValido();
        }

        @Override
        public boolean isValid(String valor, ConstraintValidatorContext contexto) {
            if (valor == null || valor.isEmpty() || (blancoEsValido && valor.isBlank())) {
                return true;
            }
            int largo = valor.codePointCount(0, valor.length());
            return largo >= MINIMO && largo <= MAXIMO
                    && MaximoBytesUtf8.Validador.cabe(valor, LoginRequest.MAXIMO_BYTES_PASSWORD)
                    && valor.codePoints().anyMatch(Character::isLetter)
                    && valor.codePoints().anyMatch(Character::isDigit);
        }
    }
}

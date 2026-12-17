package br.vivamais.saude.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.regex.Pattern;

/**
 * Telefone brasileiro: "(81) 98888-7777", "81988887777" ou "+55 81 98888-7777".
 * Guardado só com dígitos (10 a 13). {@code null} ou vazio é aceito (campo opcional).
 */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Phone.Validator.class)
public @interface Phone {

    String message() default "Telefone inválido. Use DDD + número.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<Phone, String> {

        private static final Pattern ALLOWED = Pattern.compile("^\\+?[0-9 ().-]+$");

        /** Só dígitos; vazio vira {@code null}. Chame apenas com valor já validado. */
        public static String normalize(String raw) {
            return raw == null || raw.isBlank() ? null : raw.replaceAll("\\D", "");
        }

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            if (value == null || value.isBlank()) {
                return true;
            }
            if (!ALLOWED.matcher(value.trim()).matches()) {
                return false;
            }
            int digits = normalize(value).length();
            return digits >= 10 && digits <= 13;
        }
    }
}

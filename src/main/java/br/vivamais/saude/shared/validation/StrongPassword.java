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
import java.nio.charset.StandardCharsets;

/**
 * Política de senha: de 8 a 72 bytes (limite do BCrypt), com ao menos uma letra e um número.
 * {@code null} é aceito: combine com {@code @NotBlank}.
 */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = StrongPassword.Validator.class)
public @interface StrongPassword {

    String message() default "A senha deve ter de 8 a 72 caracteres, com letras e números.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<StrongPassword, String> {
        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            if (value == null || value.isEmpty()) {
                return true;
            }
            int bytes = value.getBytes(StandardCharsets.UTF_8).length;
            boolean hasLetter = value.chars().anyMatch(Character::isLetter);
            boolean hasDigit = value.chars().anyMatch(Character::isDigit);
            return value.length() >= 8 && bytes <= 72 && hasLetter && hasDigit && !value.isBlank();
        }
    }
}

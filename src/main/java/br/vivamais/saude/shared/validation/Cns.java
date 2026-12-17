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

/** Cartão Nacional de Saúde válido: 15 dígitos, início 1, 2, 7, 8 ou 9, soma ponderada múltipla de 11. Vazio é aceito. */
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = Cns.Validator.class)
public @interface Cns {

    String message() default "CNS inválido.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<Cns, String> {

        /** Sem espaços; vazio vira {@code null}. */
        public static String normalize(String raw) {
            return raw == null || raw.isBlank() ? null : raw.replaceAll("\\s", "");
        }

        /** "700000000000005" → "***********0005". */
        public static String mask(String cns) {
            return cns == null ? null : "*".repeat(cns.length() - 4) + cns.substring(cns.length() - 4);
        }

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            String cns = normalize(value);
            if (cns == null) {
                return true;
            }
            if (!cns.matches("[12789][0-9]{14}")) {
                return false;
            }
            int sum = 0;
            for (int i = 0; i < 15; i++) {
                sum += (cns.charAt(i) - '0') * (15 - i);
            }
            return sum % 11 == 0;
        }
    }
}

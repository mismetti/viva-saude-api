package br.vivamais.saude.shared.validation;

import br.vivamais.saude.modules.auth.dto.AuthDtos.RegisterRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ValidationTest {

    final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @ParameterizedTest
    @ValueSource(strings = {"52998224725", "529.982.247-25", "123.456.789-09", "39053344705"})
    void validCpfs(String cpf) {
        assertThat(Cpfs.isValid(cpf)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"52998224724", "111.111.111-11", "00000000000", "1234567890", "529.982.247-2x", "52998224725 1", ""})
    void invalidCpfs(String cpf) {
        assertThat(Cpfs.isValid(cpf)).isFalse();
    }

    @Test
    void cpfIsMaskedAndNormalized() {
        assertThat(Cpfs.normalize("529.982.247-25")).isEqualTo("52998224725");
        assertThat(Cpfs.mask("52998224725")).isEqualTo("***.982.247-**");
    }

    @Test
    void cnsIsValidatedAndMasked() {
        Cns.Validator v = new Cns.Validator();
        assertThat(v.isValid("700 0000 0000 0005", null)).isTrue();
        assertThat(v.isValid(null, null)).as("campo opcional").isTrue();
        assertThat(v.isValid("700000000000001", null)).as("dígito errado").isFalse();
        assertThat(v.isValid("300000000000000", null)).as("início inválido").isFalse();
        assertThat(v.isValid("70000000000000", null)).as("14 dígitos").isFalse();
        assertThat(Cns.Validator.mask("700000000000005")).isEqualTo("***********0005");
    }

    @ParameterizedTest
    @ValueSource(strings = {"curta1", "somenteletras", "1234567890", "abcdefghij"})
    void weakPasswordsAreRejected(String password) {
        assertThat(new StrongPassword.Validator().isValid(password, null)).isFalse();
    }

    @Test
    void passwordOver72BytesIsRejected() {
        assertThat(new StrongPassword.Validator().isValid("Senha1" + "é".repeat(34), null)).isFalse();
        assertThat(new StrongPassword.Validator().isValid("Senha@2026", null)).isTrue();
    }

    @Test
    void phoneValidation() {
        var v = new Phone.Validator();
        assertThat(v.isValid("(81) 98888-7777", null)).isTrue();
        assertThat(v.isValid("+55 81 98888-7777", null)).isTrue();
        assertThat(v.isValid("(((((((((((", null)).isFalse();
        assertThat(v.isValid("12345", null)).isFalse();
        assertThat(Phone.Validator.normalize("(81) 98888-7777")).isEqualTo("81988887777");
    }

    @Test
    void registerRequestReportsEveryInvalidField() {
        var request = new RegisterRequest("", "a@b", "111.111.111-11", "fraca", "abc",
                LocalDate.now().plusDays(1), false);

        Set<String> fields = validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath).map(Object::toString)
                .collect(java.util.stream.Collectors.toSet());

        assertThat(fields).containsExactlyInAnyOrder("fullName", "email", "cpf", "password", "phone", "birthDate", "acceptTerms");
        assertThat(request.toString()).doesNotContain("fraca");
    }
}

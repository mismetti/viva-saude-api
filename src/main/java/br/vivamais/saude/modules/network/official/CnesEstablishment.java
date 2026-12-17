package br.vivamais.saude.modules.network.official;

import java.time.LocalDate;

/**
 * Os campos do CNES que a Rede SUS usa. O resto da resposta (CNPJ, razão social, e-mail de contato,
 * que pode ser de uma pessoa) é descartado na leitura e nunca é gravado.
 */
public record CnesEstablishment(
        int cnesCode,
        String tradeName,
        int typeCode,
        String street,
        String number,
        String district,
        String zipCode,
        String phone,
        Double latitude,
        Double longitude,
        String shiftCode,
        String shiftDescription,
        String susOutpatient,
        String administrativeSphere,
        boolean inpatientCare,
        boolean surgicalCenter,
        boolean obstetricCenter,
        boolean neonatalCenter,
        int municipalityCode6,
        LocalDate updatedOn) {
}

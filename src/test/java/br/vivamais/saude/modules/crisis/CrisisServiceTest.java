package br.vivamais.saude.modules.crisis;

import br.vivamais.saude.modules.crisis.dto.CrisisDtos.EmergencyContactResponse;
import br.vivamais.saude.modules.crisis.service.CrisisService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CrisisServiceTest {

    final CrisisService service = new CrisisService();

    @Test
    void samuAndCvvAreHighlighted() {
        assertThat(service.contacts())
                .filteredOn(EmergencyContactResponse::highlighted)
                .extracting(EmergencyContactResponse::phone)
                .containsExactly("192", "188");
    }

    @Test
    void guidanceStatesItDoesNotReplaceProfessionalCare() {
        assertThat(service.guidance().disclaimer()).contains("não substitui atendimento profissional");
        assertThat(service.guidance().immediateSteps()).isNotEmpty();
    }
}

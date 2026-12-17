package br.vivamais.saude.modules.crisis.dto;

import java.util.List;

public final class CrisisDtos {

    private CrisisDtos() {
    }

    public record EmergencyContactResponse(String code, String name, String phone, String description, boolean available24h,
                                           boolean highlighted) {
    }

    public record CrisisGuidanceResponse(List<String> immediateSteps, List<CareOption> whereToSeekCare, String disclaimer) {
    }

    public record CareOption(String service, String whenToUse) {
    }
}

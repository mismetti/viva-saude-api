package br.vivamais.saude.modules.crisis.service;

import br.vivamais.saude.modules.crisis.dto.CrisisDtos.CareOption;
import br.vivamais.saude.modules.crisis.dto.CrisisDtos.CrisisGuidanceResponse;
import br.vivamais.saude.modules.crisis.dto.CrisisDtos.EmergencyContactResponse;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Conteúdo de ajuda em crises. Público, sem login e sem banco: precisa responder mesmo
 * se o banco estiver fora do ar. Não diagnostica nem avalia risco — só orienta e encaminha.
 */
@Service
public class CrisisService {

    private static final List<EmergencyContactResponse> CONTACTS = List.of(
            new EmergencyContactResponse("SAMU", "SAMU", "192", "Urgências e emergências", true, true),
            new EmergencyContactResponse("CVV", "CVV — Centro de Valorização da Vida", "188",
                    "Apoio emocional e prevenção do suicídio", true, true),
            new EmergencyContactResponse("PM", "Polícia Militar", "190", "Situações de violência ou risco à segurança", true, false),
            new EmergencyContactResponse("BOMBEIROS", "Corpo de Bombeiros", "193", "Resgate e salvamento", true, false),
            new EmergencyContactResponse("LIGUE180", "Central de Atendimento à Mulher", "180", "Violência contra a mulher", true, false),
            new EmergencyContactResponse("DISQUE100", "Disque Direitos Humanos", "100", "Violações de direitos humanos", true, false));

    private static final CrisisGuidanceResponse GUIDANCE = new CrisisGuidanceResponse(
            List.of(
                    "Se puder, fique perto de alguém de confiança ou chame essa pessoa.",
                    "Afaste-se de lugares ou objetos que possam colocar você em risco.",
                    "Respire devagar. Você pode pedir ajuda mesmo sem saber explicar o que sente.",
                    "Ligue 188 para conversar ou 192 se houver perigo imediato."),
            List.of(
                    new CareOption("UPA ou pronto-socorro", "Situações urgentes, a qualquer hora."),
                    new CareOption("CAPS", "Acolhimento em saúde mental, muitas vezes sem agendamento."),
                    new CareOption("UBS", "Acompanhamento contínuo com a equipe de saúde.")),
            "Este conteúdo é informativo e não substitui atendimento profissional. "
                    + "A plataforma não faz diagnósticos nem avaliações de risco.");

    public List<EmergencyContactResponse> contacts() {
        return CONTACTS;
    }

    public CrisisGuidanceResponse guidance() {
        return GUIDANCE;
    }
}

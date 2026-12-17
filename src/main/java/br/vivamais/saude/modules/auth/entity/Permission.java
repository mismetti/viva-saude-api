package br.vivamais.saude.modules.auth.entity;

/**
 * Permissões finas. Viram autoridades do Spring Security e são usadas nos endpoints com
 * {@code @PreAuthorize("hasAuthority('...')")}. São derivadas do perfil no servidor:
 * o token só carrega o perfil, nunca a lista de permissões.
 */
public enum Permission {
    /** Ler os próprios dados de paciente (resumo, histórico etc.). */
    PATIENT_DATA_SELF,
    /** Ler dados de pacientes que autorizaram o atendimento (autorização ativa). */
    PATIENT_DATA_AUTHORIZED,
    /** Ler indicadores administrativos agregados. */
    INDICATORS_READ,
    /** Ler estatísticas de saúde anonimizadas e agregadas (nenhum dado individual). */
    HEALTH_INDICATORS_READ,
    /** Criar usuários, mudar perfil e ativar/desativar contas. */
    USERS_MANAGE,
    /** Conceder, revogar e transferir autorizações de atendimento; ver quais pacientes cada profissional atende. */
    CARE_ACCESS_MANAGE,
    /**
     * Atualizar dados cadastrais de contato de um paciente (telefone, endereço, contato de emergência e unidade de
     * referência). Nunca dá acesso a dado de saúde.
     */
    PATIENT_REGISTRATION_MANAGE,
    /** Consultar as configurações do sistema. */
    SETTINGS_READ
}

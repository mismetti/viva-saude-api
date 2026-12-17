package br.vivamais.saude.modules.privacy.entity;

/** Ações auditáveis. Novos módulos acrescentam as suas. Nunca guarde senha, token ou dado de saúde nos detalhes. */
public enum AuditAction {
    // Autenticação e conta
    REGISTER,
    LOGIN,
    LOGOUT,
    LOGOUT_ALL,
    REFRESH_TOKEN_REUSE,
    PASSWORD_RESET_REQUESTED,
    PASSWORD_RESET,
    PASSWORD_CHANGED,
    PROFILE_UPDATED,
    // Administração
    USER_CREATED,
    USER_ROLE_CHANGED,
    USER_STATUS_CHANGED,
    // Acesso a dados de pacientes
    CARE_ACCESS_GRANTED,
    CARE_ACCESS_REVOKED,
    READ_PATIENT_SUMMARY,
    READ_PATIENT_PROFILE,
    PATIENT_PROFILE_UPDATED,
    READ_PATIENT_REGISTRATION,
    PATIENT_REGISTRATION_UPDATED,
    READ_HEALTH_DOCUMENT,
    HEALTH_RECORD_CREATED,
    HEALTH_RECORD_VERIFIED,
    HEALTH_RECORD_CORRECTED,
    HEALTH_RECORD_DELETED,
    // Estatísticas (sem titular: só dados agregados)
    READ_HEALTH_INDICATORS,
    // Já existentes
    READ_ACCESS_LOG,
    READ_HEALTH_RECORD,
    EVALUATE_APPOINTMENT,
    EXPORT_PERSONAL_DATA,
    CONSENT_CHANGED
}

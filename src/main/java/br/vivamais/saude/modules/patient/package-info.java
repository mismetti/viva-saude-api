/**
 * Módulo: Pacientes e autorização de acesso. <b>Parcial.</b>
 * <p>Pronto: {@code PatientAccessPolicy} (regra central "quem pode ver dados de qual paciente"),
 * autorizações de atendimento ({@code care_access_grants}) e resumo de identificação do paciente.</p>
 * <p>Pendente: dados cadastrais de saúde (Cartão SUS, município, unidade de referência).
 * Todo módulo de dados de saúde deve chamar {@code PatientAccessPolicy.requireAccess} com o usuário do token.</p>
 */
package br.vivamais.saude.modules.patient;

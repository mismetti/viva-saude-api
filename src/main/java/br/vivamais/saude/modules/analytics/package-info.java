/**
 * Módulo: Indicadores e estatísticas. <b>Pronto</b>: indicadores de contas e estatísticas de saúde (atendimentos e encaminhamentos do prontuário).
 * <p>Somente dados anonimizados e agregados (LGPD art. 12), com supressão de grupos pequenos (app.privacy.min-group-size). Contas: INDICATORS_READ (GESTOR e ADMIN). Saúde: HEALTH_INDICATORS_READ (PROFISSIONAL_SAUDE, GESTOR e ADMIN), lendo só as views anonimizadas de V11.</p>
 * <p>Seguir a mesma organização dos módulos prontos (auth, network, privacy):
 * controller · service · repository · entity · dto · mapper, com migrations em db/migration.</p>
 */
package br.vivamais.saude.modules.analytics;

/**
 * Módulo: Prontuário pessoal longitudinal.
 * <p>{@code health_records} guarda o que todo registro tem (origem, data do evento, data do registro, responsável,
 * verificação e fonte); cada categoria tem a própria tabela. A origem é definida no servidor e nunca muda.
 * Todo acesso passa pela PatientAccessPolicy. Ausência de registro nunca é apresentada como ausência do evento.</p>
 */
package br.vivamais.saude.modules.healthrecord;

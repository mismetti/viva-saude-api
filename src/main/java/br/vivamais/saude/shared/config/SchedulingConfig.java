package br.vivamais.saude.shared.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Habilita tarefas agendadas (ex.: limpeza de sessões vencidas). */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}

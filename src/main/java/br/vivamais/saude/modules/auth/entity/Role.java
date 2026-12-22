package br.vivamais.saude.modules.auth.entity;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import static br.vivamais.saude.modules.auth.entity.Permission.CARE_ACCESS_MANAGE;
import static br.vivamais.saude.modules.auth.entity.Permission.PATIENT_REGISTRATION_MANAGE;
import static br.vivamais.saude.modules.auth.entity.Permission.HEALTH_INDICATORS_READ;
import static br.vivamais.saude.modules.auth.entity.Permission.INDICATORS_READ;
import static br.vivamais.saude.modules.auth.entity.Permission.PATIENT_DATA_AUTHORIZED;
import static br.vivamais.saude.modules.auth.entity.Permission.PATIENT_DATA_SELF;
import static br.vivamais.saude.modules.auth.entity.Permission.SETTINGS_READ;
import static br.vivamais.saude.modules.auth.entity.Permission.USERS_MANAGE;

/**
 * Perfis de acesso e as permissões de cada um.
 * <ul>
 *   <li>PACIENTE: somente os próprios dados.</li>
 *   <li>PROFISSIONAL_SAUDE: dados de pacientes com autorização de atendimento ativa e estatísticas anonimizadas.</li>
 *   <li>GESTOR: indicadores administrativos agregados e distribuição dos pacientes entre os profissionais
 *   (vê nome e idade do paciente e quem o atende) e atualização dos dados de contato do paciente; nenhum dado de saúde.</li>
 *   <li>ADMIN: usuários, autorizações de atendimento e configurações; também não lê dados de saúde.</li>
 * </ul>
 */
public enum Role {
    PACIENTE(EnumSet.of(PATIENT_DATA_SELF)),
    PROFISSIONAL_SAUDE(EnumSet.of(PATIENT_DATA_AUTHORIZED, HEALTH_INDICATORS_READ)),
    GESTOR(EnumSet.of(INDICATORS_READ, HEALTH_INDICATORS_READ, CARE_ACCESS_MANAGE, PATIENT_REGISTRATION_MANAGE)),
    // Administração: contas, configurações e estatísticas agregadas. Não vê nem gerencia pacientes.
    ADMIN(EnumSet.of(USERS_MANAGE, SETTINGS_READ, INDICATORS_READ, HEALTH_INDICATORS_READ));

    private final Set<Permission> permissions;

    Role(Set<Permission> permissions) {
        this.permissions = Collections.unmodifiableSet(permissions);
    }

    public Set<Permission> permissions() {
        return permissions;
    }

    public boolean has(Permission permission) {
        return permissions.contains(permission);
    }

    /** Converte sem lançar exceção: perfil desconhecido (ex.: token antigo) vira {@code null}. */
    public static Role parse(String value) {
        if (value == null) {
            return null;
        }
        for (Role r : values()) {
            if (r.name().equals(value)) {
                return r;
            }
        }
        return null;
    }
}

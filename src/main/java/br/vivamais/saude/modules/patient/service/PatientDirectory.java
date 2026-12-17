package br.vivamais.saude.modules.patient.service;

import br.vivamais.saude.modules.auth.entity.Role;
import br.vivamais.saude.modules.auth.entity.User;
import br.vivamais.saude.modules.auth.repository.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/** Consulta de contas de pacientes e profissionais a partir do módulo auth. */
@Component
public class PatientDirectory {

    private final UserRepository users;

    public PatientDirectory(UserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public boolean isPatient(UUID id) {
        return users.findById(id).map(u -> u.getRole() == Role.PACIENTE).orElse(false);
    }

    @Transactional(readOnly = true)
    public Optional<User> find(UUID id) {
        return users.findById(id);
    }

    /** Nomes por id, em uma única consulta. */
    @Transactional(readOnly = true)
    public Map<UUID, String> names(Collection<UUID> ids) {
        return users.findAllById(ids).stream().collect(Collectors.toMap(User::getId, User::getFullName));
    }
}

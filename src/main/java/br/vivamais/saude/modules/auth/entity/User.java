package br.vivamais.saude.modules.auth.entity;

import br.vivamais.saude.shared.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;

@Entity
@Table(name = "users")
public class User extends BaseEntity {

    @Column(nullable = false, length = 160)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 160)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(nullable = false)
    private boolean active = true;

    /** Somente dígitos. */
    @Column(length = 11)
    private String cpf;

    /** Somente dígitos (DDD + número, opcionalmente com DDI). */
    @Column(length = 13)
    private String phone;

    @Column(name = "birth_date")
    private LocalDate birthDate;

    @Column(name = "terms_accepted_at", columnDefinition = "timestamptz")
    private Instant termsAcceptedAt;

    @Column(name = "password_changed_at", columnDefinition = "timestamptz")
    private Instant passwordChangedAt;

    @Column(name = "last_login_at", columnDefinition = "timestamptz")
    private Instant lastLoginAt;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "locked_until", columnDefinition = "timestamptz")
    private Instant lockedUntil;

    protected User() {
    }

    public User(String email, String passwordHash, String fullName, Role role) {
        // Prólogo (Java 25): e-mail sempre normalizado, coerente com o índice único em lower(email).
        this.email = normalizeEmail(email);
        super();
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
    }

    public static String normalizeEmail(String email) {
        return Objects.requireNonNull(email, "email").trim().toLowerCase(Locale.ROOT);
    }

    // ---- regras de domínio -------------------------------------------------------------------

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public void recordSuccessfulLogin(Instant now) {
        this.lastLoginAt = now;
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
    }

    public void changePassword(String newHash, Instant now) {
        this.passwordHash = newHash;
        this.passwordChangedAt = now;
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
    }

    /** Atualiza o hash para um custo maior sem mudar a senha (não conta como troca de senha). */
    public void upgradePasswordHash(String newHash) {
        this.passwordHash = newHash;
    }

    public void updatePersonalData(String fullName, String phone, LocalDate birthDate) {
        this.fullName = fullName;
        this.phone = phone;
        this.birthDate = birthDate;
    }

    public void setPersonalData(String cpf, String phone, LocalDate birthDate) {
        this.cpf = cpf;
        this.phone = phone;
        this.birthDate = birthDate;
    }

    public void acceptTerms(Instant now) {
        this.termsAcceptedAt = now;
    }

    public void changeRole(Role role) {
        this.role = Objects.requireNonNull(role);
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    // ---- leitura ----------------------------------------------------------------------------

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public String getCpf() {
        return cpf;
    }

    public String getPhone() {
        return phone;
    }

    public LocalDate getBirthDate() {
        return birthDate;
    }

    public Instant getTermsAcceptedAt() {
        return termsAcceptedAt;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public int getFailedLoginAttempts() {
        return failedLoginAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    @Override
    public String toString() {
        // Nunca inclui hash de senha, CPF, telefone ou e-mail.
        return "User[id=" + getId() + ", role=" + role + ", active=" + active + "]";
    }
}

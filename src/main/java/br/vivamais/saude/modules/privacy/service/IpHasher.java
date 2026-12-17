package br.vivamais.saude.modules.privacy.service;

import br.vivamais.saude.shared.config.AppProperties;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

/**
 * HMAC-SHA256 do IP com uma pimenta secreta (minimização — LGPD art. 6º, III).
 * Sem pimenta configurada, o IP simplesmente não é registrado.
 */
@Component
public class IpHasher {

    private final byte[] pepper;

    public IpHasher(AppProperties props) {
        String p = props.privacy().auditIpPepper();
        this.pepper = p == null || p.isBlank() ? null : p.getBytes(StandardCharsets.UTF_8);
    }

    public String hash(String ip) {
        if (ip == null || ip.isBlank() || pepper == null) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pepper, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(ip.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 indisponível", e);
        }
    }
}

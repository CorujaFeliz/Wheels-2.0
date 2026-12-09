package bikeshop.model;

import java.security.SecureRandom;
import java.time.LocalDateTime;

public class Token {

    private final String tokenValue;
    private final LocalDateTime expiration;
    private final boolean used;

    /** Construtor para gerar um token novo com TTL em minutos */
    public Token(int minutesToExpire) {
        this.tokenValue = generateSecureToken();
        this.expiration = LocalDateTime.now().plusMinutes(minutesToExpire);
        this.used       = false;
    }

    /** Construtor para reidratar do banco (tokenValue, expiration, used) */
    public Token(String tokenValue, LocalDateTime expiration, boolean used) {
        this.tokenValue = tokenValue;
        this.expiration = expiration;
        this.used       = used;
    }

    private String generateSecureToken() {
        int code = new SecureRandom().nextInt(100_000_000);
        return String.format(java.util.Locale.ROOT, "%08d", code);
    }
    public static Token generateForCustomer(int customerId) {
        // O customerId é só para manter assinatura; não é necessário para gerar o valor do token
        // Se quiser customizar o TTL, altere o valor abaixo (exemplo: 15 minutos)
        int TTL_MINUTES = 15;
        return new Token(TTL_MINUTES);
    }
    public String getTokenValue() {
        return tokenValue;
    }

    public LocalDateTime getExpiration() {
        return expiration;
    }

    public boolean isUsed() {
        return used;
    }

    @Override
    public String toString() {
        return "Token{" +
                "tokenValue='" + tokenValue + '\'' +
                ", expiration=" + expiration +
                ", used=" + used +
                '}';
    }
}

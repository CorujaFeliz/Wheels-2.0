package bikeshop.servicos;

import bikeshop.dao.AppDAO;
import java.sql.SQLException;
import java.util.Objects;

/**
 * Serviço responsável pela validação e pelo consumo do token de login.
 */
public class TokenServicos {

    private final AppDAO dao;

    /**
     * @param dao        DAO unificado para persistência
     */
    public TokenServicos(AppDAO dao) {
        this.dao = Objects.requireNonNull(dao, "dao não pode ser nulo");
    }

    /**
     * Valida e consome o token dado, marcando-o como usado.
     * @param tokenValue valor do token
     * @return true se válido e consumido; false caso contrário
     */
    public boolean validateAndConsume(int customerId, String tokenValue) throws SQLException {
        return dao.consumeToken(customerId, tokenValue);
    }
}

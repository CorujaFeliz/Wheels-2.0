package bikeshop.dao;

import bikeshop.db.DataConnection;
import bikeshop.logic.security.SegurancaCripto;
import bikeshop.model.Bike;
import bikeshop.model.Customer;
import bikeshop.model.Hire;
import bikeshop.model.Token;
import java.sql.SQLException;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;


/**
 * DAO unificado: todas as operações de persistência em um só lugar.
 */
public class AppDAO {
    //admin-palestrinha
    private static final String ADMIN_EMAIL = "Email aqui";
    private static final String ADMIN_PASSWORD = "infnet";
    private static final String ADMIN_TOKEN = "123456";
    private static final bikeshop.model.Customer ADMIN_MOCK = new bikeshop.model.Customer(
            "Raphael Demo", "22222-140", ADMIN_EMAIL, "21989440892", "infnet", true
    );
    private final SegurancaCripto cripto;

    public AppDAO(SegurancaCripto cripto) {
        this.cripto = cripto;
    }

    // ------- BIKE -------

    public void insertBike(Bike bike) throws SQLException {
        String sql = "INSERT INTO bike (bikeNumber, modelo, deposit, rate) VALUES (?, ?, ?, ?)";
        try (Connection c = DataConnection.getConnection();
             PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, bike.getBikeNumber());
            s.setString(2, bike.getModelo());
            s.setInt(3, bike.getDeposit());
            s.setInt(4, bike.getRate());
            s.executeUpdate();
        }
    }

    public List<Bike> findAvailableBikes() throws SQLException {
        String sql = "SELECT bikeNumber, modelo, true AS disponivel, deposit, rate FROM bike WHERE customer_id IS NULL";
        List<Bike> list = new ArrayList<>();
        try (Connection c = DataConnection.getConnection();
             PreparedStatement s = c.prepareStatement(sql);
             ResultSet rs = s.executeQuery()) {
            while (rs.next()) {
                list.add(readBike(rs));
            }
        }
        return list;
    }

    public int countAvailableBikes() throws SQLException {
        String sql = "SELECT COUNT(*) FROM bike WHERE customer_id IS NULL";
        try (Connection c = DataConnection.getConnection();
             PreparedStatement s = c.prepareStatement(sql);
             ResultSet rs = s.executeQuery()) {
            if (rs.next()) return rs.getInt(1);
        }
        return 0;
    }

    public Bike findBikeByNumber(int bikeNumber) {
        try (Connection c = DataConnection.getConnection()) {
            return findBikeByNumber(c, bikeNumber);
        } catch (SQLException e) {
            System.err.println("Erro em findBikeByNumber: " + e.getMessage());
            return null;
        }
    }

    private Bike findBikeByNumber(Connection c, int bikeNumber) throws SQLException {
        String sql = "SELECT bikeNumber, modelo, customer_id IS NULL AS disponivel, deposit, rate "
                + "FROM bike WHERE bikeNumber = ?";
        try (PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, bikeNumber);
            try (ResultSet rs = s.executeQuery()) {
                return rs.next() ? readBike(rs) : null;
            }
        }
    }

    private Bike readBike(ResultSet rs) throws SQLException {
        return new Bike(rs.getInt("bikeNumber"), rs.getString("modelo"), rs.getBoolean("disponivel"),
                rs.getInt("deposit"), rs.getInt("rate"));
    }

    // ------- CUSTOMER -------

    public int insertCustomer(Customer customer) throws SQLException{
        String sql = "INSERT INTO customer (nome, postcode, email, telefone, senha, email_verificado) VALUES (?, ?, ?, ?, ?, ?)";
        try (var conn = DataConnection.getConnection();
             var stmt = conn.prepareStatement(sql,Statement.RETURN_GENERATED_KEYS)) {

            stmt.setString(1, SegurancaCripto.criptografar(customer.getNome()));
            stmt.setString(2, SegurancaCripto.criptografar(customer.getPostcode()));
            stmt.setString(3, SegurancaCripto.criptografar(customer.getEmail()));
            stmt.setString(4, SegurancaCripto.criptografar(customer.getTelefone()));
            stmt.setString(5, customer.getSenhaHash()); // Hash já aplicado no controller
            stmt.setBoolean(6, customer.isEmailVerificado());
            stmt.executeUpdate();

            try (ResultSet keys = stmt.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getInt(1);
                }
                throw new SQLException("O MySQL não retornou o ID do cliente.");
            }
        }
    }

    public Customer findCustomerByEmail(String email) {
        String sql = "SELECT id, nome, postcode, email, telefone, senha, email_verificado FROM customer";
        try (var conn = DataConnection.getConnection();
             var stmt = conn.prepareStatement(sql)) {
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    String emailSalvo = SegurancaCripto.descriptografar(rs.getString("email"));
                    if (!emailSalvo.equalsIgnoreCase(email.trim())) {
                        continue;
                    }
                    return new Customer(
                            rs.getInt("id"),
                            SegurancaCripto.descriptografar(rs.getString("nome")),
                            SegurancaCripto.descriptografar(rs.getString("postcode")),
                            emailSalvo,
                            SegurancaCripto.descriptografar(rs.getString("telefone")),
                            rs.getString("senha"),
                            rs.getBoolean("email_verificado")
                    );
                }
            }
        } catch (SQLException e) {
            System.err.println("Erro em findCustomerByEmail: " + e.getMessage());
        }
        return null;
    }

    public Customer findCustomerById(int id) {
        String sql = "SELECT id, nome, postcode, email, telefone, senha, email_verificado FROM customer WHERE id = ?";
        try (var conn = DataConnection.getConnection();
             var stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, id);
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return new Customer(
                            rs.getInt("id"),
                            SegurancaCripto.descriptografar(rs.getString("nome")),
                            SegurancaCripto.descriptografar(rs.getString("postcode")),
                            SegurancaCripto.descriptografar(rs.getString("email")),
                            SegurancaCripto.descriptografar(rs.getString("telefone")),
                            rs.getString("senha"),
                            rs.getBoolean("email_verificado")
                    );
                }
            }
        } catch (SQLException e) {
            System.err.println("Erro em findCustomerById: " + e.getMessage());
        }
        return null;
    }

    public Customer loginCustomer(String email, String senhaPlain) {
        Customer c = findCustomerByEmail(email);

        if (email.equals(ADMIN_EMAIL) && senhaPlain.equals(ADMIN_PASSWORD)) {
            return ADMIN_MOCK;
        }
        if (c == null) {
            System.out.println("Cliente não encontrado.");
            return null;
        }
        if (!cripto.verificar(senhaPlain, c.getSenhaHash())) {
            System.out.println("Senha inválida.");
            return null;
        }
        if (!c.isEmailVerificado()) {
            System.out.println("Email ainda não verificado.");
            return null;
        }
        return c;
    }

    public boolean updateCustomerEmailVerified(int customerId, boolean verified) {
        String sql = "UPDATE customer SET email_verificado = ? WHERE id = ?";
        try (var conn = DataConnection.getConnection();
             var stmt = conn.prepareStatement(sql)) {
            stmt.setBoolean(1, verified);
            stmt.setInt(2, customerId);
            return stmt.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("Erro em updateCustomerEmailVerified: " + e.getMessage());
        }
        return false;
    }
    public boolean deleteCliente(int id) throws SQLException {
        String deleteCustomer = """
                DELETE FROM customer
                WHERE id = ?
                  AND NOT EXISTS (SELECT 1 FROM hire WHERE customer_id = ?)
                  AND NOT EXISTS (SELECT 1 FROM bike WHERE customer_id = ?)
                """;
        try (Connection c = DataConnection.getConnection()) {
            c.setAutoCommit(false);
            try (PreparedStatement tokens = c.prepareStatement("DELETE FROM tokens WHERE customer_id = ?");
                 PreparedStatement customer = c.prepareStatement(deleteCustomer)) {
                tokens.setInt(1, id);
                tokens.executeUpdate();
                customer.setInt(1, id);
                customer.setInt(2, id);
                customer.setInt(3, id);
                if (customer.executeUpdate() != 1) {
                    c.rollback();
                    return false;
                }
                c.commit();
                return true;
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    // ------- HIRE / RENTAL -------

    public Hire insertHire(int customerId, int bikeNumber, LocalDate startDate, int numberOfDays) throws SQLException {
        Customer customer = findCustomerById(customerId);
        if (customer == null || numberOfDays < 1) {
            return null;
        }
        String rentBike = "UPDATE bike SET customer_id = ? WHERE bikeNumber = ? AND customer_id IS NULL";
        String insert = """
                INSERT INTO hire (customer_id, bike_id, startDate, numberOfDays)
                SELECT ?, id, ?, ? FROM bike WHERE bikeNumber = ?
                """;
        try (Connection c = DataConnection.getConnection()) {
            c.setAutoCommit(false);
            try (PreparedStatement bikeUpdate = c.prepareStatement(rentBike);
                 PreparedStatement rental = c.prepareStatement(insert, Statement.RETURN_GENERATED_KEYS)) {
                bikeUpdate.setInt(1, customerId);
                bikeUpdate.setInt(2, bikeNumber);
                if (bikeUpdate.executeUpdate() != 1) {
                    c.rollback();
                    return null;
                }
                rental.setInt(1, customerId);
                rental.setDate(2, Date.valueOf(startDate));
                rental.setInt(3, numberOfDays);
                rental.setInt(4, bikeNumber);
                rental.executeUpdate();
                int hireId;
                try (ResultSet keys = rental.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("O MySQL não retornou o ID do aluguel.");
                    }
                    hireId = keys.getInt(1);
                }
                Bike bike = findBikeByNumber(c, bikeNumber);
                c.commit();
                return new Hire(hireId, startDate, numberOfDays, bike, customer);
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        }
    }

    public Hire findHireById(int hireId) {
        String sql = """
                SELECT h.customer_id, h.startDate, h.numberOfDays, h.end_date,
                       b.bikeNumber, b.modelo, b.customer_id IS NULL AS disponivel, b.deposit, b.rate
                FROM hire h JOIN bike b ON b.id = h.bike_id WHERE h.id = ?
                """;
        try (Connection c = DataConnection.getConnection();
             PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, hireId);
            try (ResultSet rs = s.executeQuery()) {
                if (rs.next()) {
                    LocalDate start = rs.getObject("startDate", LocalDate.class);
                    int days = rs.getInt("numberOfDays");
                    int custId = rs.getInt("customer_id");
                    Date rawEndDate = rs.getDate("end_date");
                    LocalDate endDate = rawEndDate != null ? rawEndDate.toLocalDate() : null;

                    Bike bike = readBike(rs);
                    Customer cust = findCustomerById(custId);
                    Hire hire = new Hire(hireId, start, days, bike, cust);
                    if (endDate != null) hire.setEndDate(endDate);
                    return hire;
                }
            }
        } catch (SQLException e) {
            System.err.println("Erro ao buscar aluguel: " + e.getMessage());
        }
        return null;
    }

    public boolean endHire(int hireId) throws SQLException {
        String sql = """
                UPDATE hire h JOIN bike b ON b.id = h.bike_id
                SET h.end_date = CURRENT_DATE(),
                    b.customer_id = CASE WHEN b.customer_id = h.customer_id THEN NULL ELSE b.customer_id END
                WHERE h.id = ? AND h.end_date IS NULL
                """;
        try (Connection c = DataConnection.getConnection();
             PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, hireId);
            return s.executeUpdate() > 0;
        }
    }

    public boolean deleteHire(int hireId) throws SQLException {
        String sql = "DELETE FROM hire WHERE id = ? AND end_date IS NOT NULL";
        try (Connection c = DataConnection.getConnection();
             PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, hireId);
            return s.executeUpdate() == 1;
        }
    }

    public int deleteOldCompletedHires(int daysThreshold) {
        String sql = "DELETE FROM hire WHERE end_date IS NOT NULL AND end_date < DATE_SUB(CURRENT_DATE(), INTERVAL ? DAY)";
        try (Connection c = DataConnection.getConnection();
             PreparedStatement s = c.prepareStatement(sql)) {
            s.setInt(1, daysThreshold);
            return s.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Erro ao limpar alugueis antigos: " + e.getMessage());
            return 0;
        }
    }

    // ------- TOKEN -------

    public boolean insertToken(int customerId, Token token) {
        String sql = "INSERT INTO tokens (customer_id, token_value, expiration, used) VALUES (?, ?, ?, ?)";
        try (Connection conn = DataConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, customerId);
            stmt.setString(2, token.getTokenValue());
            stmt.setTimestamp(3, Timestamp.valueOf(token.getExpiration()));
            stmt.setBoolean(4, token.isUsed());
            return stmt.executeUpdate() == 1;
        } catch (SQLException e) {
            System.err.println("Erro ao inserir token: " + e.getMessage());
            return false;
        }
    }

    public Token findValidToken(String tokenValue) {
        String sql = "SELECT token_value, expiration, used FROM tokens WHERE token_value = ? AND used = false AND expiration >= ?";
        try (Connection conn = DataConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, tokenValue);
            stmt.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    String value = rs.getString("token_value");
                    LocalDateTime exp = rs.getTimestamp("expiration").toLocalDateTime();
                    boolean used = rs.getBoolean("used");
                    return new Token(value, exp, used);
                }
            }
        } catch (SQLException e) {
            System.err.println("Erro ao buscar token válido: " + e.getMessage());
        }
        return null;
    }

    public void markTokenUsed(String tokenValue) {
        String sql = "UPDATE tokens SET used = true WHERE token_value = ?";
        try (Connection conn = DataConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, tokenValue);
            stmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Erro ao marcar token como usado: " + e.getMessage());
        }
    }

    public int deleteExpiredTokens() {
        String sql = "DELETE FROM tokens WHERE expiration < ?";
        try (Connection conn = DataConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setTimestamp(1, Timestamp.valueOf(LocalDateTime.now()));
            return stmt.executeUpdate();
        } catch (SQLException e) {
            System.err.println("Erro ao deletar tokens expirados: " + e.getMessage());
        }
        return 0;
    }
    public boolean consumeToken(int customerId, String tokenValue) throws SQLException {
        String sql = """
            UPDATE tokens
            SET used = true
            WHERE customer_id = ?
              AND token_value = ?
              AND used = false
              AND expiration >= ?
            """;

        try (Connection conn = DataConnection.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, customerId);
            stmt.setString(2, tokenValue);
            stmt.setTimestamp(3, Timestamp.valueOf(LocalDateTime.now()));
            return stmt.executeUpdate() == 1;
        }
    }
}

package bikeshop.controller;

import bikeshop.dao.AppDAO;
import bikeshop.logic.security.SegurancaCripto;
import bikeshop.model.Customer;
import bikeshop.model.Token;
import bikeshop.servicos.EmailService;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.HttpResponseException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

public class AppController {
    private final AppDAO dao;
    private final SegurancaCripto cripto;
    private final EmailService emailService;
    private final String operatorKey = System.getenv("API_OPERATOR_KEY");
    private final Map<Integer, ArrayDeque<Instant>> attempts = new HashMap<>();

    public AppController(Javalin app, AppDAO dao, SegurancaCripto cripto, EmailService emailService) {
        this.dao = dao;
        this.cripto = cripto;
        this.emailService = emailService;

        app.exception(SQLException.class, (e, ctx) -> error(ctx, 500, "Falha ao acessar o banco de dados"));
        app.exception(HttpResponseException.class, (e, ctx) -> error(ctx, e.getStatus(), e.getMessage()));
        app.before(this::requireOperator);
        app.get("/health", ctx -> ctx.json(Map.of("status", "ok")));
        app.post("/customers/register", this::register);
        app.post("/customers/confirm", this::confirm);
        app.post("/customers/token/request", this::requestLoginToken);
        app.post("/customers/token/login", this::loginWithToken);
    }

    public static class RegistrationForm { public String nome, postcode, email, telefone, senha; }
    public static class ConfirmForm { public String email, token; }

    // API - autenticação do operador
    private void requireOperator(Context ctx) {
        if (operatorKey == null || operatorKey.isBlank()) {
            throw new HttpResponseException(503, "Configure API_OPERATOR_KEY no servidor.");
        }
        String authorization = ctx.header("Authorization");
        byte[] expected = ("Bearer " + operatorKey).getBytes(StandardCharsets.UTF_8);
        if (authorization == null || !MessageDigest.isEqual(expected, authorization.getBytes(StandardCharsets.UTF_8))) {
            throw new HttpResponseException(401, "Chave de operador ausente ou incorreta.");
        }
    }

    // CUSTOMER - cadastro via API
    private void register(Context ctx) throws SQLException {
        RegistrationForm f = ctx.bodyAsClass(RegistrationForm.class);
        if (f == null || f.email == null || !f.email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
                || f.email.getBytes(StandardCharsets.UTF_8).length > 254
                || f.nome == null || f.nome.isBlank() || f.nome.getBytes(StandardCharsets.UTF_8).length > 300
                || f.postcode == null || !f.postcode.matches("\\d{5}-?\\d{3}")
                || f.telefone == null || !f.telefone.matches("\\(?\\d{2}\\)?\\s?\\d{4,5}-?\\d{4}")
                || !validPassword(f.senha)) {
            error(ctx, 400, "Dados de cadastro inválidos");
            return;
        }
        Customer existing = dao.findCustomerByEmail(f.email);
        if (existing != null && (Boolean.TRUE.equals(existing.isEmailVerificado())
                || !cripto.verificar(f.senha, existing.getSenhaHash()))) {
            error(ctx, 409, "Já existe um cadastro com esse e-mail");
            return;
        }
        int id = existing == null
                ? dao.insertCustomer(new Customer(f.nome, f.postcode, f.email, f.telefone, cripto.hash(f.senha), false))
                : existing.getId();
        if (sendToken(ctx, id, existing == null ? f.email : existing.getEmail(), "cadastro", 15)) {
            ctx.status(existing == null ? 201 : 200).json(Map.of("message", "Token de confirmação enviado."));
        }
    }

    // CUSTOMER - confirmação do cadastro
    private void confirm(Context ctx) throws SQLException {
        ConfirmForm f = ctx.bodyAsClass(ConfirmForm.class);
        Customer customer = f == null ? null : findCustomer(f.email);
        if (customer == null || f.token == null || f.token.isBlank()) {
            error(ctx, 400, "E-mail ou token inválido");
            return;
        }
        if (allowTokenAttempt(ctx, customer.getId())) {
            if (!dao.confirmCustomerEmail(customer.getId(), tokenKey(customer.getId(), "cadastro", f.token))) {
                error(ctx, 400, "Token inválido, expirado ou cadastro já confirmado");
                return;
            }
            ctx.json(Map.of("message", "E-mail verificado com sucesso"));
        }
    }

    // TOKEN - envio do código de login
    private void requestLoginToken(Context ctx) {
        ConfirmForm f = ctx.bodyAsClass(ConfirmForm.class);
        Customer customer = f == null ? null : findCustomer(f.email);
        if (customer == null || !Boolean.TRUE.equals(customer.isEmailVerificado())) {
            error(ctx, 400, "Informe o e-mail de um cliente confirmado");
            return;
        }
        if (sendToken(ctx, customer.getId(), customer.getEmail(), "login", 5)) {
            ctx.json(Map.of("message", "Token de login enviado."));
        }
    }

    // CUSTOMER - login com o código recebido
    private void loginWithToken(Context ctx) throws SQLException {
        ConfirmForm f = ctx.bodyAsClass(ConfirmForm.class);
        Customer customer = f == null ? null : findCustomer(f.email);
        if (customer == null || !Boolean.TRUE.equals(customer.isEmailVerificado())
                || f.token == null || f.token.isBlank()) {
            error(ctx, 401, "E-mail ou token inválido");
            return;
        }
        if (allowTokenAttempt(ctx, customer.getId())) {
            if (!dao.consumeToken(customer.getId(), tokenKey(customer.getId(), "login", f.token))) {
                error(ctx, 401, "Token inválido ou expirado");
                return;
            }
            ctx.json(customerResponse(customer));
        }
    }

    private boolean sendToken(Context ctx, int id, String email, String purpose, int minutes) {
        Token code = new Token(minutes);
        Token stored = new Token(tokenKey(id, purpose, code.getTokenValue()), code.getExpiration(), false);
        if (!dao.insertToken(id, stored)) {
            error(ctx, 500, "Não foi possível gravar o token.");
            return false;
        }
        if (!emailService.sendTokenMail(email, code.getTokenValue(), minutes)) {
            error(ctx, 503, "Não foi possível enviar o token.");
            return false;
        }
        return true;
    }

    private String tokenKey(int id, String purpose, String code) {
        return purpose + ":" + id + ":" + code.strip();
    }

    private synchronized boolean allowTokenAttempt(Context ctx, int id) {
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(300);
        attempts.values().removeIf(history -> !history.getLast().isAfter(cutoff));
        ArrayDeque<Instant> history = attempts.computeIfAbsent(id, key -> new ArrayDeque<>());
        while (!history.isEmpty() && !history.getFirst().isAfter(cutoff)) {
            history.removeFirst();
        }
        if (history.size() >= 5) {
            error(ctx, 429, "Muitas tentativas. Aguarde alguns minutos.");
            return false;
        }
        history.addLast(now);
        return true;
    }

    private Customer findCustomer(String email) {
        return email == null || email.isBlank() ? null : dao.findCustomerByEmail(email.strip());
    }

    private boolean validPassword(String password) {
        return password != null && !password.isBlank() && password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    private Map<String, Object> customerResponse(Customer customer) {
        return Map.of("id", customer.getId(), "nome", customer.getNome());
    }

    private void error(Context ctx, int status, String message) {
        ctx.status(status).json(Map.of("error", message));
    }
}

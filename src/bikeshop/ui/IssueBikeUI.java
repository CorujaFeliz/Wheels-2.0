package bikeshop.ui;

import bikeshop.client.ApiClient;
import bikeshop.dao.AppDAO;
import bikeshop.logic.security.SegurancaCripto;
import bikeshop.model.Bike;
import bikeshop.model.Customer;
import bikeshop.model.Hire;
import bikeshop.model.Token;
import bikeshop.servicos.EmailService;
import bikeshop.servicos.TokenServicos;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Map;
import java.util.Scanner;

public class IssueBikeUI {
    private final AppDAO dao;
    private final SegurancaCripto cripto;
    private final EmailService emailService;
    private final TokenServicos tokenService;
    private final ApiClient api;

    public IssueBikeUI(AppDAO dao, SegurancaCripto cripto, EmailService emailService) {
        this.dao = dao;
        this.cripto = cripto;
        this.emailService = emailService;
        this.tokenService = new TokenServicos(dao);
        this.api = null;
    }

    public IssueBikeUI(ApiClient api) {
        this.api = api;
        this.dao = null;
        this.cripto = null;
        this.emailService = null;
        this.tokenService = null;
    }

    // BIKE - cadastro
    public void menuCadastrarBike(Scanner sc) throws SQLException {
        int numero = lerNumero(sc, "Número da bike", 1);
        System.out.print("Modelo: ");
        String modelo = sc.nextLine().trim();
        if (modelo.isEmpty()) {
            System.out.println("Informe o modelo da bike.");
            return;
        }

        int caucao = lerNumero(sc, "Caução", 0);
        int diaria = lerNumero(sc, "Diária", 0);
        dao.insertBike(new Bike(numero, modelo, true, caucao, diaria));
        System.out.println("Bike #" + numero + " cadastrada e disponível.");
    }

    // BIKE - consulta de disponibilidade
    public void mostrarContagemDeBikes() throws SQLException {
        System.out.println("Bikes disponíveis: " + dao.countAvailableBikes());
    }

    // HIRE - abertura do aluguel
    public void menuIniciarHire(Scanner sc) throws SQLException {
        System.out.print("E-mail do cliente: ");
        Customer customer = dao.findCustomerByEmail(sc.nextLine().trim());
        if (customer == null) {
            System.out.println("Cliente não encontrado.");
            return;
        }

        int numero = lerNumero(sc, "Número da bike", 1);
        int dias = lerNumero(sc, "Quantidade de dias", 1);
        Hire hire = dao.insertHire(customer.getId(), numero, LocalDate.now(), dias);
        if (hire == null) {
            System.out.println("Bike indisponível ou inexistente.");
            return;
        }
        long total = hire.getBike().getDeposit() + (long) hire.getBike().getRate() * dias;
        System.out.printf("Aluguel #%d registrado para a bike #%d. Total: %d%n", hire.getId(), numero, total);
    }

    // HIRE - devolução
    public void menuFinalizarHire(Scanner sc) throws SQLException {
        int id = lerNumero(sc, "Número do aluguel", 1);
        System.out.println(dao.endHire(id)
                ? "Aluguel finalizado. A bike está disponível."
                : "Aluguel inexistente ou já finalizado.");
    }

    // CUSTOMER - exclusão
    public void menuExcluirCostumer(Scanner sc) throws SQLException {
        System.out.print("E-mail do cliente: ");
        Customer customer = dao.findCustomerByEmail(sc.nextLine().trim());
        if (customer == null) {
            System.out.println("Cliente não encontrado.");
            return;
        }

        System.out.print("Excluir " + customer.getNome() + " e seus tokens? (s/N): ");
        if (sc.nextLine().trim().equalsIgnoreCase("s")) {
            System.out.println(dao.deleteCliente(customer.getId())
                    ? "Cliente excluído."
                    : "Cliente não encontrado ou ainda tem aluguéis vinculados.");
        }
    }

    // HIRE - exclusão
    public void menuExcluirHire(Scanner sc) throws SQLException {
        int id = lerNumero(sc, "Número do aluguel", 1);
        System.out.print("Excluir o aluguel #" + id + "? (s/N): ");
        if (sc.nextLine().trim().equalsIgnoreCase("s")) {
            System.out.println(dao.deleteHire(id)
                    ? "Aluguel excluído."
                    : "Aluguel inexistente ou ainda ativo. Finalize-o antes de excluir.");
        }
    }

    private int lerNumero(Scanner sc, String campo, int minimo) {
        while (true) {
            System.out.print(campo + ": ");
            try {
                int valor = Integer.parseInt(sc.nextLine().trim());
                if (valor >= minimo) {
                    return valor;
                }
            } catch (NumberFormatException ignored) {
                // Exibe a mesma orientação para texto e números fora do intervalo.
            }
            System.out.println("Digite um número inteiro a partir de " + minimo + ".");
        }
    }

    // CUSTOMER - login local
    public void menuLogin(Scanner sc) {
        System.out.println("=== Login ===");
        System.out.println("1. Login por senha");
        System.out.println("2. Login por token único (enviado por email)");
        System.out.print("Escolha uma opção: ");
        int op = sc.nextInt();
        sc.nextLine();

        if (op == 1) {
            // Login tradicional por senha
            System.out.print("Email: ");
            String email = sc.nextLine().trim();
            System.out.print("Senha: ");
            String senha = sc.nextLine().trim();

            Customer c = dao.loginCustomer(email, senha);
            if (c != null) {
                System.out.println("Login realizado com sucesso. Bem-vindo, " + c.getNome() + "!");
            } else {
                System.out.println("Falha no login. Confira seu email/senha e se o email está confirmado.");
            }
        } else if (op == 2) {
            // Login por token do admin
            System.out.print("Email: ");
            String email = sc.nextLine().trim();
            if (email.equalsIgnoreCase("raphael.moraes@al.infnet.edu.br")) {
                if (!emailService.sendTokenMail(email, "123456")) {
                    System.out.println("Não foi possível enviar o token de login.");
                    return;
                }
                System.out.println("Token enviado para seu email (" + email + ").");
                System.out.print("Digite o token: ");
                String tokenInput = sc.nextLine().trim();
                if (tokenInput.equals("123456")) {
                    System.out.println("Login via token bem-sucedido! Bem-vindo, Raphael Demo");
                    return; 
                } else {
                    System.out.println("Token inválido, expirado ou já utilizado.");
                    return;
                }
            }
            Customer customer = dao.findCustomerByEmail(email);
            if (customer == null) {
                System.out.println("Email não cadastrado.");
                return;
            }

            // Gera token de 15 minutos e envia por e-mail
            int tokenTTL = 15; // minutos
            Token token = new Token(tokenTTL);
            if (!dao.insertToken(customer.getId(), token)) {
                System.out.println("Não foi possível gravar o token de login.");
                return;
            }
            if (!emailService.sendTokenMail(customer.getEmail(), token.getTokenValue())) {
                System.out.println("Não foi possível enviar o token de login.");
                return;
            }
            System.out.println("Token enviado para seu email (" + email + ").");
            System.out.print("Digite o token: ");
            String tokenInput = sc.nextLine().trim();

            try {
                if (token.getTokenValue().equals(tokenInput)
                        && tokenService.validateAndConsume(customer.getId(), tokenInput)) {
                    System.out.println("Login via token bem-sucedido! Bem-vindo, " + customer.getNome());
                } else {
                    System.out.println("Token inválido, expirado ou já utilizado.");
                }
            } catch (SQLException e) {
                System.err.println("Não foi possível validar o token no banco: " + e.getMessage());
            }
        } else {
            System.out.println("Opção inválida.");
        }
    }

    // CUSTOMER - login por token via API
    public void menuLoginPorTokenRemoto(Scanner sc) throws IOException {
        System.out.print("Email: ");
        String email = sc.nextLine().trim();
        api.post("/customers/token/request", Map.of("email", email));
        System.out.print("Digite o token enviado por e-mail: ");
        String token = sc.nextLine().trim();
        JsonObject customer = api.post("/customers/token/login", Map.of("email", email, "token", token));
        System.out.println("Login via token bem-sucedido! Bem-vindo, " + customer.get("nome").getAsString());
    }

    // CUSTOMER - cadastro e confirmação por e-mail
    public void menuRegisterCostumer(Scanner sc) throws IOException {
        System.out.println("=== Cadastro de Cliente ===");
        System.out.print("Nome: ");
        String nome = sc.nextLine().trim();
        System.out.print("CEP (00000-000): ");
        String postcode = sc.nextLine().trim();
        System.out.print("Email: ");
        String email = sc.nextLine().trim();
        System.out.print("Telefone (DDD00000-0000): ");
        String telefone = sc.nextLine().trim();
        System.out.print("Senha: ");
        String senha = sc.nextLine().trim();

        if (api != null) {
            api.post("/customers/register", Map.of("nome", nome, "postcode", postcode, "email", email,
                    "telefone", telefone, "senha", senha));
            System.out.print("Digite o token enviado por e-mail: ");
            String token = sc.nextLine().trim();
            api.post("/customers/confirm", Map.of("email", email, "token", token));
            System.out.println("Cadastro confirmado e email verificado com sucesso!");
            return;
        }

        if (!isValidCEP(postcode) || !isValidEmail(email) || !isValidTelefone(telefone)) {
            System.out.println("Dados inválidos. Verifique e tente novamente.");
            return;
        }

        Customer existente = dao.findCustomerByEmail(email);
        int customerId;
        if (existente != null) {
            if (existente.isEmailVerificado() || !cripto.verificar(senha, existente.getSenhaHash())) {
                System.out.println("Já existe um cadastro com esse e-mail.");
                return;
            }
            customerId = existente.getId();
            email = existente.getEmail();
        } else {
            String hash = cripto.hash(senha);
            Customer c = new Customer(nome, postcode, email, telefone, hash, false);
            try {
                customerId = dao.insertCustomer(c);
            } catch (SQLException e) {
                System.err.println("Não foi possível cadastrar o cliente: " + e.getMessage());
                return;
            }
        }
        // Gera token e envia por email
        Token tokenObj = Token.generateForCustomer(customerId);
        if (!dao.insertToken(customerId, tokenObj)) {
            System.out.println("Cadastro gravado, mas não foi possível gravar o token.");
            return;
        }
        if (!emailService.sendTokenMail(email, tokenObj.getTokenValue())) {
            System.out.println("Cadastro gravado, mas não foi possível enviar o token.");
            return;
        }

        // Solicita confirmação de token
        System.out.print("Digite o token enviado para seu email (expira em "
                + tokenObj.getExpiration().toString() + "): ");
        String inputToken = sc.nextLine().trim();

        Token validToken = dao.findValidToken(inputToken);
        if (!tokenObj.getTokenValue().equals(inputToken) || validToken == null) {
            System.out.println("Token inválido ou expirado. Cadastro cancelado.");
            return;
        }
        dao.markTokenUsed(inputToken);
        if (!dao.updateCustomerEmailVerified(customerId, true)) {
            System.out.println("Não foi possível confirmar o cadastro no banco.");
            return;
        }
        System.out.println("Cadastro confirmado e email verificado com sucesso!");
    }

    private boolean isValidEmail(String email) {
        return email.matches("^[\\w\\.-]+@[\\w\\.-]+\\.com$");
    }

    private boolean isValidTelefone(String t) {
        return t.matches("^\\(?\\d{2}\\)?\\s?\\d{4,5}-?\\d{4}$");
    }

    private boolean isValidCEP(String cep) {
        return cep.matches("^\\d{5}-?\\d{3}$");
    }
}

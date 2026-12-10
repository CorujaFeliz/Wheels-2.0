package bikeshop;

import bikeshop.ui.IssueBikeUI;
import bikeshop.client.ApiClient;
import bikeshop.dao.AppDAO;
import bikeshop.logic.security.SegurancaCripto;
import bikeshop.servicos.EmailService;
import bikeshop.controller.AppController;
import com.google.gson.Gson;
import io.javalin.Javalin;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Scanner;

public class StartUp {
    public static void main(String[] args) {
        System.out.println("Escolha o modo de execução:");
        System.out.println("1. Interface CLI (console)");
        System.out.println("2. Servidor REST API");
        System.out.println("3. Interface CLI via API REST");
        System.out.print("Opção: ");
        Scanner sc = new Scanner(System.in);
        int modo = sc.nextInt();
        sc.nextLine();

        if (modo == 3) {
            try {
                ApiClient api = new ApiClient();
                api.get("/health");
                System.out.println("Conectado à API do Wheels.");
                runRemoteCli(sc, new IssueBikeUI(api));
            } catch (IOException | IllegalArgumentException e) {
                System.err.println(e.getMessage());
            }
            return;
        }

        SegurancaCripto cripto = new SegurancaCripto();
        AppDAO dao = new AppDAO(cripto);
        EmailService emailService = new EmailService();

        if (modo == 1) {
            runCli(sc, new IssueBikeUI(dao, cripto, emailService));
        } else if (modo == 2) {
            runApi(dao, cripto, emailService);
        } else {
            System.out.println("Opção inválida. Encerrando.");
        }
    }

    private static void runCli(Scanner sc, IssueBikeUI ui) {
        int opcao;
        while (true) {
            System.out.println("=== BEM VINDO A BIKESEC ===\n O QUE VOCÊ GOSTARIA DE FAZER HOJE?");
            System.out.println("1. Cadastrar nova bike");
            System.out.println("2. Mostrar quantidade de bikes disponíveis");
            System.out.println("3. Login (cliente já cadastrado)");
            System.out.println("4. Cadastrar novo cliente");
            System.out.println("5. Iniciar aluguel");
            System.out.println("6. Finalizar aluguel");
            System.out.println("7. Excluir cliente");
            System.out.println("8. Excluir aluguel finalizado");
            System.out.println("0. Sair");
            System.out.print("Escolha uma opção: ");
            opcao = sc.nextInt();
            sc.nextLine();

            try {
                switch (opcao) {
                    case 1 -> ui.menuCadastrarBike(sc);
                    case 2 -> ui.mostrarContagemDeBikes();
                    case 3 -> ui.menuLogin(sc);
                    case 4 -> ui.menuRegisterCostumer(sc);
                    case 5 -> ui.menuIniciarHire(sc);
                    case 6 -> ui.menuFinalizarHire(sc);
                    case 7 -> ui.menuExcluirCostumer(sc);
                    case 8 -> ui.menuExcluirHire(sc);
                    case 0 -> {
                        System.out.println("Saindo...");
                        sc.close();
                        return;
                    }
                    default -> System.out.println("Opção inválida.");
                }
            } catch (SQLException | IOException e) {
                System.err.println("Não foi possível concluir a operação: " + e.getMessage());
            }
            System.out.println();
        }
    }

    private static void runRemoteCli(Scanner sc, IssueBikeUI ui) {
        while (true) {
            System.out.println("=== BEM VINDO A BIKESEC ===\n === CLIENTES VIA API ===");
            System.out.println("3. Login por token");
            System.out.println("4. Cadastrar cliente");
            System.out.println("0. Sair");
            System.out.print("Escolha uma opção: ");
            if (!sc.hasNextLine()) {
                return;
            }
            try {
                switch (sc.nextLine().strip()) {
                    case "3" -> ui.menuLoginPorTokenRemoto(sc);
                    case "4" -> ui.menuRegisterCostumer(sc);
                    case "0" -> { return; }
                    default -> System.out.println("Opção inválida.");
                }
            } catch (IOException e) {
                System.err.println(e.getMessage());
            }
        }
    }

    private static void runApi(AppDAO dao, SegurancaCripto cripto, EmailService emailService) {
        Javalin app = Javalin.create(cfg -> {
            cfg.jsonMapper(new bikeshop.config.GsonMapper(new Gson()));
        });

        new AppController(app, dao, cripto, emailService);
        app.start("127.0.0.1", 7000);
        System.out.println("API REST disponível em http://127.0.0.1:7000/");
        System.out.println("Pressione CTRL+C para encerrar.");
    }
}

# Wheels 2.0

O Wheels é um projeto acadêmico de locação de bicicletas em Java. Pelo terminal, a loja cadastra clientes e bicicletas, acompanha a disponibilidade da frota e registra aluguéis e devoluções.
O mesmo programa também funciona como cliente de uma API REST para cadastrar clientes e fazer login por código enviado por e-mail.
O sistema conta com criptografia de dados de clientes. o escopo inicial do projeto era apenas abranger essa parte de criptografia.

## Modos de execução

| Opção inicial | Onde executar | O que faz |
|---|---|---|
| **1 — CLI local** | Computador com acesso ao MySQL | Cadastra clientes e bicicletas, conta as bikes disponíveis, permite login por senha ou token, inicia e encerra aluguéis 
oferece exclusão de cliente ou de aluguel encerrado. |
| **2 — Servidor REST** | Computador de casa | Inicia o Javalin em `127.0.0.1:7000`. O servidor acessa o MySQL e envia os e-mails de confirmação e login. |
| **3 — CLI via API REST** | Computador da faculdade ou segunda execução em casa | Conecta-se à API e abre o menu remoto. Nesse menu, **4** cadastra e confirma um cliente, 
**3** faz login por token e **0** encerra o cliente. |

## Como executar

1. Use **JDK 23**, versão definida no [pom.xml](pom.xml). No IntelliJ IDEA, abra a pasta do projeto, importe o Maven e selecione o JDK 23 como SDK.
2. Para os modos **1 e 2**, inicie o MySQL com a base `bikeshop` preparada. O projeto espera as tabelas `customer`, `bike`, `hire` e `tokens`. Em uma máquina nova, restaure a base do projeto.
3.  O [script de atualização](sql/bike-hire.sql) acrescenta apenas `bike.modelo` e `hire.end_date` a uma base existente. Confira as colunas antes de aplicá-lo.
4. O repositório não inclui um script completo de criação da base.
5. Configure as variáveis da tabela abaixo no ambiente que iniciará o Java. No IntelliJ, use **Run → Edit Configurations → Environment variables** na configuração de `bikeshop.StartUp`.
6. Execute o método `main` de [StartUp.java](src/bikeshop/StartUp.java) e escolha o modo. Se o Maven estiver no PATH, também é possível iniciar pelo terminal, na pasta do `pom.xml`:

   ```powershell
   mvn compile exec:java
   ```

Se o PowerShell informar que `mvn` não foi reconhecido, use a execução pelo IntelliJ descrita acima.

### Variáveis de ambiente

| Variável | Usada em | Valor esperado |
|---|---|---|
| `DB_URL` | 1 e 2 | URL JDBC do MySQL. O padrão aponta para `localhost:3306/bikeshop`. |
| `DB_USER`, `DB_PASSWORD` | 1 e 2 | Usuário e senha da base. O usuário padrão é `root`. |
| `AES_SECRET_KEY` | 1 e 2 | Chave dos dados pessoais. Para uma base existente, use a chave original. O código exige pelo menos 32 caracteres e usa os primeiros 32 bytes em UTF-8. |
| `SMTP_USER`, `SMTP_PASSWORD` | Envio de e-mail nos modos 1 e 2 | Endereço Gmail remetente e senha de aplicativo da conta. O serviço usa `smtp.gmail.com`, porta 587, com STARTTLS. |
| `API_OPERATOR_KEY` | 2 e 3 | Segredo escolhido pelo operador. Configure o mesmo valor no servidor e no cliente. |
| `API_BASE_URL` | 3 | Endereço base da API, sem rota no final. Para teste local, o padrão é `http://127.0.0.1:7000`. Na faculdade, use a URL HTTPS do túnel. |
| `CF_ACCESS_CLIENT_ID`, `CF_ACCESS_CLIENT_SECRET` | 3, com Cloudflare Access | Par opcional para um ambiente com autenticação de serviço do Cloudflare Access. 
No túnel temporário da demonstração, deixe ambos sem configurar.

## Demonstração de casa para a faculdade

1. **Em casa**, com o banco ativo, execute o projeto e escolha **2**. Aguarde a mensagem de que a API está disponível na porta 7000.
2. Em outro terminal do mesmo computador, inicie o túnel:

   ```powershell
   cloudflared tunnel --url http://127.0.0.1:7000
   ```

3. Copie a URL HTTPS exibida para `API_BASE_URL` do cliente. Mantenha o computador de casa ligado e sem suspensão, com MySQL, Javalin e túnel ativos. Um novo túnel temporário gera outro endereço.
4. **Na faculdade**, execute o projeto e escolha **3**. A mensagem **“Conectado à API do Wheels.”** confirma que a chamada autenticada a `/health` funcionou.
5. Para testar o fluxo completo, escolha **4**, cadastre um e-mail ao qual tenha acesso e digite o primeiro código recebido. Depois escolha **3** no menu remoto e entre com o novo código de login. É possível ensaiar em casa abrindo uma segunda execução de `StartUp` como cliente e usando a mesma URL pública.

## API REST

O cliente envia JSON e o cabeçalho `Authorization: Bearer <API_OPERATOR_KEY>` em todas as rotas, inclusive na verificação de disponibilidade.

| Método e rota | Campos enviados | Resultado |
|---|---|---|
| `GET /health` | — | Responde com `{"status":"ok"}`. Verifica a comunicação com a API. |
| `POST /customers/register` | `nome`, `postcode`, `email`, `telefone`, `senha` | Grava o cadastro pendente e envia o código de confirmação, válido por 15 minutos. |
| `POST /customers/confirm` | `email`, `token` | Consome o código de cadastro e marca o e-mail como verificado. |
| `POST /customers/token/request` | `email` | Envia ao cliente confirmado um código de login válido por 5 minutos. |
| `POST /customers/token/login` | `email`, `token` | Consome o código e retorna o ID e o nome. O fluxo termina sem emitir uma sessão. |

A aplicação usa **BCrypt** para as senhas e **AES-256-CBC** com IV aleatório de 16 bytes para nome, CEP, e-mail e telefone. Na API, o código de oito dígitos fica registrado junto da finalidade e do ID do cliente. O consumo verifica validade e uso anterior no MySQL. O servidor limita a cinco verificações por cliente em cinco minutos.

## Organização do código

| Pasta | Responsabilidade |
|---|---|
| [ui](src/bikeshop/ui) e [client](src/bikeshop/client) | A `IssueBikeUI` lê e escreve no terminal. No modo remoto, o `ApiClient` envia as requisições HTTP. |
| [controller](src/bikeshop/controller) e [config](src/bikeshop/config) | O `AppController` registra as rotas e valida cada operação. O `GsonMapper` integra JSON ao Javalin. |
| [model](src/bikeshop/model) | Modelos `Customer`, `Bike`, `Hire` e `Token`. Cada aluguel referencia uma bicicleta e um cliente. |
| [dao](src/bikeshop/dao) e [db](src/bikeshop/db) | O `AppDAO` executa as operações SQL. A `DataConnection` abre as conexões JDBC. |
| [servicos](src/bikeshop/servicos) e [logic](src/bikeshop/logic) | Envio de e-mail, validação de token local, criptografia e código de cálculo e recibo. |

**Escopo da versão apresentada.** A consulta do menu local mostra a quantidade de bicicletas disponíveis. A abertura de aluguel exibe o total de caução mais diária multiplicada pelos dias. O recibo tem implementação isolada em `Payment`; a consulta de histórico e os fluxos CSV permanecem na especificação. O CLI local inclui atalhos de demonstração e não aplica controle de papéis ao menu.

Para acompanhar a implementação durante a apresentação, consulte o [índice dos diagramas PlantUML](diagramas/README.md), a [arquitetura de classes](diagramas/classes-geral.puml) e a [sequência do login remoto](diagramas/sequencia/uc04-token-remoto.puml).

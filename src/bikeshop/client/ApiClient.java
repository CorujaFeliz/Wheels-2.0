package bikeshop.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

public final class ApiClient {
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final Gson gson = new Gson();
    private final URI base;
    private final String operatorKey;
    private final String accessId;
    private final String accessSecret;

    public ApiClient() {
        this(System.getenv().getOrDefault("API_BASE_URL", "http://127.0.0.1:7000"),
                System.getenv("API_OPERATOR_KEY"),
                System.getenv("CF_ACCESS_CLIENT_ID"), System.getenv("CF_ACCESS_CLIENT_SECRET"));
    }

    ApiClient(String baseUrl, String operatorKey, String accessId, String accessSecret) {
        base = URI.create(baseUrl.strip().replaceFirst("/+$", ""));
        String host = base.getHost();
        boolean loopback = "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host);
        if (host == null || base.getUserInfo() != null || base.getFragment() != null
                || base.getQuery() != null || !base.getPath().isEmpty()
                || !("https".equalsIgnoreCase(base.getScheme())
                    || (loopback && "http".equalsIgnoreCase(base.getScheme())))) {
            throw new IllegalArgumentException("API_BASE_URL deve ser uma origem HTTPS ou HTTP local.");
        }
        if (operatorKey == null || operatorKey.isBlank()) {
            throw new IllegalArgumentException("Configure API_OPERATOR_KEY no cliente.");
        }
        boolean hasAccessId = accessId != null && !accessId.isBlank();
        boolean hasAccessSecret = accessSecret != null && !accessSecret.isBlank();
        if (!loopback && hasAccessId != hasAccessSecret) {
            throw new IllegalArgumentException("Configure as duas credenciais do Cloudflare Access.");
        }
        this.operatorKey = operatorKey;
        this.accessId = !loopback && hasAccessId ? accessId.strip() : null;
        this.accessSecret = !loopback && hasAccessSecret ? accessSecret.strip() : null;
    }

    public JsonObject get(String path) throws IOException {
        return request("GET", path, null);
    }

    public JsonObject post(String path, Map<String, ?> body) throws IOException {
        return request("POST", path, body);
    }

    private JsonObject request(String method, String path, Map<String, ?> body) throws IOException {
        if (!path.startsWith("/") || path.startsWith("//")) {
            throw new IllegalArgumentException("Informe uma rota absoluta da API.");
        }
        HttpRequest.Builder request = HttpRequest.newBuilder(base.resolve(path))
                .timeout(Duration.ofSeconds(25))
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + operatorKey);
        if (accessId != null) {
            request.header("CF-Access-Client-Id", accessId);
            request.header("CF-Access-Client-Secret", accessSecret);
        }
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json");
            request.method(method, HttpRequest.BodyPublishers.ofString(gson.toJson(body)));
        }

        HttpResponse<String> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Requisição interrompida.", e);
        } catch (IOException e) {
            throw new IOException("Não foi possível conectar à API em " + base + ".", e);
        }

        int status = response.statusCode();
        JsonObject json = readJson(response.body());
        if (status >= 200 && status < 300 && json != null) {
            return json;
        }
        if (json != null && json.has("error") && json.get("error").isJsonPrimitive()) {
            throw new IOException(json.get("error").getAsString() + " (HTTP " + status + ")");
        }
        if (status == 401 || status == 403 || (status >= 300 && status < 400)) {
            throw new IOException("Acesso à API recusado. Verifique a configuração do Cloudflare Access.");
        }
        throw new IOException("A API retornou uma resposta inesperada (HTTP " + status + ").");
    }

    private JsonObject readJson(String body) {
        try {
            return gson.fromJson(body, JsonObject.class);
        } catch (JsonParseException e) {
            return null;
        }
    }
}

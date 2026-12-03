package com.oms.bdd;

import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Thin HTTP client against the running application; never throws on 4xx/5xx. The server port is resolved lazily
 * because {@code local.server.port} is only known once the embedded server has started.
 */
public class ApiClient {

    private final Environment env;
    private final JsonMapper json = JsonMapper.builder().build();
    private RestClient http;

    public ApiClient(Environment env) {
        this.env = env;
    }

    private RestClient http() {
        if (http == null) {
            http = RestClient.builder()
                    .baseUrl("http://localhost:" + env.getRequiredProperty("local.server.port"))
                    .build();
        }
        return http;
    }

    public ApiResponse get(String path) {
        return call(HttpMethod.GET, path, null);
    }

    public ApiResponse post(String path, Object body) {
        return call(HttpMethod.POST, path, body);
    }

    public ApiResponse put(String path, Object body) {
        return call(HttpMethod.PUT, path, body);
    }

    public ApiResponse patch(String path, Object body) {
        return call(HttpMethod.PATCH, path, body);
    }

    public ApiResponse delete(String path) {
        return call(HttpMethod.DELETE, path, null);
    }

    private ApiResponse call(HttpMethod method, String path, Object body) {
        RestClient.RequestBodySpec spec = http().method(method).uri(path)
                .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON);
        if (body != null) {
            spec = spec.contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(body));
        }
        return spec.exchange((req, res) -> {
            byte[] bytes = res.getBody().readAllBytes();
            JsonNode node = bytes.length == 0 ? null : json.readTree(bytes);
            MediaType ct = res.getHeaders().getContentType();
            return new ApiResponse(res.getStatusCode().value(), node, res.getHeaders().getFirst("Location"),
                    ct == null ? null : ct.toString());
        });
    }
}

package com.fantasygoalfather.ingestao;

import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriBuilder;

/** Transporte real da API-Football, com a chave no header {@code x-apisports-key}. */
@Component
class RestClientApiFootballHttp implements ApiFootballHttp {

    private final RestClient rest;
    private final ApiFootballProperties props;

    RestClientApiFootballHttp(RestClient.Builder builder, ApiFootballProperties props) {
        this.props = props;
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
        fabrica.setReadTimeout(Duration.ofSeconds(30));
        this.rest = builder.baseUrl(props.urlBase()).requestFactory(fabrica).build();
    }

    @Override
    public Resposta get(String endpoint, Map<String, String> parametros) {
        if (!props.temChave()) {
            throw new ApiFootballException("API_FOOTBALL_KEY não configurada: só o cache pode ser usado");
        }
        try {
            return rest.get()
                    .uri(b -> montar(b, endpoint, parametros))
                    .header("x-apisports-key", props.chave())
                    .exchange((req, resp) -> new Resposta(
                            resp.getStatusCode().value(),
                            StreamUtils.copyToString(resp.getBody(), StandardCharsets.UTF_8),
                            inteiro(resp.getHeaders().getFirst("x-ratelimit-requests-remaining"))));
        } catch (RestClientException e) {
            throw new ApiFootballException("Falha ao chamar a API-Football em /" + endpoint, e);
        }
    }

    private static URI montar(UriBuilder b, String endpoint, Map<String, String> parametros) {
        b.path("/" + endpoint);
        parametros.forEach(b::queryParam);
        return b.build();
    }

    private static Integer inteiro(String valor) {
        if (valor == null) {
            return null;
        }
        try {
            return Integer.valueOf(valor.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}

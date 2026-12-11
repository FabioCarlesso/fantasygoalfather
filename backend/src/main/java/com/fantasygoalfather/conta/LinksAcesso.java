package com.fantasygoalfather.conta;

import com.fantasygoalfather.conta.ContaDtos.LinkDto;
import com.fantasygoalfather.conta.LoginLocalService.LinkAcesso;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Monta as URLs do front usadas em links: o de ativação, na tela {@code /ativar}, e o convite da liga (#24).
 * <p>
 * Usa {@code app.url-publica} (env {@code APP_URL_PUBLICA}) se definida; senão, a origem da requisição,
 * que com o proxy do front e {@code server.forward-headers-strategy} já é o domínio do front.
 */
@Component
public class LinksAcesso {

    private final String urlPublica;

    LinksAcesso(@Value("${app.url-publica:}") String urlPublica) {
        this.urlPublica = urlPublica;
    }

    LinkDto de(LinkAcesso link) {
        String url = UriComponentsBuilder.fromUriString(urlDoFront("/ativar"))
                .queryParam("token", link.token())
                .toUriString();
        return new LinkDto(url, link.expiraEm());
    }

    /** URL absoluta de um caminho do front. */
    public String urlDoFront(String caminho) {
        String base = StringUtils.hasText(urlPublica)
                ? urlPublica.strip()
                : ServletUriComponentsBuilder.fromCurrentContextPath().replacePath(null).replaceQuery(null).toUriString();
        return UriComponentsBuilder.fromUriString(base).replacePath(caminho).replaceQuery(null).toUriString();
    }
}

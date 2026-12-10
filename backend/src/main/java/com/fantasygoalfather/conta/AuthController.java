package com.fantasygoalfather.conta;

import com.fantasygoalfather.config.SessaoLogin;
import com.fantasygoalfather.conta.ContaDtos.AtivarRequest;
import com.fantasygoalfather.conta.ContaDtos.LinkInfo;
import com.fantasygoalfather.conta.ContaDtos.LoginRequest;
import com.fantasygoalfather.conta.ContaDtos.OpcoesLogin;
import com.fantasygoalfather.conta.LoginLocalService.ResultadoLogin;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Rotas públicas de login com usuário e senha e de ativação por link. */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticação")
public class AuthController {

    static final String MENSAGEM_LINK_INVALIDO = "Este link não vale mais. Peça um novo ao administrador da liga.";

    private final LoginLocalService loginLocal;
    private final SessaoLogin sessao;
    private final boolean googleHabilitado;

    public AuthController(
            LoginLocalService loginLocal, SessaoLogin sessao, ObjectProvider<ClientRegistrationRepository> google) {
        this.loginLocal = loginLocal;
        this.sessao = sessao;
        this.googleHabilitado = google.getIfAvailable() != null;
    }

    @GetMapping("/opcoes")
    @Operation(summary = "Formas de login disponíveis (o Google só aparece se configurado)")
    public OpcoesLogin opcoes() {
        return new OpcoesLogin(googleHabilitado);
    }

    @PostMapping("/login")
    @Operation(summary = "Entra com usuário (ou e-mail) e senha; 401 se inválidos, 429 se bloqueado")
    public UsuarioDto login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest http, HttpServletResponse resposta) {
        ResultadoLogin resultado = loginLocal.autenticar(request.usuario(), request.senha());
        return switch (resultado.status()) {
            case OK -> {
                sessao.iniciar(resultado.usuario(), http, resposta);
                yield UsuarioDto.de(resultado.usuario());
            }
            case BLOQUEADO -> throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Muitas tentativas com senha errada. Tente de novo em "
                            + LoginLocalService.TEMPO_BLOQUEIO.toMinutes() + " minutos.");
            case INVALIDO -> throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuário ou senha inválidos.");
        };
    }

    @GetMapping("/ativacao")
    @Operation(summary = "Dono de um link de ativação válido (404 se o link não vale mais)")
    public LinkInfo consultarLink(@RequestParam String token) {
        return loginLocal.consultarLink(token)
                .map(LinkInfo::de)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, MENSAGEM_LINK_INVALIDO));
    }

    @PostMapping("/ativar")
    @Operation(summary = "Define a senha pelo link de uso único e já entra")
    public UsuarioDto ativar(
            @Valid @RequestBody AtivarRequest request, HttpServletRequest http, HttpServletResponse resposta) {
        Usuario usuario = loginLocal.ativar(request.token(), request.senha())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, MENSAGEM_LINK_INVALIDO));
        sessao.iniciar(usuario, http, resposta);
        return UsuarioDto.de(usuario);
    }
}

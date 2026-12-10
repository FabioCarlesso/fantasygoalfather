package com.fantasygoalfather.conta;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

/** Requisições e respostas de login, ativação e gestão de usuários. */
public final class ContaDtos {

    private ContaDtos() {}

    /** Formas de login disponíveis, para a tela de login. */
    public record OpcoesLogin(boolean google) {}

    /** {@code usuario} aceita o nome de usuário ou o e-mail. */
    public record LoginRequest(@NotBlank @Size(max = 320) String usuario, @NotBlank @Size(max = 200) String senha) {}

    /** Dono do link de ativação, para a tela de definir a senha. */
    public record LinkInfo(String nome, String login, String email, boolean temSenha) {

        static LinkInfo de(Usuario u) {
            return new LinkInfo(u.getNome(), u.getLogin(), u.getEmail(), u.temSenha());
        }
    }

    public record AtivarRequest(@NotBlank @Size(max = 100) String token, @NotBlank @Size(max = 200) String senha) {}

    /** {@code senhaAtual} é obrigatória para quem já tem senha. */
    public record TrocarSenhaRequest(@Size(max = 200) String senhaAtual, @NotBlank @Size(max = 200) String novaSenha) {}

    public record UsuarioRequest(
            @NotBlank @Size(max = 200) String nome,
            @Size(max = 40) String login,
            @Email @Size(max = 320) String email,
            @NotNull Papel papel) {

        GestaoUsuariosService.DadosUsuario dados() {
            return new GestaoUsuariosService.DadosUsuario(nome, login, email, papel);
        }
    }

    /** Participante como o painel do ADMIN enxerga. */
    public record UsuarioAdminDto(
            Long id,
            String nome,
            String login,
            String email,
            String foto,
            Papel papel,
            Usuario.Situacao situacao,
            boolean temSenha,
            OffsetDateTime ultimoAcesso,
            OffsetDateTime criadoEm) {

        static UsuarioAdminDto de(Usuario u) {
            return new UsuarioAdminDto(
                    u.getId(),
                    u.getNome(),
                    u.getLogin(),
                    u.getEmail(),
                    u.getFoto(),
                    u.getPapel(),
                    u.situacao(),
                    u.temSenha(),
                    u.getUltimoAcesso(),
                    u.getCriadoEm());
        }
    }

    /** Link para o participante definir a senha (só existe nesta resposta). */
    public record LinkDto(String url, OffsetDateTime expiraEm) {}

    public record UsuarioComLinkDto(UsuarioAdminDto usuario, LinkDto link) {}
}

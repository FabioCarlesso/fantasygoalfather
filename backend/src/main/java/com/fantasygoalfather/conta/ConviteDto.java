package com.fantasygoalfather.conta;

import java.time.OffsetDateTime;

/** Convite como o painel administrativo enxerga. */
public record ConviteDto(Long id, String email, String criadoPor, OffsetDateTime criadoEm) {

    static ConviteDto de(Convite c) {
        return new ConviteDto(
                c.getId(),
                c.getEmail(),
                c.getCriadoPor() == null ? null : c.getCriadoPor().getNome(),
                c.getCriadoEm());
    }
}

package com.fantasygoalfather.admin;

import com.fantasygoalfather.admin.Auditoria.RegistroDto;
import com.fantasygoalfather.admin.Auditoria.Resultado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Consulta do log de auditoria (protegido por {@code /api/admin/**} no SecurityConfig). */
@RestController
@RequestMapping("/api/admin/auditoria")
@Tag(name = "Admin · Auditoria", description = "Quem fez o quê, quando e com que resultado")
class AuditoriaController {

    private final Auditoria auditoria;

    AuditoriaController(Auditoria auditoria) {
        this.auditoria = auditoria;
    }

    @GetMapping
    @Operation(summary = "Ações administrativas, da mais nova para a mais antiga (paginado; o sort é ignorado)")
    Page<RegistroDto> listar(@Parameter(description = "SUCESSO, FALHA ou NEGADO")
            @RequestParam(required = false) Resultado resultado,
            @ParameterObject @PageableDefault(size = 20) Pageable pageable) {
        return auditoria.listar(resultado, pageable);
    }
}

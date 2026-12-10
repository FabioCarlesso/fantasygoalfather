package com.fantasygoalfather.ingestao.cartola;

import com.fantasygoalfather.ingestao.cartola.CartolaDtos.AtletaCartolaDto;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.ClubeVinculoDto;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.RelatorioVinculo;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.ResultadoImportacao;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.ResultadoVinculoAutomatico;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.VincularAtletaRequest;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.VincularClubeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Importação do arquivo do Cartola 2026 e vínculo com o catálogo (ADMIN, via {@code /api/admin/**}). */
@RestController
@RequestMapping("/api/admin/cartola-2026")
@Tag(name = "Cartola 2026 (admin)", description = "Importação do arquivo do Cartola 2026 e vínculo dos atletas")
public class ImportacaoCartolaController {

    private final ImportacaoCartolaService servico;

    public ImportacaoCartolaController(ImportacaoCartolaService servico) {
        this.servico = servico;
    }

    @PostMapping("/importacao")
    @Operation(summary = "Importa os CSVs do diretório do servidor (APP_CARTOLA_CSV_DIR) e roda o vínculo automático",
            description = "Idempotente: atualiza pelo atleta_id do Cartola e preserva os vínculos já feitos.")
    public ResultadoImportacao importarDoDiretorio() {
        return servico.importarDoDiretorio();
    }

    @PostMapping(path = "/importacao", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Importa os CSVs enviados (clubes.csv e atletas_fim_temporada.csv) e roda o vínculo automático",
            description = "Para ambientes sem o arquivo em disco (ex.: produção). Mesmo efeito do POST sem arquivos.")
    public ResultadoImportacao importarEnviados(@RequestPart("clubes") MultipartFile clubes,
            @RequestPart("atletas") MultipartFile atletas) throws IOException {
        try (Reader clubesCsv = new InputStreamReader(clubes.getInputStream(), StandardCharsets.UTF_8);
                Reader atletasCsv = new InputStreamReader(atletas.getInputStream(), StandardCharsets.UTF_8)) {
            return servico.importar(clubesCsv, atletasCsv);
        }
    }

    @PostMapping("/vinculos/automatico")
    @Operation(summary = "Roda o vínculo automático de novo, sem reler os CSVs (ex.: depois de sincronizar os elencos)")
    public ResultadoVinculoAutomatico vincularAutomaticamente() {
        return servico.vincularAutomaticamente();
    }

    @GetMapping("/vinculos")
    @Operation(summary = "Relatório do vínculo: números, clubes, atletas do Cartola pendentes e atletas do catálogo sem vínculo")
    public RelatorioVinculo relatorio() {
        return servico.relatorio();
    }

    @PutMapping("/atletas/{cartolaId}/vinculo")
    @Operation(summary = "Vincula manualmente um atleta do Cartola a um atleta do catálogo",
            description = "A posição do atleta do catálogo passa a ser a do Cartola. 409 se o atleta do catálogo "
                    + "já estiver vinculado a outro atleta do Cartola.")
    public AtletaCartolaDto vincularAtleta(@PathVariable Long cartolaId, @Valid @RequestBody VincularAtletaRequest req) {
        return servico.vincularAtleta(cartolaId, req.atletaId());
    }

    @DeleteMapping("/atletas/{cartolaId}/vinculo")
    @Operation(summary = "Desfaz o vínculo de um atleta do Cartola")
    public AtletaCartolaDto desvincularAtleta(@PathVariable Long cartolaId) {
        return servico.desvincularAtleta(cartolaId);
    }

    @PutMapping("/clubes/{clubeCartolaId}/vinculo")
    @Operation(summary = "Vincula manualmente um clube do Cartola a um clube do catálogo",
            description = "Depois, rode o vínculo automático para casar os atletas do clube.")
    public ClubeVinculoDto vincularClube(@PathVariable Long clubeCartolaId,
            @Valid @RequestBody VincularClubeRequest req) {
        return servico.vincularClube(clubeCartolaId, req.clubeId());
    }
}

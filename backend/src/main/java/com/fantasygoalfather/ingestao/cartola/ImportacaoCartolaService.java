package com.fantasygoalfather.ingestao.cartola;

import com.fantasygoalfather.catalogo.Atleta;
import com.fantasygoalfather.catalogo.AtletaRepository;
import com.fantasygoalfather.catalogo.Clube;
import com.fantasygoalfather.catalogo.ClubeRepository;
import com.fantasygoalfather.catalogo.MapeamentoExterno;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Entidade;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Provedor;
import com.fantasygoalfather.catalogo.MapeamentoExternoRepository;
import com.fantasygoalfather.catalogo.Posicao;
import com.fantasygoalfather.catalogo.PosicaoRepository;
import com.fantasygoalfather.ingestao.cartola.AtletaCartola2026.TipoVinculo;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.AtletaCartolaDto;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.AtletaSemVinculoDto;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.ClubeVinculoDto;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.MotivoPendencia;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.PendenteCartolaDto;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.RelatorioVinculo;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.ResultadoImportacao;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.ResultadoVinculoAutomatico;
import com.fantasygoalfather.ingestao.cartola.CartolaDtos.ResumoVinculo;
import com.fantasygoalfather.ingestao.cartola.LeitorCsv.Linha;
import com.fantasygoalfather.ingestao.cartola.LeitorCsv.Tabela;
import com.fantasygoalfather.shared.RecursoNaoEncontradoException;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Importa o arquivo do Cartola 2026 ({@code clubes.csv} e {@code atletas_fim_temporada.csv}) para a tabela
 * {@code atleta_cartola_2026} e vincula cada atleta do Cartola a um atleta do catálogo.
 * <p>
 * A importação é idempotente: atualiza as linhas pelo {@code atleta_id} do Cartola e preserva os vínculos já
 * feitos. O vínculo automático casa primeiro o clube (nome por extenso ou sigla) e depois, dentro do clube,
 * o atleta pelo apelido ou nome normalizados (minúsculas, sem acentos). Ao vincular, a posição do atleta do
 * catálogo passa a ser a do Cartola (a API-Football não distingue LAT de ZAG) e o vínculo é gravado em
 * {@code mapeamento_externo} (provedor CARTOLA).
 */
@Service
@Transactional(readOnly = true)
public class ImportacaoCartolaService {

    static final String ARQUIVO_CLUBES = "clubes.csv";
    static final String ARQUIVO_ATLETAS = "atletas_fim_temporada.csv";
    private static final String PREFIXO_SCOUT = "total_";

    private static final Logger log = LoggerFactory.getLogger(ImportacaoCartolaService.class);

    private final AtletaCartola2026Repository arquivo;
    private final CatalogoCartolaConsultas catalogo;
    private final MapeamentoCartolaConsultas mapeamentosEmLote;
    private final MapeamentoExternoRepository mapeamentos;
    private final ClubeRepository clubes;
    private final AtletaRepository atletas;
    private final PosicaoRepository posicoes;
    private final Path diretorioCsv;

    public ImportacaoCartolaService(AtletaCartola2026Repository arquivo, CatalogoCartolaConsultas catalogo,
            MapeamentoCartolaConsultas mapeamentosEmLote, MapeamentoExternoRepository mapeamentos,
            ClubeRepository clubes, AtletaRepository atletas, PosicaoRepository posicoes,
            @Value("${app.cartola.csv-dir}") String diretorioCsv) {
        this.arquivo = arquivo;
        this.catalogo = catalogo;
        this.mapeamentosEmLote = mapeamentosEmLote;
        this.mapeamentos = mapeamentos;
        this.clubes = clubes;
        this.atletas = atletas;
        this.posicoes = posicoes;
        this.diretorioCsv = Path.of(diretorioCsv);
    }

    // ------------------------------------------------------------------------------------------------
    // Importação
    // ------------------------------------------------------------------------------------------------

    /** Importa os CSVs do diretório configurado em {@code app.cartola.csv-dir}. */
    @Transactional
    public ResultadoImportacao importarDoDiretorio() {
        Path clubesCsv = diretorioCsv.resolve(ARQUIVO_CLUBES);
        Path atletasCsv = diretorioCsv.resolve(ARQUIVO_ATLETAS);
        for (Path csv : List.of(clubesCsv, atletasCsv)) {
            if (!Files.isRegularFile(csv)) {
                throw new ArquivoCartolaInvalidoException("Arquivo não encontrado: " + csv.toAbsolutePath().normalize()
                        + " (configure APP_CARTOLA_CSV_DIR)");
            }
        }
        try (Reader clubesLeitor = Files.newBufferedReader(clubesCsv, StandardCharsets.UTF_8);
                Reader atletasLeitor = Files.newBufferedReader(atletasCsv, StandardCharsets.UTF_8)) {
            return importar(clubesLeitor, atletasLeitor);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Importa os dois CSVs (conteúdo em UTF-8) e roda o vínculo automático. */
    @Transactional
    public ResultadoImportacao importar(Reader clubesCsv, Reader atletasCsv) {
        Tabela tabelaClubes = LeitorCsv.ler(ARQUIVO_CLUBES, clubesCsv)
                .exigir("clube_id", "nome", "abreviacao", "nome_fantasia");
        Tabela tabelaAtletas = LeitorCsv.ler(ARQUIVO_ATLETAS, atletasCsv)
                .exigir("atleta_id", "apelido", "nome", "clube_id", "posicao_id", "status_id", "preco", "media",
                        "variacao", "jogos");

        Map<Long, ClubeCartola> clubesCartola = new HashMap<>();
        for (Linha linha : tabelaClubes.linhas()) {
            Long id = inteiroLongo(tabelaClubes, linha, "clube_id");
            clubesCartola.put(id, new ClubeCartola(id, linha.texto("abreviacao"), linha.texto("nome"),
                    linha.texto("nome_fantasia")));
        }

        Map<Integer, Posicao> posicoesPorId = posicoes.findAll().stream()
                .collect(Collectors.toMap(Posicao::getId, Function.identity()));
        Map<Long, AtletaCartola2026> existentes = arquivo.findAll().stream()
                .collect(Collectors.toMap(AtletaCartola2026::getCartolaId, Function.identity()));
        List<String> colunasScout = tabelaAtletas.colunas().stream().filter(c -> c.startsWith(PREFIXO_SCOUT)).toList();

        Map<Long, AtletaCartola2026> lidos = new LinkedHashMap<>();
        int novos = 0;
        for (Linha linha : tabelaAtletas.linhas()) {
            Long cartolaId = inteiroLongo(tabelaAtletas, linha, "atleta_id");
            Long clubeId = linha.texto("clube_id").isEmpty() ? null : inteiroLongo(tabelaAtletas, linha, "clube_id");
            Integer posicaoId = inteiroLongo(tabelaAtletas, linha, "posicao_id").intValue();
            Posicao posicao = posicoesPorId.get(posicaoId);
            if (posicao == null) {
                throw invalido(tabelaAtletas, linha, "posicao_id desconhecida: " + posicaoId);
            }
            Map<String, Integer> scouts = new LinkedHashMap<>();
            for (String coluna : colunasScout) {
                scouts.put(coluna.substring(PREFIXO_SCOUT.length()), decimal(tabelaAtletas, linha, coluna).intValue());
            }
            ClubeCartola clube = clubeId == null ? null : clubesCartola.get(clubeId);
            AtletaCartola2026 atleta = existentes.get(cartolaId);
            if (atleta == null) {
                atleta = new AtletaCartola2026(cartolaId);
                novos++;
            }
            atleta.atualizar(texto(tabelaAtletas, linha, "apelido", 100), texto(tabelaAtletas, linha, "nome", 150),
                    clubeId, clube == null ? null : clube.abreviacao(), posicao,
                    linha.texto("status_id").isEmpty() ? null : inteiroLongo(tabelaAtletas, linha, "status_id").intValue(),
                    decimal(tabelaAtletas, linha, "preco"), decimal(tabelaAtletas, linha, "media"),
                    decimal(tabelaAtletas, linha, "variacao"), inteiroLongo(tabelaAtletas, linha, "jogos").intValue(),
                    scouts);
            lidos.put(cartolaId, atleta);
        }
        arquivo.saveAll(lidos.values());

        int[] vinculados = vincular(clubesCartola);
        log.info("Arquivo do Cartola 2026 importado: {} atletas ({} novos), {} clubes e {} atletas vinculados agora",
                lidos.size(), novos, vinculados[0], vinculados[1]);
        return new ResultadoImportacao(lidos.size(), novos, lidos.size() - novos, vinculados[0], vinculados[1],
                resumo());
    }

    /** Roda o vínculo automático de novo, sem reler os CSVs (ex.: depois de sincronizar os elencos). */
    @Transactional
    public ResultadoVinculoAutomatico vincularAutomaticamente() {
        int[] vinculados = vincular(Map.of());
        return new ResultadoVinculoAutomatico(vinculados[0], vinculados[1], resumo());
    }

    // ------------------------------------------------------------------------------------------------
    // Vínculo automático
    // ------------------------------------------------------------------------------------------------

    /** Vincula clubes e atletas pendentes; devolve {clubes vinculados, atletas vinculados}. */
    private int[] vincular(Map<Long, ClubeCartola> clubesDoArquivo) {
        List<AtletaCartola2026> doArquivo = arquivo.findAllByOrderByCartolaIdAsc();

        // 1. Clubes do Cartola (só os que têm atletas no arquivo) ↔ clubes do catálogo.
        Map<Long, Long> clubeInternoPorCartola = clubesVinculados();
        Map<Long, ClubeCartola> clubesPendentes = new LinkedHashMap<>();
        for (AtletaCartola2026 a : doArquivo) {
            Long id = a.getClubeCartolaId();
            if (id != null && !clubeInternoPorCartola.containsKey(id)) {
                clubesPendentes.computeIfAbsent(id, k -> clubesDoArquivo.getOrDefault(k,
                        ClubeCartola.semNome(k, a.getClubeAbreviacao())));
            }
        }
        Set<Long> clubesInternosVinculados = new HashSet<>(clubeInternoPorCartola.values());
        List<Clube> clubesLivres = clubes.findAll().stream()
                .filter(c -> !clubesInternosVinculados.contains(c.getId()))
                .toList();
        Map<ClubeCartola, Clube> paresClube = Pareamento.parear(clubesPendentes.values(), clubesLivres, List.of(
                (cc, c) -> cc.nomes().stream().anyMatch(n -> Nomes.iguais(n, c.getNome())),
                (cc, c) -> cc.nomes().stream().anyMatch(n -> nomeDeClubeContido(n, c.getNome())),
                (cc, c) -> Nomes.iguais(cc.abreviacao(), c.getAbreviacao())),
                (cc, c) -> false);
        paresClube.forEach((cc, c) -> {
            mapeamentos.save(new MapeamentoExterno(Entidade.CLUBE, c.getId(), Provedor.CARTOLA, cc.id().toString()));
            clubeInternoPorCartola.put(cc.id(), c.getId());
        });

        // 2. Atletas pendentes ↔ atletas do mesmo clube ainda sem vínculo, pelo apelido ou nome.
        Map<Long, Long> atletaPorCartola = idsVinculados(Entidade.ATLETA);
        Set<Long> atletasInternosVinculados = new HashSet<>(atletaPorCartola.values());
        Map<Long, List<AtletaCartola2026>> pendentesPorClube = doArquivo.stream()
                .filter(a -> !a.isVinculado() && !atletaPorCartola.containsKey(a.getCartolaId()))
                .filter(a -> clubeInternoPorCartola.containsKey(a.getClubeCartolaId()))
                .collect(Collectors.groupingBy(a -> clubeInternoPorCartola.get(a.getClubeCartolaId()),
                        LinkedHashMap::new, Collectors.toList()));
        Map<Long, List<Atleta>> livresPorClube = catalogo.atletasComClube().stream()
                .filter(a -> !atletasInternosVinculados.contains(a.getId()))
                .collect(Collectors.groupingBy(a -> a.getClube().getId()));

        List<BiPredicate<AtletaCartola2026, Atleta>> niveis = List.of(
                (ac, a) -> algumPar(ac, a, Nomes::iguais),
                (ac, a) -> algumPar(ac, a, Nomes::compativeis));
        BiPredicate<AtletaCartola2026, Atleta> mesmaFuncao =
                (ac, a) -> grupo(ac.getPosicao()) == grupo(a.getPosicao());
        int atletasVinculados = 0;
        for (Map.Entry<Long, List<AtletaCartola2026>> clube : pendentesPorClube.entrySet()) {
            List<Atleta> livres = livresPorClube.getOrDefault(clube.getKey(), List.of());
            Map<AtletaCartola2026, Atleta> pares = Pareamento.parear(clube.getValue(), livres, niveis, mesmaFuncao);
            for (Map.Entry<AtletaCartola2026, Atleta> par : pares.entrySet()) {
                gravarVinculo(par.getKey(), par.getValue(), TipoVinculo.AUTOMATICO);
                atletasVinculados++;
            }
        }
        return new int[] {paresClube.size(), atletasVinculados};
    }

    /** "Bragantino" está contido em "Red Bull Bragantino" (palavras inteiras, na ordem), e vice-versa. */
    private static boolean nomeDeClubeContido(String a, String b) {
        List<String> ta = Nomes.tokens(a);
        List<String> tb = Nomes.tokens(b);
        return ta.size() <= tb.size() ? Nomes.cabe(ta, tb) : Nomes.cabe(tb, ta);
    }

    private static boolean algumPar(AtletaCartola2026 ac, Atleta a, BiPredicate<String, String> criterio) {
        for (String deCartola : List.of(ac.getApelido(), ac.getNome())) {
            for (String doCatalogo : List.of(a.getApelido(), a.getNome())) {
                if (criterio.test(deCartola, doCatalogo)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Grupo da posição como a API-Football enxerga: G, D (LAT e ZAG), M, F e técnico. */
    private static char grupo(Posicao posicao) {
        return switch (posicao.getCodigo()) {
            case "GOL" -> 'G';
            case "LAT", "ZAG" -> 'D';
            case "MEI" -> 'M';
            case "ATA" -> 'F';
            default -> 'T';
        };
    }

    private void gravarVinculo(AtletaCartola2026 doArquivo, Atleta atleta, TipoVinculo tipo) {
        doArquivo.vincular(atleta, tipo);
        atleta.definirPosicao(doArquivo.getPosicao());
        mapeamentos.save(new MapeamentoExterno(Entidade.ATLETA, atleta.getId(), Provedor.CARTOLA,
                doArquivo.getCartolaId().toString()));
    }

    private Map<Long, Long> clubesVinculados() {
        return idsVinculados(Entidade.CLUBE);
    }

    /** ID do Cartola → ID interno, para a entidade. */
    private Map<Long, Long> idsVinculados(Entidade entidade) {
        Map<Long, Long> ids = new HashMap<>();
        for (MapeamentoExterno m : mapeamentosEmLote.findByEntidadeAndProvedor(entidade, Provedor.CARTOLA)) {
            try {
                ids.put(Long.valueOf(m.getIdExterno()), m.getIdInterno());
            } catch (NumberFormatException e) {
                log.warn("Mapeamento CARTOLA {} com ID externo não numérico: {}", entidade, m.getIdExterno());
            }
        }
        return ids;
    }

    // ------------------------------------------------------------------------------------------------
    // Vínculo manual
    // ------------------------------------------------------------------------------------------------

    /** Vincula (ou revincula) um atleta do Cartola a um atleta do catálogo. */
    @Transactional
    public AtletaCartolaDto vincularAtleta(Long cartolaId, Long atletaId) {
        AtletaCartola2026 doArquivo = buscarDoArquivo(cartolaId);
        Atleta atleta = atletas.findById(atletaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Atleta " + atletaId + " não encontrado"));
        if (doArquivo.isVinculado() && doArquivo.getAtleta().getId().equals(atletaId)) {
            return AtletaCartolaDto.de(doArquivo);
        }
        arquivo.findByAtletaId(atletaId).ifPresent(outro -> {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Atleta " + atletaId
                    + " já está vinculado ao atleta " + outro.getCartolaId() + " do Cartola; desfaça esse vínculo antes");
        });
        mapeamentos.findByEntidadeAndProvedorAndIdInterno(Entidade.ATLETA, Provedor.CARTOLA, atletaId)
                .ifPresent(outro -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Atleta " + atletaId
                            + " já está mapeado para o ID " + outro.getIdExterno() + " do Cartola");
                });
        removerMapeamentoAtleta(cartolaId);
        gravarVinculo(doArquivo, atleta, TipoVinculo.MANUAL);
        return AtletaCartolaDto.de(doArquivo);
    }

    /** Desfaz o vínculo (a posição já corrigida no catálogo fica como está). */
    @Transactional
    public AtletaCartolaDto desvincularAtleta(Long cartolaId) {
        AtletaCartola2026 doArquivo = buscarDoArquivo(cartolaId);
        removerMapeamentoAtleta(cartolaId);
        doArquivo.desvincular();
        return AtletaCartolaDto.de(doArquivo);
    }

    /** Vincula (ou revincula) um clube do Cartola a um clube do catálogo. */
    @Transactional
    public ClubeVinculoDto vincularClube(Long clubeCartolaId, Long clubeId) {
        List<AtletaCartola2026> doClube = arquivo.findAllByOrderByCartolaIdAsc().stream()
                .filter(a -> clubeCartolaId.equals(a.getClubeCartolaId()))
                .toList();
        if (doClube.isEmpty()) {
            throw new RecursoNaoEncontradoException("Clube " + clubeCartolaId + " do Cartola sem atletas no arquivo");
        }
        Clube clube = clubes.findById(clubeId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Clube " + clubeId + " não encontrado"));
        String idExterno = clubeCartolaId.toString();
        mapeamentos.findByEntidadeAndProvedorAndIdInterno(Entidade.CLUBE, Provedor.CARTOLA, clubeId)
                .filter(m -> !m.getIdExterno().equals(idExterno))
                .ifPresent(outro -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Clube " + clubeId
                            + " já está vinculado ao clube " + outro.getIdExterno() + " do Cartola");
                });
        var atual = mapeamentos.findByEntidadeAndProvedorAndIdExterno(Entidade.CLUBE, Provedor.CARTOLA, idExterno);
        if (atual.isEmpty() || !atual.get().getIdInterno().equals(clubeId)) {
            atual.ifPresent(m -> {
                mapeamentos.delete(m);
                mapeamentos.flush();
            });
            mapeamentos.save(new MapeamentoExterno(Entidade.CLUBE, clubeId, Provedor.CARTOLA, idExterno));
        }
        return new ClubeVinculoDto(clubeCartolaId, doClube.getFirst().getClubeAbreviacao(), clube.getId(),
                clube.getNome(), doClube.size(), (int) doClube.stream().filter(AtletaCartola2026::isVinculado).count());
    }

    private AtletaCartola2026 buscarDoArquivo(Long cartolaId) {
        return arquivo.findById(cartolaId).orElseThrow(() -> new RecursoNaoEncontradoException(
                "Atleta " + cartolaId + " do Cartola não encontrado no arquivo importado"));
    }

    /** Apaga o mapeamento do ID do Cartola, se houver, antes de gravar outro (as chaves são únicas). */
    private void removerMapeamentoAtleta(Long cartolaId) {
        mapeamentos.findByEntidadeAndProvedorAndIdExterno(Entidade.ATLETA, Provedor.CARTOLA, cartolaId.toString())
                .ifPresent(m -> {
                    mapeamentos.delete(m);
                    mapeamentos.flush();
                });
    }

    // ------------------------------------------------------------------------------------------------
    // Relatório
    // ------------------------------------------------------------------------------------------------

    public RelatorioVinculo relatorio() {
        List<AtletaCartola2026> doArquivo = arquivo.findAllByOrderByCartolaIdAsc();
        Map<Long, Long> clubeInternoPorCartola = clubesVinculados();
        Map<Long, Clube> clubesPorId = clubes.findAll().stream()
                .collect(Collectors.toMap(Clube::getId, Function.identity()));

        Map<Long, List<AtletaCartola2026>> porClube = doArquivo.stream()
                .filter(a -> a.getClubeCartolaId() != null)
                .collect(Collectors.groupingBy(AtletaCartola2026::getClubeCartolaId, LinkedHashMap::new,
                        Collectors.toList()));
        List<ClubeVinculoDto> clubesDto = new ArrayList<>();
        porClube.forEach((id, doClube) -> {
            Clube clube = clubesPorId.get(clubeInternoPorCartola.get(id));
            clubesDto.add(new ClubeVinculoDto(id, doClube.getFirst().getClubeAbreviacao(),
                    clube == null ? null : clube.getId(), clube == null ? null : clube.getNome(), doClube.size(),
                    (int) doClube.stream().filter(AtletaCartola2026::isVinculado).count()));
        });
        clubesDto.sort((a, b) -> Objects.toString(a.abreviacao(), "").compareTo(Objects.toString(b.abreviacao(), "")));

        List<PendenteCartolaDto> pendentes = doArquivo.stream()
                .filter(a -> !a.isVinculado())
                .map(a -> new PendenteCartolaDto(a.getCartolaId(), a.getApelido(), a.getNome(), a.getClubeAbreviacao(),
                        a.getPosicao().getCodigo(), a.getPreco(), a.getMedia(), a.getJogos(),
                        clubeInternoPorCartola.containsKey(a.getClubeCartolaId())
                                ? MotivoPendencia.SEM_CORRESPONDENTE
                                : MotivoPendencia.CLUBE_SEM_VINCULO))
                .toList();

        Set<Long> internosVinculados = internosVinculados(doArquivo);
        List<AtletaSemVinculoDto> semVinculo = catalogo.atletasComClube().stream()
                .filter(a -> !internosVinculados.contains(a.getId()))
                .map(AtletaSemVinculoDto::de)
                .toList();
        return new RelatorioVinculo(resumo(doArquivo), clubesDto, pendentes, semVinculo);
    }

    private ResumoVinculo resumo() {
        return resumo(arquivo.findAllByOrderByCartolaIdAsc());
    }

    private ResumoVinculo resumo(List<AtletaCartola2026> doArquivo) {
        int total = doArquivo.size();
        int automaticos = contar(doArquivo, TipoVinculo.AUTOMATICO);
        int manuais = contar(doArquivo, TipoVinculo.MANUAL);
        int vinculados = automaticos + manuais;
        Set<Long> internosVinculados = internosVinculados(doArquivo);
        List<Atleta> doCatalogo = catalogo.atletasComClube();
        int catalogoVinculados = (int) doCatalogo.stream().filter(a -> internosVinculados.contains(a.getId())).count();
        return new ResumoVinculo(total, vinculados, automaticos, manuais, total - vinculados,
                percentual(vinculados, total), doCatalogo.size(), catalogoVinculados,
                percentual(catalogoVinculados, doCatalogo.size()));
    }

    private static Set<Long> internosVinculados(Collection<AtletaCartola2026> doArquivo) {
        return doArquivo.stream()
                .filter(AtletaCartola2026::isVinculado)
                .map(a -> a.getAtleta().getId())
                .collect(Collectors.toSet());
    }

    private static int contar(List<AtletaCartola2026> doArquivo, TipoVinculo tipo) {
        return (int) doArquivo.stream().filter(a -> a.getVinculo() == tipo).count();
    }

    private static double percentual(int parte, int total) {
        return total == 0 ? 0.0 : Math.round(parte * 1000.0 / total) / 10.0;
    }

    // ------------------------------------------------------------------------------------------------
    // Leitura dos campos
    // ------------------------------------------------------------------------------------------------

    private static String texto(Tabela tabela, Linha linha, String coluna, int tamanhoMaximo) {
        String valor = linha.texto(coluna);
        if (valor.isEmpty()) {
            throw invalido(tabela, linha, coluna + " vazio");
        }
        return valor.length() <= tamanhoMaximo ? valor : valor.substring(0, tamanhoMaximo);
    }

    private static Long inteiroLongo(Tabela tabela, Linha linha, String coluna) {
        try {
            return Long.valueOf(linha.texto(coluna));
        } catch (NumberFormatException e) {
            throw invalido(tabela, linha, coluna + " não é um número inteiro: '" + linha.texto(coluna) + "'");
        }
    }

    private static BigDecimal decimal(Tabela tabela, Linha linha, String coluna) {
        String valor = linha.texto(coluna);
        if (valor.isEmpty()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(valor);
        } catch (NumberFormatException e) {
            throw invalido(tabela, linha, coluna + " não é um número: '" + valor + "'");
        }
    }

    private static ArquivoCartolaInvalidoException invalido(Tabela tabela, Linha linha, String motivo) {
        return new ArquivoCartolaInvalidoException(tabela.arquivo() + ", linha " + linha.numero() + ": " + motivo);
    }
}

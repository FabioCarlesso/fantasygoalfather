package com.fantasygoalfather.escalacao;

import com.fantasygoalfather.catalogo.StatusAtleta;
import com.fantasygoalfather.escalacao.EscalacaoDtos.ErroEscalacao;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Regras da escalação (docs/REGRAS.md §1 e §2). Puro: recebe o pedido, os dados dos atletas e o patrimônio e
 * devolve todos os erros encontrados (não para no primeiro), cada um com o código da regra e a vaga ou o atleta
 * afetado, além dos avisos que não impedem salvar.
 */
public final class ValidadorEscalacao {

    /** Código da posição de técnico. */
    static final String TECNICO = "TEC";

    private static final Set<StatusAtleta> INDISPONIVEIS =
            Set.of(StatusAtleta.CONTUNDIDO, StatusAtleta.SUSPENSO, StatusAtleta.NULO);

    private ValidadorEscalacao() {
    }

    /** Contundido, suspenso ou nulo: escalável (salvo {@code bloquear_indisponivel}), pontua 0 se não jogar. */
    public static boolean indisponivel(StatusAtleta status) {
        return INDISPONIVEIS.contains(status);
    }

    /** Aviso de atleta indisponível escalado. */
    static ErroEscalacao avisoIndisponivel(Long atletaId, String apelido, String posicao, StatusAtleta status) {
        return new ErroEscalacao(RegraEscalacao.ATLETA_INDISPONIVEL, posicao, atletaId,
                apelido + " está " + status.name().toLowerCase(Locale.ROOT) + ": pontua 0 se não jogar");
    }

    /**
     * Pedido de escalação.
     *
     * @param esquema código do esquema pedido (ex.: 4-3-3)
     * @param vagas vagas por posição do esquema, ou {@code null} se o esquema não existe
     * @param atletaIds atletas na ordem enviada (pode ter repetidos, que viram erro)
     * @param capitaoId capitão, ou {@code null}
     */
    public record Pedido(String esquema, Map<String, Integer> vagas, List<Long> atletaIds, Long capitaoId) {
    }

    /**
     * O que o validador precisa saber de cada atleta.
     *
     * @param preco preço no mercado da rodada, ou {@code null} se o atleta não tem preço
     */
    public record Candidato(Long id, String apelido, String posicao, boolean temClube, StatusAtleta status,
            BigDecimal preco) {
    }

    /** Erros (impedem salvar), avisos e o custo dos atletas com preço. */
    public record Resultado(List<ErroEscalacao> erros, List<ErroEscalacao> avisos, BigDecimal custo) {

        public boolean valido() {
            return erros.isEmpty();
        }
    }

    public static Resultado validar(Pedido pedido, Map<Long, Candidato> atletas, BigDecimal patrimonio,
            boolean bloquearIndisponivel) {
        List<ErroEscalacao> erros = new ArrayList<>();
        List<ErroEscalacao> avisos = new ArrayList<>();

        if (pedido.vagas() == null) {
            erros.add(new ErroEscalacao(RegraEscalacao.ESQUEMA_INVALIDO, null, null,
                    "Esquema " + pedido.esquema() + " não existe"));
        }

        // Repetidos e inexistentes; daqui em diante cada atleta conta uma vez.
        Set<Long> distintos = new LinkedHashSet<>();
        for (Long id : pedido.atletaIds()) {
            Candidato atleta = atletas.get(id);
            if (!distintos.add(id)) {
                erros.add(new ErroEscalacao(RegraEscalacao.ATLETA_REPETIDO, atleta == null ? null : atleta.posicao(),
                        id, nome(atleta, id) + " foi escalado mais de uma vez"));
            }
        }
        List<Candidato> escalados = new ArrayList<>();
        for (Long id : distintos) {
            Candidato atleta = atletas.get(id);
            if (atleta == null) {
                erros.add(new ErroEscalacao(RegraEscalacao.ATLETA_INEXISTENTE, null, id,
                        "Atleta " + id + " não existe"));
            } else {
                escalados.add(atleta);
            }
        }

        BigDecimal custo = BigDecimal.ZERO;
        for (Candidato atleta : escalados) {
            if (!atleta.temClube()) {
                erros.add(new ErroEscalacao(RegraEscalacao.ATLETA_SEM_CLUBE, atleta.posicao(), atleta.id(),
                        atleta.apelido() + " está sem clube na Série A"));
            }
            if (atleta.preco() == null) {
                erros.add(new ErroEscalacao(RegraEscalacao.ATLETA_SEM_PRECO, atleta.posicao(), atleta.id(),
                        atleta.apelido() + " não está à venda no mercado da rodada"));
            } else {
                custo = custo.add(atleta.preco());
            }
            if (indisponivel(atleta.status())) {
                if (bloquearIndisponivel) {
                    erros.add(new ErroEscalacao(RegraEscalacao.ATLETA_INDISPONIVEL, atleta.posicao(), atleta.id(),
                            atleta.apelido() + " está " + atleta.status().name().toLowerCase(Locale.ROOT)
                                    + " e não pode ser escalado"));
                } else {
                    avisos.add(avisoIndisponivel(atleta.id(), atleta.apelido(), atleta.posicao(), atleta.status()));
                }
            }
        }

        if (pedido.vagas() != null) {
            validarPosicoes(pedido, escalados, erros);
        }
        validarCapitao(pedido.capitaoId(), distintos, atletas, erros);

        if (custo.compareTo(patrimonio) > 0) {
            erros.add(new ErroEscalacao(RegraEscalacao.PATRIMONIO_INSUFICIENTE, null, null,
                    "O time custa C$ " + custo.setScale(2, RoundingMode.HALF_UP) + " e o patrimônio é C$ "
                            + patrimonio.setScale(2, RoundingMode.HALF_UP)));
        }
        return new Resultado(List.copyOf(erros), List.copyOf(avisos), custo);
    }

    /**
     * Vagas por posição. Sobra: um erro para cada atleta excedente (os últimos enviados da posição). Falta: um
     * erro na vaga. A posição de técnico usa {@link RegraEscalacao#TECNICO_UNICO}.
     */
    private static void validarPosicoes(Pedido pedido, List<Candidato> escalados, List<ErroEscalacao> erros) {
        Map<String, List<Candidato>> porPosicao = new LinkedHashMap<>();
        for (Candidato atleta : escalados) {
            porPosicao.computeIfAbsent(atleta.posicao(), p -> new ArrayList<>()).add(atleta);
        }
        Map<String, Integer> vagas = new HashMap<>(pedido.vagas());
        porPosicao.keySet().forEach(p -> vagas.putIfAbsent(p, 0));
        for (String posicao : ordenadas(pedido.vagas(), vagas)) {
            int esperado = vagas.get(posicao);
            List<Candidato> naPosicao = porPosicao.getOrDefault(posicao, List.of());
            boolean tecnico = TECNICO.equals(posicao);
            RegraEscalacao regra = tecnico ? RegraEscalacao.TECNICO_UNICO : RegraEscalacao.ESQUEMA_POSICAO;
            if (naPosicao.size() > esperado) {
                for (Candidato excedente : naPosicao.subList(esperado, naPosicao.size())) {
                    String mensagem = tecnico
                            ? "A escalação deve ter exatamente 1 técnico; " + excedente.apelido() + " sobra"
                            : "O esquema " + pedido.esquema() + " tem " + esperado + " vaga(s) de " + posicao + "; "
                                    + excedente.apelido() + " sobra";
                    erros.add(new ErroEscalacao(regra, posicao, excedente.id(), mensagem));
                }
            } else if (naPosicao.size() < esperado) {
                int faltam = esperado - naPosicao.size();
                String mensagem = tecnico ? "A escalação deve ter exatamente 1 técnico"
                        : "O esquema " + pedido.esquema() + " tem " + esperado + " vaga(s) de " + posicao
                                + "; falta(m) " + faltam;
                erros.add(new ErroEscalacao(regra, posicao, null, mensagem));
            }
        }
    }

    /** Posições na ordem do esquema (GOL, LAT, ZAG, MEI, ATA, TEC) e depois as que ele não prevê. */
    private static List<String> ordenadas(Map<String, Integer> doEsquema, Map<String, Integer> todas) {
        List<String> ordem = new ArrayList<>(doEsquema.keySet());
        todas.keySet().stream().filter(p -> !doEsquema.containsKey(p)).sorted().forEach(ordem::add);
        return ordem;
    }

    private static void validarCapitao(Long capitaoId, Set<Long> escalados, Map<Long, Candidato> atletas,
            List<ErroEscalacao> erros) {
        if (capitaoId == null) {
            erros.add(new ErroEscalacao(RegraEscalacao.CAPITAO_AUSENTE, null, null, "Escolha o capitão"));
            return;
        }
        Candidato capitao = atletas.get(capitaoId);
        if (!escalados.contains(capitaoId)) {
            erros.add(new ErroEscalacao(RegraEscalacao.CAPITAO_FORA_DO_TIME, capitao == null ? null : capitao.posicao(),
                    capitaoId, "O capitão precisa ser um dos titulares escalados"));
        } else if (capitao != null && TECNICO.equals(capitao.posicao())) {
            erros.add(new ErroEscalacao(RegraEscalacao.CAPITAO_TECNICO, TECNICO, capitaoId,
                    "O técnico não pode ser capitão"));
        }
    }

    private static String nome(Candidato atleta, Long id) {
        return atleta == null ? "Atleta " + id : Objects.requireNonNullElse(atleta.apelido(), "Atleta " + id);
    }
}

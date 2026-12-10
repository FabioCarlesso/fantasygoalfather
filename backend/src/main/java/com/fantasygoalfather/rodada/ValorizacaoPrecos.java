package com.fantasygoalfather.rodada;

import com.fantasygoalfather.catalogo.Rodada;

/**
 * Gancho da valorização de preços (#23). Sem nenhum bean, a rodada seguinte repete o preço da consolidada
 * (variação 0).
 * <p>
 * Chamado na abertura da rodada {@code proxima}, numa transação do ciclo, depois de o ciclo:
 * <ul>
 *   <li>gravar {@code atleta_rodada.pontos} da rodada {@code consolidada} (0 para quem não pontuou);</li>
 *   <li>criar as linhas de {@code atleta_rodada} da {@code proxima} com o preço da consolidada, variação 0 e a
 *   média e os jogos já atualizados (atletas novos com clube entram com o preço da faixa da posição).</li>
 * </ul>
 * A implementação atualiza {@code preco} e {@code variacao} das linhas da {@code proxima}. Precisa ser
 * idempotente: calcule sempre a partir do preço e dos pontos da {@code consolidada}, nunca do preço atual da
 * {@code proxima} (o passo pode ser repetido depois de uma falha).
 */
public interface ValorizacaoPrecos {

    void valorizar(Rodada consolidada, Rodada proxima);
}

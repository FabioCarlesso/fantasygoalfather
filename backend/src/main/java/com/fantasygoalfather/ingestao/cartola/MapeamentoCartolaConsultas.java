package com.fantasygoalfather.ingestao.cartola;

import com.fantasygoalfather.catalogo.MapeamentoExterno;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Entidade;
import com.fantasygoalfather.catalogo.MapeamentoExterno.Provedor;
import java.util.List;
import org.springframework.data.repository.Repository;

/** Leitura em lote dos mapeamentos de um provedor (o repositório do catálogo busca um a um). */
interface MapeamentoCartolaConsultas extends Repository<MapeamentoExterno, Long> {

    List<MapeamentoExterno> findByEntidadeAndProvedor(Entidade entidade, Provedor provedor);
}

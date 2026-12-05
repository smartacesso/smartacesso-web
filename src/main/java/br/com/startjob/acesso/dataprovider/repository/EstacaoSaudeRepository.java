package br.com.startjob.acesso.dataprovider.repository;

import br.com.startjob.acesso.core.domain.estacao.BatimentoEstacao;
import br.com.startjob.acesso.dataprovider.entity.EstacaoSaudeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface EstacaoSaudeRepository extends JpaRepository<EstacaoSaudeEntity, Long> {

    @Query("""
            SELECT new br.com.startjob.acesso.core.domain.estacao.BatimentoEstacao(
                s.idEstacao, s.nomeEstacao, s.dataBatimento, s.coreOnline, s.topdataOnline, s.catracas,
                s.syncPedestreEpoch, s.syncLogEpoch, s.syncIntervaloMin, s.ultimoEventoHikEpoch,
                s.qtdNaoGirou, s.versaoCore, s.desvioRelogioSeg, s.pendCadastros, s.pendAcessos,
                s.pendConsumoCredito, s.semUniqueId, s.tempoRealConectado)
            FROM EstacaoSaudeEntity s
            WHERE s.cliente.id = :idCliente
              AND (s.removido = false OR s.removido IS NULL)
            ORDER BY s.nomeEstacao, s.idEstacao
            """)
    List<BatimentoEstacao> listarDoCliente(@Param("idCliente") Long idCliente);
}

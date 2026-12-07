package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.estacao.BatimentoEstacao;
import br.com.startjob.acesso.core.gateway.EstacaoSaudeGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoSaudeEntity;
import br.com.startjob.acesso.dataprovider.repository.EstacaoSaudeRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EstacaoSaudeGatewayImpl implements EstacaoSaudeGateway {

    private final EstacaoSaudeRepository repository;
    private final EntityManager em;

    @Override
    public List<BatimentoEstacao> listar(Long idCliente) {
        return repository.listarDoCliente(idCliente);
    }

    @Override
    @Transactional
    public boolean gravar(Long idCliente, BatimentoEstacao b, boolean critico, String motivoCritico) {
        List<EstacaoSaudeEntity> existentes = em.createQuery("select s from EstacaoSaudeEntity s "
                        + "where s.cliente.id = :c and s.idEstacao = :e order by s.id", EstacaoSaudeEntity.class)
                .setParameter("c", idCliente).setParameter("e", b.idEstacao()).setMaxResults(1).getResultList();
        EstacaoSaudeEntity s = existentes.isEmpty() ? new EstacaoSaudeEntity() : existentes.getFirst();
        s.setCliente(em.getReference(ClienteEntity.class, idCliente));
        s.setIdEstacao(b.idEstacao());
        s.setNomeEstacao(corta(b.nome(), 120));
        s.setDataBatimento(b.batimento());
        s.setCoreOnline(b.coreOnline());
        s.setTopdataOnline(b.topdataOnline());
        s.setCatracas(corta(b.catracas(), 2000));
        s.setSyncPedestreEpoch(b.syncPedestreEpoch());
        s.setSyncLogEpoch(b.syncLogEpoch());
        s.setSyncIntervaloMin(b.syncIntervaloMin());
        s.setUltimoEventoHikEpoch(b.ultimoEventoFacialEpoch());
        s.setQtdNaoGirou(b.naoGirouUltimaHora());
        s.setVersaoCore(corta(b.versaoCore(), 40));
        s.setDesvioRelogioSeg(b.desvioRelogioSeg());
        s.setPendCadastros(b.pendCadastros());
        s.setPendAcessos(b.pendAcessos());
        s.setPendConsumoCredito(b.pendConsumoCredito());
        s.setSemUniqueId(b.semUniqueId());
        s.setTempoRealConectado(b.tempoRealConectado());
        s.setCritico(critico);
        s.setMotivoCritico(critico ? corta(motivoCritico, 500) : null);
        boolean alertar = critico && !Boolean.TRUE.equals(s.getAlertaEnviado());
        s.setAlertaEnviado(critico);
        if (s.getId() == null) {
            em.persist(s);
        }
        return alertar;
    }

    private static String corta(String valor, int max) {
        return valor == null || valor.length() <= max ? valor : valor.substring(0, max);
    }
}

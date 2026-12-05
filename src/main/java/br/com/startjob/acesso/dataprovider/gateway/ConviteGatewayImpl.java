package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.convite.Convite;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoQRCode;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.gateway.ConviteGateway;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreRegraEntity;
import br.com.startjob.acesso.dataprovider.entity.RegraEntity;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ConviteGatewayImpl implements ConviteGateway {

    /** Mesmo nome do legado: as duas aplicações acham e reaproveitam a mesma regra. */
    static final String REGRA_CONVITE = "Convite de visitante";
    static final String JUSTIFICATIVA = "Convite";

    private final EntityManager em;

    @Override
    @Transactional(readOnly = true)
    public List<Convite> vigentes(Long idCliente, LocalDateTime agora) {
        return em.createQuery("""
                        select p from PedestreEntity p left join fetch p.empresaVisitadaRef
                        where p.cliente.id = :c and p.tipo = :tipo and p.dataFimPeriodoAgendamento >= :agora
                          and (p.removido = false or p.removido is null)
                        order by p.dataFimPeriodoAgendamento asc""", PedestreEntity.class)
                .setParameter("c", idCliente)
                .setParameter("tipo", TipoPedestre.VISITANTE)
                .setParameter("agora", agora)
                .setMaxResults(500)
                .getResultList().stream().map(ConviteGatewayImpl::paraConvite).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean empresaDoCliente(Long idEmpresa, Long idCliente) {
        return em.createQuery("""
                        select count(e) from EmpresaEntity e
                        where e.id = :id and e.cliente.id = :c and (e.removido = false or e.removido is null)""",
                        Long.class)
                .setParameter("id", idEmpresa).setParameter("c", idCliente).getSingleResult() > 0;
    }

    @Override
    @Transactional(readOnly = true)
    public Integer diasValidadeLinkFacial(Long idCliente) {
        List<String> valores = em.createQuery("""
                        select p.valor from ParametroEntity p
                        where p.cliente.id = :c and p.nome = :n and (p.removido = false or p.removido is null)""",
                        String.class)
                .setParameter("c", idCliente)
                .setParameter("n", ParametroCatalogo.DIAS_VALIDADE_LINK_CADASTRO_FACIAL_EXTERNO.getNomePersistido())
                .setMaxResults(1).getResultList();
        if (valores.isEmpty() || valores.getFirst() == null) {
            return null;
        }
        try {
            return Integer.parseInt(valores.getFirst().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    @Transactional
    public Convite criar(Long idCliente, Long idEmpresa, String nome, String documento, LocalDateTime inicio,
                         LocalDateTime fim, boolean liberadoAgora, boolean facial, String urlPublica,
                         long validadeLink) {
        ClienteEntity cliente = em.getReference(ClienteEntity.class, idCliente);
        PedestreEntity v = new PedestreEntity();
        v.setCliente(cliente);
        v.setNome(nome);
        v.setCpf(documento);
        v.setTipo(TipoPedestre.VISITANTE);
        v.setStatus(Status.ATIVO);
        if (idEmpresa != null) {
            v.setEmpresaVisitadaRef(em.find(EmpresaEntity.class, idEmpresa));
        }
        v.setDataInicioPeriodoAgendamento(inicio);
        v.setDataFimPeriodoAgendamento(fim);
        v.setJustificativa(JUSTIFICATIVA);
        // Mesmo cartão provisório do legado (o visitante entra pelo QR ou pela face).
        v.setCodigoCartaoAcesso(String.valueOf(System.currentTimeMillis() % 10_000_000_000L));
        if (liberadoAgora) {
            v.setSempreLiberado(true);
            v.setAgendamentoLiberado(true);
        }
        em.persist(v);
        em.flush();

        PedestreRegraEntity vinculo = new PedestreRegraEntity();
        vinculo.setPedestre(v);
        vinculo.setRegra(regraConvite(cliente, idCliente));
        vinculo.setDataInicioPeriodo(inicio.toLocalDate());
        vinculo.setDataFimPeriodo(fim.toLocalDate());
        em.persist(vinculo);

        if (facial) {
            CadastroExternoEntity link = new CadastroExternoEntity();
            link.setCliente(cliente);
            link.setPedestre(v);
            link.setToken(validadeLink);
            link.setTipo(TipoCadastroExterno.FACIAL_LINK_PRECADASTRO);
            link.setStatusCadastroExterno(StatusCadastroExterno.AGUARDANDO_CADASTRO);
            em.persist(link);
            // Mesma URL do CadastroFacialLinkService.montarUrlPrecadastro do legado.
            v.setObservacoes(urlPublica + "cadastroFacialPorLink.xhtml?cliente=" + idCliente
                    + "&idPedestre=" + v.getId() + "&token=" + validadeLink);
        } else {
            v.setTipoQRCode(TipoQRCode.ESTATICO);
            v.setQrCodeParaAcesso(idCliente + "_" + String.format("%05d", v.getId() % 100000));
        }
        em.flush();
        return paraConvite(v);
    }

    private RegraEntity regraConvite(ClienteEntity cliente, Long idCliente) {
        List<RegraEntity> regras = em.createQuery("""
                        select r from RegraEntity r
                        where r.cliente.id = :c and r.nome = :n and (r.removido = false or r.removido is null)
                        order by r.id""", RegraEntity.class)
                .setParameter("c", idCliente).setParameter("n", REGRA_CONVITE)
                .setMaxResults(1).getResultList();
        if (!regras.isEmpty()) {
            return regras.getFirst();
        }
        RegraEntity regra = new RegraEntity();
        regra.setNome(REGRA_CONVITE);
        regra.setCliente(cliente);
        regra.setTipo(TipoRegra.ACESSO_PERIODO);
        regra.setTipoPedestre(TipoPedestre.VISITANTE);
        regra.setStatus(Status.ATIVO);
        em.persist(regra);
        return regra;
    }

    private static Convite paraConvite(PedestreEntity p) {
        EmpresaEntity e = p.getEmpresaVisitadaRef();
        String obs = p.getObservacoes();
        String link = obs != null && obs.contains("cadastroFacialPorLink") ? obs : null;
        return new Convite(p.getId(), p.getNome(), p.getCpf(), e == null ? null : e.getId(),
                e == null ? null : e.getNome(), p.getDataInicioPeriodoAgendamento(),
                p.getDataFimPeriodoAgendamento(), p.getQrCodeParaAcesso(), link);
    }
}

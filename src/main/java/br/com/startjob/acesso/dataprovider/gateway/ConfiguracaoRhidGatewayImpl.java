package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.rhid.ConfigRhid;
import br.com.startjob.acesso.core.domain.rhid.ConfiguracaoRhidResumo;
import br.com.startjob.acesso.core.domain.rhid.RhidAfdModoEscrita;
import br.com.startjob.acesso.core.domain.rhid.RhidAfdTipo;
import br.com.startjob.acesso.core.domain.rhid.RhidRegras;
import br.com.startjob.acesso.core.domain.rhid.RhidSemDominioAcao;
import br.com.startjob.acesso.core.domain.rhid.SalvarConfiguracaoRhid;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.ConfiguracaoRhidGateway;
import br.com.startjob.acesso.dataprovider.entity.ConfiguracaoRhidEntity;
import br.com.startjob.acesso.dataprovider.entity.DominioRhidEntity;
import br.com.startjob.acesso.dataprovider.entity.MapaIdRhidEntity;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.ConfiguracaoRhidRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@RequiredArgsConstructor
@Component
public class ConfiguracaoRhidGatewayImpl implements ConfiguracaoRhidGateway {

    private final ConfiguracaoRhidRepository repository;
    private final ClienteRepository clienteRepository;
    private final EntityManager em;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional(readOnly = true)
    public List<ConfiguracaoRhidResumo> listar(Long idCliente) {
        return repository.doCliente(idCliente).stream().map(ConfiguracaoRhidGatewayImpl::resumo).toList();
    }

    @Override
    @Transactional
    public ConfiguracaoRhidResumo salvar(Long idCliente, SalvarConfiguracaoRhid d) {
        ConfiguracaoRhidEntity c;
        if (d.id() == null) {
            c = new ConfiguracaoRhidEntity();
            c.setCliente(clienteRepository.getReferenceById(idCliente));
        } else {
            c = repository.doCliente(idCliente, d.id())
                    .orElseThrow(() -> new BusinessException("Configuração RHID não encontrada."));
        }
        c.setEmail(d.email().trim());
        c.setDominio(d.dominio());
        c.setUrlBase(d.urlBase());
        c.setIntervaloMinutos(d.intervaloMinutos());
        c.setExportacaoAutomatica(Boolean.TRUE.equals(d.exportacaoAutomatica()));
        if (d.senha() != null && !d.senha().isBlank()) {
            c.setSenha(d.senha());
        }
        return resumo(repository.save(c));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ConfigRhid> carregar(Long id) {
        return repository.findById(id).filter(c -> !Boolean.TRUE.equals(c.getRemovido()))
                .map(ConfiguracaoRhidGatewayImpl::completa);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConfigRhid> todas() {
        return em.createQuery("select c from ConfiguracaoRhidEntity c left join fetch c.cliente "
                        + "where (c.removido = false or c.removido is null) order by c.id", ConfiguracaoRhidEntity.class)
                .getResultList().stream().map(ConfiguracaoRhidGatewayImpl::completa).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConfigRhid> doCliente(Long idCliente) {
        return repository.doCliente(idCliente).stream().map(ConfiguracaoRhidGatewayImpl::completa).toList();
    }

    @Override
    @Transactional
    public Long salvarCompleta(ConfigRhid d) {
        ConfiguracaoRhidEntity c;
        if (d.getId() == null) {
            c = new ConfiguracaoRhidEntity();
            c.setCliente(clienteRepository.getReferenceById(d.getIdCliente()));
        } else {
            c = repository.doCliente(d.getIdCliente(), d.getId())
                    .filter(e -> !Boolean.TRUE.equals(e.getRemovido()))
                    .orElseThrow(() -> new BusinessException("Configuração RHID não encontrada."));
        }
        c.setEmail(d.getEmail());
        if (d.getSenha() != null && !d.getSenha().isBlank()) {
            c.setSenha(d.getSenha());
        }
        c.setDominio(d.getDominio());
        c.setUrlBase(d.getUrlBase());
        c.setIntervaloMinutos(d.getIntervaloMinutos());
        c.setExportacaoAutomatica(d.getExportacaoAutomatica());
        c.setPersistirPedestres(d.getPersistirPedestres());
        c.setSomenteQuemUtilizaPonto(d.getSomenteQuemUtilizaPonto());
        c.setSemDominioAcao(d.getSemDominioAcao() == null ? null : d.getSemDominioAcao().name());
        c.setUrlTotvs(d.getUrlTotvs());
        c.setUsuarioTotvs(d.getUsuarioTotvs());
        if (d.getSenhaTotvs() != null && !d.getSenhaTotvs().isBlank()) {
            c.setSenhaTotvs(d.getSenhaTotvs());
        }
        c.setCodColigadaTotvs(d.getCodColigadaTotvs());
        c.setCodSentencaTotvs(d.getCodSentencaTotvs());
        c.setCodSistemaTotvs(d.getCodSistemaTotvs());
        c.setDataInicioCompleta(d.getDataInicioCompleta());
        c.setHoraExecucaoAutomatica(d.getHoraExecucaoAutomatica());
        c.setHorasExecucaoAutomatica(d.getHorasExecucaoAutomatica());
        c.setAfdExportacaoAutomatica(d.getAfdExportacaoAutomatica());
        c.setAfdHorasExecucao(d.getAfdHorasExecucao());
        c.setAfdTipo(d.getAfdTipo() == null ? null : d.getAfdTipo().name());
        c.setAfdCaminhoDestino(d.getAfdCaminhoDestino());
        c.setAfdNomeArquivo(d.getAfdNomeArquivo());
        c.setAfdModoEscrita(d.getAfdModoEscrita() == null ? null : d.getAfdModoEscrita().name());
        c.setAfdIdsEmpresas(d.getAfdIdsEmpresas());
        c.setAfdIdCompany(d.getAfdIdCompany());
        c.setAfdIdDepartament(d.getAfdIdDepartament());
        c.setAfdIdCostCenter(d.getAfdIdCostCenter());
        c.setAfdIdPerson(d.getAfdIdPerson());
        // Como o sincronizarDominios do legado: a lista da tela substitui a gravada.
        c.getDominios().clear();
        for (String nome : d.getDominios()) {
            DominioRhidEntity dom = new DominioRhidEntity();
            dom.setNomeDominio(nome);
            dom.setConfiguracao(c);
            c.getDominios().add(dom);
        }
        return repository.save(c).getId();
    }

    @Override
    @Transactional
    public boolean excluir(Long idCliente, Long id) {
        Optional<ConfiguracaoRhidEntity> c = repository.doCliente(idCliente, id)
                .filter(e -> !Boolean.TRUE.equals(e.getRemovido()));
        c.ifPresent(e -> {
            LocalDateTime agora = LocalDateTime.now();
            e.setRemovido(true);
            e.setDataRemovido(agora);
            e.getDominios().forEach(dom -> {
                dom.setRemovido(true);
                dom.setDataRemovido(agora);
            });
        });
        return c.isPresent();
    }

    @Override
    @Transactional
    public Map<String, Integer> carregarMapa(Long configId) {
        Map<String, Integer> mapa = new HashMap<>();
        em.createQuery("select m from MapaIdRhidEntity m where m.configuracao.id = :c", MapaIdRhidEntity.class)
                .setParameter("c", configId).getResultList()
                .forEach(m -> mapa.put(RhidRegras.chaveMapa(m.getNomeDominio(), m.getIdExterno()), m.getIdRhid()));
        if (!mapa.isEmpty()) {
            return mapa;
        }
        List<String> colunaAntiga = em.createQuery("select c.mapaIdsRhid from ConfiguracaoRhidEntity c where c.id = :c",
                String.class).setParameter("c", configId).getResultList();
        String legado = colunaAntiga.isEmpty() ? null : colunaAntiga.getFirst();
        Map<String, Integer> antigo = mapaJson(legado);
        if (!antigo.isEmpty()) {
            log.info("Migrando mapa RHID em JSON para TB_CONFIG_RHID_MAPA: config={} vínculos={}", configId,
                    antigo.size());
            salvarMapa(configId, antigo);
        }
        return antigo;
    }

    @Override
    @Transactional
    public void salvarMapa(Long configId, Map<String, Integer> mapa) {
        em.createQuery("delete from MapaIdRhidEntity m where m.configuracao.id = :c").setParameter("c", configId)
                .executeUpdate();
        em.flush();
        ConfiguracaoRhidEntity ref = em.getReference(ConfiguracaoRhidEntity.class, configId);
        for (Map.Entry<String, Integer> e : mapa.entrySet()) {
            int sep = e.getKey().indexOf("::");
            if (sep <= 0 || e.getValue() == null) {
                continue;
            }
            MapaIdRhidEntity m = new MapaIdRhidEntity();
            m.setConfiguracao(ref);
            m.setNomeDominio(e.getKey().substring(0, sep));
            m.setIdExterno(e.getKey().substring(sep + 2));
            m.setIdRhid(e.getValue());
            em.persist(m);
        }
        em.flush();
        em.createQuery("update ConfiguracaoRhidEntity c set c.mapaIdsRhid = null, c.dataAlteracao = :agora, "
                        + "c.versao = c.versao + 1 where c.id = :id and c.mapaIdsRhid is not null")
                .setParameter("agora", LocalDateTime.now()).setParameter("id", configId).executeUpdate();
    }

    @Override
    @Transactional
    public void atualizarUltimaExportacao(Long configId, LocalDate data) {
        atualizar(configId, "ultimaExportacao", data);
    }

    @Override
    @Transactional
    public void atualizarUltimaExportacaoAfd(Long configId, LocalDate data) {
        atualizar(configId, "ultimaExportacaoAfd", data);
    }

    /** JPQL direto, como o legado: não reanexa a configuração nem disputa versão com a tela. */
    private void atualizar(Long configId, String campo, LocalDate data) {
        em.createQuery("update ConfiguracaoRhidEntity c set c." + campo + " = :data, c.dataAlteracao = :agora, "
                        + "c.versao = c.versao + 1 where c.id = :id")
                .setParameter("data", data).setParameter("agora", LocalDateTime.now()).setParameter("id", configId)
                .executeUpdate();
    }

    /** {"dom":{"ext":123}} ou o formato antigo {"dom::ext":123}. */
    private Map<String, Integer> mapaJson(String json) {
        Map<String, Integer> mapa = new HashMap<>();
        if (json == null || json.isBlank()) {
            return mapa;
        }
        try {
            JsonNode raiz = objectMapper.readTree(json);
            for (Map.Entry<String, JsonNode> e : raiz.properties()) {
                if (e.getValue().isObject()) {
                    for (Map.Entry<String, JsonNode> id : e.getValue().properties()) {
                        mapa.put(RhidRegras.chaveMapa(e.getKey(), id.getKey()), id.getValue().asInt());
                    }
                } else if (e.getValue().isNumber()) {
                    mapa.put(e.getKey(), e.getValue().asInt());
                }
            }
        } catch (RuntimeException e) {
            log.warn("Mapa RHID antigo inválido; recomeça vazio: {}", e.getMessage());
            mapa.clear();
        }
        return mapa;
    }

    private static ConfigRhid completa(ConfiguracaoRhidEntity c) {
        ConfigRhid d = new ConfigRhid();
        d.setId(c.getId());
        d.setIdCliente(c.getCliente() == null ? null : c.getCliente().getId());
        d.setNomeCliente(c.getCliente() == null ? null : c.getCliente().getNome());
        d.setEmail(c.getEmail());
        d.setSenha(c.getSenha());
        d.setDominio(c.getDominio());
        d.setUrlBase(c.getUrlBase());
        d.setIntervaloMinutos(c.getIntervaloMinutos());
        d.setExportacaoAutomatica(c.getExportacaoAutomatica());
        d.setPersistirPedestres(c.getPersistirPedestres());
        d.setSomenteQuemUtilizaPonto(c.getSomenteQuemUtilizaPonto());
        d.setSemDominioAcao(RhidSemDominioAcao.de(c.getSemDominioAcao()));
        d.setUltimaExportacao(c.getUltimaExportacao());
        d.setUrlTotvs(c.getUrlTotvs());
        d.setUsuarioTotvs(c.getUsuarioTotvs());
        d.setSenhaTotvs(c.getSenhaTotvs());
        d.setCodColigadaTotvs(c.getCodColigadaTotvs());
        d.setCodSentencaTotvs(c.getCodSentencaTotvs());
        d.setCodSistemaTotvs(c.getCodSistemaTotvs());
        d.setDataInicioCompleta(c.getDataInicioCompleta());
        d.setHoraExecucaoAutomatica(c.getHoraExecucaoAutomatica());
        d.setHorasExecucaoAutomatica(c.getHorasExecucaoAutomatica());
        d.setAfdExportacaoAutomatica(c.getAfdExportacaoAutomatica());
        d.setAfdHorasExecucao(c.getAfdHorasExecucao());
        d.setAfdTipo(RhidAfdTipo.de(c.getAfdTipo()));
        d.setAfdCaminhoDestino(c.getAfdCaminhoDestino());
        d.setAfdNomeArquivo(c.getAfdNomeArquivo());
        d.setAfdModoEscrita(RhidAfdModoEscrita.de(c.getAfdModoEscrita()));
        d.setAfdIdsEmpresas(c.getAfdIdsEmpresas());
        d.setAfdIdCompany(c.getAfdIdCompany());
        d.setAfdIdDepartament(c.getAfdIdDepartament());
        d.setAfdIdCostCenter(c.getAfdIdCostCenter());
        d.setAfdIdPerson(c.getAfdIdPerson());
        d.setUltimaExportacaoAfd(c.getUltimaExportacaoAfd());
        c.getDominios().stream().filter(dom -> !Boolean.TRUE.equals(dom.getRemovido()))
                .map(DominioRhidEntity::getNomeDominio).forEach(d.getDominios()::add);
        return d;
    }

    private static ConfiguracaoRhidResumo resumo(ConfiguracaoRhidEntity c) {
        return new ConfiguracaoRhidResumo(c.getId(), c.getEmail(), c.getDominio(), c.getUrlBase(),
                c.getIntervaloMinutos(), Boolean.TRUE.equals(c.getExportacaoAutomatica()));
    }
}

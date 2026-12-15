package br.com.startjob.acesso.multibanco;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.gateway.UniqueIdPedestreGateway;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.CorrespondenciaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A web sobe do zero no banco (Liquibase completo e {@code ddl-auto: validate}): se o contexto abriu, o esquema
 * criado pelo Liquibase bate com as entidades. Aqui confere o registro do Liquibase e o que muda de banco para
 * banco: gerador da correspondência, booleanos, datas e o UNIQUE_ID vazio do legado.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
abstract class EsquemaMultibancoTeste {

    @Autowired
    protected EntityManager em;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected UniqueIdPedestreGateway uniqueIds;

    @Test
    @DisplayName("Liquibase do zero: esquema base criado e o caminho do MySQL (001-011) só registrado")
    void liquibaseDoZero() {
        Map<String, String> exec = new java.util.HashMap<>();
        for (Map<String, Object> l : jdbc.queryForList("SELECT ID, EXECTYPE FROM DATABASECHANGELOG")) {
            exec.put(String.valueOf(l.get("ID")), String.valueOf(l.get("EXECTYPE")));
        }
        assertThat(exec).containsEntry("000-esquema-base-mssql-oracle", "EXECUTED")
                .containsEntry("001-initial-schema", "MARK_RAN")
                .containsEntry("011-aviso-app-schema", "MARK_RAN")
                .containsEntry("016-tb-estacao-saude", "EXECUTED")
                .containsEntry("015-idx-acesso-relatorio-base", "EXECUTED")
                .doesNotContainKey("012-ids-identity-como-legado")
                .doesNotContainKey("013-tipos-como-legado");
        assertThat(exec.values()).doesNotContain("FAILED");
    }

    @Test
    @DisplayName("Ids: IDENTITY nas tabelas e SEQ_CORRESPONDENCIA na correspondência")
    void geradoresDeId() {
        ClienteEntity c = cliente();
        PedestreEntity p = pedestre(c);
        CorrespondenciaEntity a = correspondencia(c, p);
        CorrespondenciaEntity b = correspondencia(c, p);
        em.flush();
        assertThat(c.getId()).isPositive();
        assertThat(p.getId()).isPositive();
        assertThat(b.getId()).isEqualTo(a.getId() + 1);
    }

    @Test
    @DisplayName("Booleanos, datas e blobs voltam como foram gravados")
    void tiposIdaEVolta() {
        ClienteEntity c = cliente();
        PedestreEntity p = pedestre(c);
        LocalDateTime quando = LocalDateTime.of(2026, 3, 10, 14, 25, 36);
        p.setAcessoLivre(true);
        p.setSempreLiberado(false);
        p.setDataInicioPeriodoAgendamento(quando);
        p.setFoto(new byte[70_000]);
        em.flush();
        em.clear();
        PedestreEntity lido = em.find(PedestreEntity.class, p.getId());
        assertThat(lido.getAcessoLivre()).isTrue();
        assertThat(lido.getSempreLiberado()).isFalse();
        assertThat(lido.getDataInicioPeriodoAgendamento()).isEqualTo(quando);
        assertThat(lido.getFoto()).hasSize(70_000);
        List<PedestreEntity> ativos = em.createQuery("select p from PedestreEntity p where p.cliente.id = :c "
                + "and (p.removido = false or p.removido is null)", PedestreEntity.class)
                .setParameter("c", c.getId()).getResultList();
        assertThat(ativos).extracting(PedestreEntity::getId).containsExactly(p.getId());
    }

    @Test
    @DisplayName("UNIQUE_ID vazio ou nulo do legado: o pedestre ganha um, como no MySQL")
    void uniqueIdVazio() {
        ClienteEntity c = cliente();
        PedestreEntity p = pedestre(c);
        em.flush();
        jdbc.update("UPDATE TB_PEDESTRE SET UNIQUE_ID = '' WHERE ID_PEDESTRE = ?", p.getId());
        assertThat(uniqueIds.semUniqueId(c.getId())).containsExactly(p.getId());
        String novo = uniqueIds.garantir(c.getId(), p.getId());
        assertThat(novo).hasSize(36);
        assertThat(uniqueIds.semUniqueId(c.getId())).isEmpty();
    }

    private ClienteEntity cliente() {
        ClienteEntity c = new ClienteEntity();
        c.setNome("multibanco");
        c.setNomeUnidadeOrganizacional("multibanco" + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private PedestreEntity pedestre(ClienteEntity c) {
        PedestreEntity p = new PedestreEntity();
        p.setNome("Pedestre multibanco");
        p.setStatus(Status.ATIVO);
        p.setCliente(c);
        em.persist(p);
        return p;
    }

    private CorrespondenciaEntity correspondencia(ClienteEntity c, PedestreEntity p) {
        CorrespondenciaEntity e = new CorrespondenciaEntity();
        e.setCliente(c);
        e.setDestinatario(p);
        e.setTipo("Caixa");
        e.setDataRecebimento(LocalDateTime.now());
        em.persist(e);
        return e;
    }
}

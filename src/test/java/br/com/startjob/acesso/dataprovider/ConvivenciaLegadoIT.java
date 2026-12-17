package br.com.startjob.acesso.dataprovider;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.CorrespondenciaEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.CorrespondenciaRepository;
import br.com.startjob.acesso.dataprovider.repository.EmpresaRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Convivência com o legado no mesmo MySQL.
 *
 * <p>Roda contra um banco com o schema do legado (gerado pelo WildFly/Hibernate do ControleAcesso).
 * Só executa quando LEGADO_DB_URL está definida, por exemplo:
 * {@code LEGADO_DB_URL=jdbc:mysql://127.0.0.1:3399/legado LEGADO_DB_USER=root ./mvnw verify}.
 *
 * <p>Confere o que quebra se os dois sistemas gravarem juntos: o Liquibase não pode alterar o
 * schema do legado, o Hibernate valida as entidades contra ele, os IDs gerados pelos dois lados
 * não colidem e os valores gravados por um lado são lidos corretamente pelo outro.
 */
@SpringBootTest
@ActiveProfiles("test")
@EnabledIfEnvironmentVariable(named = "LEGADO_DB_URL", matches = "jdbc:mysql:.+")
class ConvivenciaLegadoIT {

    @DynamicPropertySource
    static void bancoDoLegado(DynamicPropertyRegistry registry) {
        String url = System.getenv("LEGADO_DB_URL");
        String user = System.getenv().getOrDefault("LEGADO_DB_USER", "root");
        String password = System.getenv().getOrDefault("LEGADO_DB_PASSWORD", "");
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> user);
        registry.add("spring.datasource.password", () -> password);
        registry.add("spring.datasource.driver-class-name", () -> "com.mysql.cj.jdbc.Driver");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.jpa.properties.hibernate.dialect", () -> "org.hibernate.dialect.MySQLDialect");
        registry.add("spring.liquibase.enabled", () -> "true");
        registry.add("spring.liquibase.url", () -> url);
        registry.add("spring.liquibase.user", () -> user);
        registry.add("spring.liquibase.password", () -> password);
    }

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ClienteRepository clienteRepository;
    @Autowired
    private PedestreRepository pedestreRepository;
    @Autowired
    private CorrespondenciaRepository correspondenciaRepository;
    @Autowired
    private EmpresaRepository empresaRepository;

    private final List<String> limpeza = new ArrayList<>();

    @AfterEach
    void limpar() {
        for (int i = limpeza.size() - 1; i >= 0; i--) {
            jdbc.update(limpeza.get(i));
        }
    }

    @Test
    void liquibaseSoRegistraAsMigracoesNoBancoDoLegado() {
        // Únicas exceções: o 014, o 027 e o 028 só alargam colunas de foto/arquivo/biometria que ainda forem
        // TINYBLOB, BLOB ou MEDIUMBLOB; o 029 e o 030 só alcançam um legado mais antigo (colunas que ele
        // ainda não tem e tipos de TB_REGRA que o legado atual já usa).
        Integer executadas = jdbc.queryForObject(
                "SELECT COUNT(*) FROM DATABASECHANGELOG WHERE EXECTYPE = 'EXECUTED' AND ID NOT LIKE '014-%' "
                        + "AND ID NOT LIKE '027-%' AND ID NOT LIKE '028-%' "
                        + "AND ID NOT LIKE '029-%' AND ID NOT LIKE '030-%'",
                Integer.class);
        assertThat(executadas).as("nenhuma migração pode ter alterado o schema do legado").isZero();
        Integer blobsPequenos = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() "
                        + "AND UPPER(table_name) IN ('TB_PEDESTRE', 'TB_DOCUMENTO', 'TB_CORRESPONDENCIA', "
                        + "'TB_AVISO_APP', 'TB_CADASTRO_EXTERNO', 'TB_BIOMETRIA') "
                        + "AND column_name IN ('FOTO', 'ARQUIVO', 'FOTO_VOLUME', 'IMAGEM', "
                        + "'PRIMEIRA_FOTO', 'SEGUNDA_FOTO', 'TERCEIRA_FOTO', 'TEMPLATE', 'SAMPLE') "
                        + "AND data_type IN ('tinyblob', 'blob', 'mediumblob')", Integer.class);
        assertThat(blobsPequenos).as("fotos e arquivos precisam caber (LONGBLOB)").isZero();
        Integer geradorDeIds = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
                        + "AND table_name = 'TB_ID_GENERATOR'", Integer.class);
        assertThat(geradorDeIds).isZero();
    }

    @Test
    void idsDoLegadoEDoNovoNaoColidem() {
        ClienteEntity cliente = novoCliente();

        long legado1 = inserirPedestreComoLegado(cliente.getId(), "Legado 1");
        PedestreEntity novo = pedestreRepository.saveAndFlush(novoPedestre(cliente, "Novo 1"));
        limpeza.add("DELETE FROM TB_PEDESTRE WHERE ID_PEDESTRE = " + novo.getId());
        long legado2 = inserirPedestreComoLegado(cliente.getId(), "Legado 2");

        assertThat(novo.getId()).isGreaterThan(legado1);
        assertThat(legado2).isGreaterThan(novo.getId());
    }

    @Test
    void correspondenciaUsaAMesmaSequenciaDoLegado() {
        ClienteEntity cliente = novoCliente();
        PedestreEntity destinatario = pedestreRepository.saveAndFlush(novoPedestre(cliente, "Morador"));
        limpeza.add("DELETE FROM TB_PEDESTRE WHERE ID_PEDESTRE = " + destinatario.getId());

        long legado1 = inserirCorrespondenciaComoLegado(cliente.getId(), destinatario.getId());
        CorrespondenciaEntity nova = new CorrespondenciaEntity();
        nova.setDestinatario(destinatario);
        nova.setCliente(cliente);
        nova = correspondenciaRepository.saveAndFlush(nova);
        limpeza.add("DELETE FROM TB_CORRESPONDENCIA WHERE id = " + nova.getId());
        long legado2 = inserirCorrespondenciaComoLegado(cliente.getId(), destinatario.getId());

        assertThat(nova.getId()).isGreaterThan(legado1);
        assertThat(legado2).isGreaterThan(nova.getId());
    }

    @Test
    void valoresGravadosPorUmLadoSaoLidosIgualPeloOutro() {
        ClienteEntity cliente = novoCliente();

        PedestreEntity novo = pedestreRepository.saveAndFlush(novoPedestre(cliente, "Removido nao"));
        limpeza.add("DELETE FROM TB_PEDESTRE WHERE ID_PEDESTRE = " + novo.getId());
        Boolean removido = jdbc.queryForObject(
                "SELECT REMOVIDO FROM TB_PEDESTRE WHERE ID_PEDESTRE = ?", Boolean.class, novo.getId());
        assertThat(removido).as("REMOVIDO é bit no legado").isFalse();
        String uniqueId = jdbc.queryForObject(
                "SELECT UNIQUE_ID FROM TB_PEDESTRE WHERE ID_PEDESTRE = ?", String.class, novo.getId());
        assertThat(UUID.fromString(uniqueId)).isEqualTo(novo.getUniqueId());

        // O legado grava o status da empresa como número (EnumType.ORDINAL): 1 = INATIVO.
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO TB_EMPRESA (DATA_ALTERACAO, DATA_CRIACAO, VERSAO, REMOVIDO, NOME, STATUS, ID_CLIENTE) "
                            + "VALUES (NOW(), NOW(), 0, 0, 'Empresa legado', 1, ?)", Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, cliente.getId());
            return ps;
        }, chave);
        long idEmpresa = chave.getKey().longValue();
        limpeza.add("DELETE FROM TB_EMPRESA WHERE ID_EMPRESA = " + idEmpresa);
        EmpresaEntity empresa = empresaRepository.findById(idEmpresa).orElseThrow();
        assertThat(empresa.getStatus()).isEqualTo(Status.INATIVO);
    }

    private ClienteEntity novoCliente() {
        ClienteEntity cliente = new ClienteEntity();
        cliente.setNome("Convivência " + UUID.randomUUID());
        cliente.setNomeUnidadeOrganizacional("conv-" + UUID.randomUUID());
        cliente.setStatus(Status.ATIVO);
        cliente = clienteRepository.saveAndFlush(cliente);
        limpeza.add("DELETE FROM TB_CLIENTE WHERE ID_CLIENTE = " + cliente.getId());
        return cliente;
    }

    private PedestreEntity novoPedestre(ClienteEntity cliente, String nome) {
        PedestreEntity pedestre = new PedestreEntity();
        pedestre.setNome(nome);
        pedestre.setStatus(Status.ATIVO);
        pedestre.setCliente(cliente);
        return pedestre;
    }

    /** Como o legado grava: ID por AUTO_INCREMENT. */
    private long inserirPedestreComoLegado(long idCliente, String nome) {
        GeneratedKeyHolder chave = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO TB_PEDESTRE (DATA_ALTERACAO, DATA_CRIACAO, VERSAO, REMOVIDO, NOME, ID_CLIENTE, UNIQUE_ID) "
                            + "VALUES (NOW(), NOW(), 0, 0, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, nome);
            ps.setLong(2, idCliente);
            ps.setString(3, UUID.randomUUID().toString());
            return ps;
        }, chave);
        long id = chave.getKey().longValue();
        limpeza.add("DELETE FROM TB_PEDESTRE WHERE ID_PEDESTRE = " + id);
        return id;
    }

    /** Como o Hibernate do legado faz no MySQL com @SequenceGenerator(allocationSize = 1). */
    private long inserirCorrespondenciaComoLegado(long idCliente, long idPedestre) {
        Long id = jdbc.queryForObject("SELECT next_val FROM SEQ_CORRESPONDENCIA FOR UPDATE", Long.class);
        jdbc.update("UPDATE SEQ_CORRESPONDENCIA SET next_val = ? WHERE next_val = ?", id + 1, id);
        jdbc.update("INSERT INTO TB_CORRESPONDENCIA (id, DATA_ALTERACAO, DATA_CRIACAO, VERSAO, REMOVIDO, ID_PEDESTRE, ID_CLIENTE) "
                + "VALUES (?, NOW(), NOW(), 0, 0, ?, ?)", id, idPedestre, idCliente);
        limpeza.add("DELETE FROM TB_CORRESPONDENCIA WHERE id = " + id);
        return id;
    }
}

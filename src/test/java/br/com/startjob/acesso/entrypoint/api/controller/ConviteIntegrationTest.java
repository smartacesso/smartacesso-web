package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreRegraEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ConviteIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSync;

    private ClienteEntity cliente;
    private EmpresaEntity empresa;
    private String tokenPorteiro;
    private String tokenResponsavel;

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Condomínio Convite");
        cliente.setNomeUnidadeOrganizacional("convite-" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        empresa = new EmpresaEntity();
        empresa.setNome("Apto 101");
        empresa.setCliente(cliente);
        empresa.setStatus(Status.ATIVO);
        em.persist(empresa);
        tokenPorteiro = token(usuario("porteiro", PerfilAcesso.PORTEIRO), "PORTEIRO");
        tokenResponsavel = token(usuario("resp", PerfilAcesso.RESPONSAVEL), "RESPONSAVEL");
        em.flush();
    }

    @Test
    @DisplayName("QR: cria visitante liberado no período, com a regra do convite, e lista como vigente")
    void conviteQr() throws Exception {
        LocalDateTime inicio = LocalDateTime.now().minusMinutes(5).truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime fim = inicio.plusHours(4);
        String criado = mockMvc.perform(post("/api/v1/convites").header("Authorization", "Bearer " + tokenPorteiro)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":" Ana Souza ","documento":"123","idEmpresa":%d,"inicio":"%s","fim":"%s","modo":"QR"}
                                """.formatted(empresa.getId(), inicio, fim)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nome").value("Ana Souza"))
                .andExpect(jsonPath("$.empresa").value("Apto 101"))
                .andExpect(jsonPath("$.linkFacial").doesNotExist())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Integer id = JsonPath.read(criado, "$.id");
        String qr = JsonPath.read(criado, "$.qrCode");
        assertThat(qr).isEqualTo(cliente.getId() + "_" + String.format("%05d", id % 100000));
        verify(desktopSync, times(1)).notificarSyncImediato(cliente.getId());

        em.flush();
        em.clear();
        PedestreEntity v = em.find(PedestreEntity.class, id.longValue());
        assertThat(v.getSempreLiberado()).isTrue();
        assertThat(v.getJustificativa()).isEqualTo("Convite");
        assertThat(v.getUniqueId()).isNotNull();
        List<PedestreRegraEntity> vinculos = em.createQuery(
                        "select pr from PedestreRegraEntity pr join fetch pr.regra where pr.pedestre.id = :p",
                        PedestreRegraEntity.class)
                .setParameter("p", id.longValue()).getResultList();
        assertThat(vinculos).hasSize(1);
        assertThat(vinculos.getFirst().getRegra().getNome()).isEqualTo("Convite de visitante");

        mockMvc.perform(get("/api/v1/convites").header("Authorization", "Bearer " + tokenPorteiro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id));
    }

    @Test
    @DisplayName("FACE: grava o link de pré-cadastro do legado; reaproveita a regra; futuro não fica liberado")
    void conviteFacial() throws Exception {
        LocalDateTime inicio = LocalDateTime.now().plusDays(1).truncatedTo(ChronoUnit.SECONDS);
        String criado = mockMvc.perform(post("/api/v1/convites").header("Authorization", "Bearer " + tokenPorteiro)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Bruno\",\"inicio\":\"%s\",\"fim\":\"%s\",\"modo\":\"FACE\"}"
                                .formatted(inicio, inicio.plusHours(2))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Integer id = JsonPath.read(criado, "$.id");
        String link = JsonPath.read(criado, "$.linkFacial");
        assertThat(link).contains("cadastroFacialPorLink.xhtml?cliente=" + cliente.getId() + "&idPedestre=" + id
                + "&token=");

        em.flush();
        em.clear();
        assertThat(em.find(PedestreEntity.class, id.longValue()).getSempreLiberado()).isNull();
        CadastroExternoEntity ce = em.createQuery(
                        "select c from CadastroExternoEntity c where c.pedestre.id = :p", CadastroExternoEntity.class)
                .setParameter("p", id.longValue()).getSingleResult();
        assertThat(ce.getTipo()).isEqualTo(TipoCadastroExterno.FACIAL_LINK_PRECADASTRO);
        assertThat(ce.getStatusCadastroExterno()).isEqualTo(StatusCadastroExterno.AGUARDANDO_CADASTRO);
        assertThat(link).endsWith("&token=" + ce.getToken());

        mockMvc.perform(post("/api/v1/convites").header("Authorization", "Bearer " + tokenPorteiro)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nome\":\"Carla\",\"inicio\":\"%s\",\"fim\":\"%s\"}"
                                .formatted(inicio, inicio.plusHours(1))))
                .andExpect(status().isOk());
        em.flush();
        Long regras = em.createQuery("select count(r) from RegraEntity r where r.cliente.id = :c and r.nome = :n",
                        Long.class)
                .setParameter("c", cliente.getId()).setParameter("n", "Convite de visitante").getSingleResult();
        assertThat(regras).isEqualTo(1L);
    }

    @Test
    @DisplayName("Recusa período invertido, vencido, empresa de outro cliente e perfil sem permissão")
    void validacoes() throws Exception {
        LocalDateTime agora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        String corpo = "{\"nome\":\"X\",\"inicio\":\"%s\",\"fim\":\"%s\"%s}";
        mockMvc.perform(post("/api/v1/convites").header("Authorization", "Bearer " + tokenPorteiro)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.formatted(agora.plusHours(2), agora.plusHours(1), "")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/convites").header("Authorization", "Bearer " + tokenPorteiro)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.formatted(agora.minusHours(3), agora.minusHours(1), "")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/convites").header("Authorization", "Bearer " + tokenPorteiro)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.formatted(agora, agora.plusHours(1), ",\"idEmpresa\":999999")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/convites").header("Authorization", "Bearer " + tokenResponsavel))
                .andExpect(status().isBadRequest());
    }

    private UsuarioEntity usuario(String nome, PerfilAcesso perfil) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNome(nome);
        u.setLogin(nome + ".convite." + System.nanoTime());
        u.setSenha("HASH");
        u.setStatus(Status.ATIVO);
        u.setPerfil(perfil);
        u.setCliente(cliente);
        em.persist(u);
        return u;
    }

    private String token(UsuarioEntity u, String perfil) {
        return jwtService.generate(u.getId(), cliente.getNomeUnidadeOrganizacional(), perfil);
    }
}

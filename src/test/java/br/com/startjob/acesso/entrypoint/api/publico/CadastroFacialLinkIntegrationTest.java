package br.com.startjob.acesso.entrypoint.api.publico;

import br.com.startjob.acesso.core.domain.desktop.ResultadoSyncDesktop;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@TestPropertySource(properties = "smartacesso.legado.url-publica=https://painel.exemplo/")
class CadastroFacialLinkIntegrationTest {

    private static final String FOTO = Base64.getEncoder().encodeToString(new byte[]{(byte) 0xFF, (byte) 0xD8, 1, 2});

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @MockitoBean
    private DesktopSyncGateway desktopSync;

    private ClienteEntity cliente;
    private EmpresaEntity apto;
    private long token;

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Condomínio Link");
        cliente.setNomeUnidadeOrganizacional("link" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        apto = new EmpresaEntity();
        apto.setNome("Apto 12");
        apto.setStatus(Status.ATIVO);
        apto.setCliente(cliente);
        em.persist(apto);
        token = System.currentTimeMillis() + 86_400_000L;
        when(desktopSync.notificarCadastroAguardandoFacial(any(), anyBoolean(), anyBoolean()))
                .thenReturn(ResultadoSyncDesktop.ok());
    }

    @Test
    @DisplayName("Convite: abre, confere CPF novo, cadastra visitante com a regra padrão e usa o link")
    void convite() throws Exception {
        CadastroExternoEntity link = link(TipoCadastroExterno.FACIAL_LINK_CONVITE, null);
        mockMvc.perform(get("/api/v1/public/cadastro-facial").param("cliente", id()).param("token", String.valueOf(token))
                        .param("idEmpresa", String.valueOf(apto.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modo").value("CONVITE"))
                .andExpect(jsonPath("$.empresa").value("Apto 12"))
                .andExpect(jsonPath("$.nomeCliente").value("Condomínio Link"));
        postar("/cpf", "{\"cliente\":" + id() + ",\"token\":" + token + ",\"cpf\":\"529.982.247-25\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cadastrado").value(false));
        postar("/enviar", "{\"cliente\":" + id() + ",\"token\":" + token + ",\"idEmpresa\":" + apto.getId()
                + ",\"cpf\":\"529.982.247-25\",\"nome\":\"Maria Visitante\",\"fotoBase64\":\"data:image/jpeg;base64,"
                + FOTO + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fotoNasCameras").value(true));
        em.flush();
        em.clear();
        PedestreEntity maria = em.createQuery("select p from PedestreEntity p left join fetch p.regras "
                        + "where p.cpf = '52998224725' and p.cliente.id = :c", PedestreEntity.class)
                .setParameter("c", cliente.getId()).getSingleResult();
        assertThat(maria.getTipo()).isEqualTo(TipoPedestre.VISITANTE);
        assertThat(maria.getFoto()).isNotEmpty();
        assertThat(maria.getEmpresaVisitadaRef().getId()).isEqualTo(apto.getId());
        assertThat(maria.getRegras()).hasSize(1);
        CadastroExternoEntity usado = em.find(CadastroExternoEntity.class, link.getId());
        assertThat(usado.getStatusCadastroExterno()).isEqualTo(StatusCadastroExterno.CADASTRADO);
        assertThat(usado.getToken()).isNull();
        // Link já usado não abre mais.
        mockMvc.perform(get("/api/v1/public/cadastro-facial").param("cliente", id()).param("token", String.valueOf(token)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Convite: CPF de colaborador é recusado; empresa diferente da do link é recusada")
    void recusas() throws Exception {
        link(TipoCadastroExterno.FACIAL_LINK_CONVITE, null);
        PedestreEntity colaborador = pessoa("Colaborador", "52998224725", TipoPedestre.PEDESTRE);
        assertThat(colaborador.getId()).isNotNull();
        postar("/cpf", "{\"cliente\":" + id() + ",\"token\":" + token + ",\"cpf\":\"52998224725\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("colaborador")));
        mockMvc.perform(get("/api/v1/public/cadastro-facial").param("cliente", id()).param("token", String.valueOf(token))
                        .param("idEmpresa", "999999"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/public/cadastro-facial").param("cliente", id())
                        .param("token", String.valueOf(System.currentTimeMillis() - 1000)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Pré-cadastro: grava a foto; sem confirmação da estação o link continua valendo")
    void precadastro() throws Exception {
        PedestreEntity ana = pessoa("Ana Souza", "11144477735", TipoPedestre.PEDESTRE);
        CadastroExternoEntity link = link(TipoCadastroExterno.FACIAL_LINK_PRECADASTRO, ana);
        mockMvc.perform(get("/api/v1/public/cadastro-facial").param("cliente", id()).param("token", String.valueOf(token))
                        .param("idPedestre", String.valueOf(ana.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modo").value("PRECADASTRO"))
                .andExpect(jsonPath("$.nome").value("Ana Souza"));
        when(desktopSync.notificarCadastroAguardandoFacial(any(), anyBoolean(), anyBoolean()))
                .thenReturn(ResultadoSyncDesktop.falha("FotoErro"));
        postar("/enviar", "{\"cliente\":" + id() + ",\"token\":" + token + ",\"idPedestre\":" + ana.getId()
                + ",\"fotoBase64\":\"" + FOTO + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fotoNasCameras").value(false));
        em.flush();
        em.clear();
        assertThat(em.find(PedestreEntity.class, ana.getId()).getFoto()).isNotEmpty();
        assertThat(em.find(CadastroExternoEntity.class, link.getId()).getStatusCadastroExterno())
                .isEqualTo(StatusCadastroExterno.AGUARDANDO_CADASTRO);
    }

    @Test
    @DisplayName("Link antigo /cadastroFacialPorLink.xhtml redireciona ao painel com os mesmos parâmetros")
    void linkAntigo() throws Exception {
        mockMvc.perform(get("/cadastroFacialPorLink.xhtml?cliente=1&idPedestre=2&token=3"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location",
                        "https://painel.exemplo/cadastroFacialPorLink.xhtml?cliente=1&idPedestre=2&token=3"));
        mockMvc.perform(get("/cadastroAutoatendimento.xhtml?cliente=1&token=3"))
                .andExpect(status().isFound());
    }

    private ResultActions postar(String caminho, String corpo) throws Exception {
        return mockMvc.perform(post("/api/v1/public/cadastro-facial" + caminho)
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private String id() {
        return String.valueOf(cliente.getId());
    }

    private PedestreEntity pessoa(String nome, String cpf, TipoPedestre tipo) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setCpf(cpf);
        p.setStatus(Status.ATIVO);
        p.setTipo(tipo);
        p.setCliente(cliente);
        em.persist(p);
        return p;
    }

    private CadastroExternoEntity link(TipoCadastroExterno tipo, PedestreEntity pessoa) {
        CadastroExternoEntity c = new CadastroExternoEntity();
        c.setCliente(cliente);
        c.setEmpresa(tipo == TipoCadastroExterno.FACIAL_LINK_CONVITE ? apto : null);
        c.setPedestre(pessoa);
        c.setTipo(tipo);
        c.setToken(token);
        c.setStatusCadastroExterno(StatusCadastroExterno.AGUARDANDO_CADASTRO);
        em.persist(c);
        em.flush();
        return c;
    }
}

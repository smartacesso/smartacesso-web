package br.com.startjob.acesso.entrypoint.api.etapa5;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.dataprovider.entity.AcessoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoSaudeEntity;
import br.com.startjob.acesso.dataprovider.entity.ParametroEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AlertasImportacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    private ClienteEntity cliente;
    private EmpresaEntity empresa;
    private String token;

    @BeforeEach
    void dados() {
        cliente = new ClienteEntity();
        cliente.setNome("Etapa 5");
        cliente.setNomeUnidadeOrganizacional("e5" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        empresa = new EmpresaEntity();
        empresa.setNome("Apto 101");
        empresa.setStatus(Status.ATIVO);
        empresa.setCliente(cliente);
        em.persist(empresa);
        UsuarioEntity u = new UsuarioEntity();
        u.setNome("admin");
        u.setLogin("admin.e5." + System.nanoTime());
        u.setSenha("HASH");
        u.setStatus(Status.ATIVO);
        u.setPerfil(PerfilAcesso.ADMINISTRADOR);
        u.setCliente(cliente);
        em.persist(u);
        em.flush();
        token = jwtService.generate(u.getId(), cliente.getNomeUnidadeOrganizacional(), "ADMINISTRADOR");
    }

    @Test
    @DisplayName("Alertas: estação sem sinal, relógio errado e permanência acima do limite, com o link da tela")
    void alertas() throws Exception {
        estacao(1L, "Portaria", LocalDateTime.now().minusHours(2), 0L);
        estacao(2L, "Garagem", LocalDateTime.now().minusSeconds(20), 600L);
        ParametroEntity limite = new ParametroEntity();
        limite.setNome("minutosAlertaPermanencia");
        limite.setValor("30");
        limite.setCliente(cliente);
        em.persist(limite);
        PedestreEntity ana = pessoa("Ana", null);
        AcessoEntity a = new AcessoEntity();
        a.setCliente(cliente);
        a.setPedestre(ana);
        a.setData(LocalDateTime.now().minusHours(2));
        a.setTipo("ATIVO");
        a.setSentido("ENTRADA");
        em.persist(a);
        em.flush();

        mockMvc.perform(get("/api/v1/alertas").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].titulo", hasItem("Portaria sem sinal")))
                .andExpect(jsonPath("$[*].titulo", hasItem("Relógio errado em Garagem")))
                .andExpect(jsonPath("$[*].tipo", hasItem("PERMANENCIA")))
                .andExpect(jsonPath("$[?(@.tipo=='PERMANENCIA')].detalhe", hasItem(containsString("Ana"))))
                .andExpect(jsonPath("$[0].severidade").value("ALTA"));
        mockMvc.perform(get("/api/v1/alertas")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Importação: prévia linha a linha, grava só as válidas e não apaga campo vazio")
    void importacao() throws Exception {
        PedestreEntity existente = pessoa("Antigo", "52998224725");
        existente.setEmail("antigo@x.com");
        existente.setCodigoCartaoAcesso("000777");
        em.flush();
        String csv = "Nome;CPF;Matrícula;Cartão;E-mail;Empresa;Tipo\n"
                + "Maria Nova;111.444.777-35;10;123;maria@x.com;apto 101;Pedestre\n"
                + "Antigo Atualizado;529.982.247-25;;;;;\n"
                + "Sem Empresa;;;;;Apto 999;\n"
                + ";;;;;;\n"
                + "Cartao Repetido;;;777;;;Visitante\n"
                + "\"Silva, João\";123.456.789-00;;;email-ruim;;\n";
        MockMultipartFile arquivo = new MockMultipartFile("arquivo", "pessoas.csv", "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/pedestres/importacao/previa").file(arquivo)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.criar").value(1))
                .andExpect(jsonPath("$.atualizar").value(1))
                .andExpect(jsonPath("$.erros").value(3))
                .andExpect(jsonPath("$.linhas[2].erros[0]").value("Empresa \"Apto 999\" não encontrada."))
                .andExpect(jsonPath("$.linhas[3].erros[0]").value(containsString("Cartão 777 já está em uso")))
                .andExpect(jsonPath("$.linhas[4].nome").value("Silva, João"))
                .andExpect(jsonPath("$.linhas[4].erros", hasItem("CPF inválido.")))
                .andExpect(jsonPath("$.importado").value(false));
        verify(desktopSyncGateway, never()).notificarSyncImediato(cliente.getId());

        mockMvc.perform(multipart("/api/v1/pedestres/importacao").file(arquivo)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importado").value(true))
                .andExpect(jsonPath("$.criar").value(1));
        verify(desktopSyncGateway).notificarSyncImediato(cliente.getId());
        em.clear();
        PedestreEntity maria = em.createQuery("select p from PedestreEntity p where p.cpf = '11144477735'",
                PedestreEntity.class).getSingleResult();
        assertThat(maria.getNome()).isEqualTo("MARIA NOVA");
        assertThat(maria.getEmpresa().getId()).isEqualTo(empresa.getId());
        assertThat(maria.getCodigoCartaoAcesso()).isEqualTo("123");
        PedestreEntity antigo = em.find(PedestreEntity.class, existente.getId());
        assertThat(antigo.getNome()).isEqualTo("ANTIGO ATUALIZADO");
        assertThat(antigo.getEmail()).isEqualTo("antigo@x.com");

        mockMvc.perform(multipart("/api/v1/pedestres/importacao/previa")
                        .file(new MockMultipartFile("arquivo", "x.csv", "text/csv", "CPF\n1".getBytes()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/pedestres/importacao/modelo").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Importação pela estação: Base64 do desktop, resumo no formato do legado")
    void importacaoEstacao() throws Exception {
        String csv = "nome,cpf\nJosé,111.444.777-35\n,\n";
        String tokenEstacao = jwtService.generateEstacaoToken(4L, cliente.getId(), "Portaria", "portaria");
        mockMvc.perform(post("/restful-services/access/pedestres/importar")
                        .contentType("application/json")
                        .content("{\"conteudoBase64\":\"" + Base64.getEncoder().encodeToString(
                                csv.getBytes(StandardCharsets.UTF_8)) + "\",\"separador\":\";\"}")
                        .header("Authorization", "Bearer " + tokenEstacao))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.message").value("Importação concluída: 1 criada(s), 0 atualizada(s)."));
    }

    private void estacao(Long id, String nome, LocalDateTime batimento, Long desvio) {
        EstacaoSaudeEntity e = new EstacaoSaudeEntity();
        e.setCliente(cliente);
        e.setIdEstacao(id);
        e.setNomeEstacao(nome);
        e.setDataBatimento(batimento);
        e.setCoreOnline(true);
        e.setTopdataOnline(true);
        e.setDesvioRelogioSeg(desvio);
        em.persist(e);
    }

    private PedestreEntity pessoa(String nome, String cpf) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setCpf(cpf);
        p.setStatus(Status.ATIVO);
        p.setTipo(TipoPedestre.PEDESTRE);
        p.setCliente(cliente);
        em.persist(p);
        return p;
    }
}

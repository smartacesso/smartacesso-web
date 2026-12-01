package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.ParametroEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.repository.CadastroExternoRepository;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.EmpresaRepository;
import br.com.startjob.acesso.dataprovider.repository.ParametroRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AprovacaoTotemPublicIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private CadastroExternoRepository cadastroExternoRepository;

    @Autowired
    private PedestreRepository pedestreRepository;

    @Autowired
    private ParametroRepository parametroRepository;

    @Autowired
    private EntityManager entityManager;

    private ClienteEntity clienteA;
    private ClienteEntity clienteB;
    private EmpresaEntity empresaA;

    @BeforeEach
    void setUp() {
        clienteA = new ClienteEntity();
        clienteA.setNome("Condomínio Público A");
        clienteA.setNomeUnidadeOrganizacional("totem-publico-a");
        clienteA.setStatus(Status.ATIVO);
        clienteA = clienteRepository.save(clienteA);

        clienteB = new ClienteEntity();
        clienteB.setNome("Condomínio Público B");
        clienteB.setNomeUnidadeOrganizacional("totem-publico-b");
        clienteB.setStatus(Status.ATIVO);
        clienteB = clienteRepository.save(clienteB);

        empresaA = new EmpresaEntity();
        empresaA.setNome("Empresa Visitada Alfa");
        empresaA.setStatus(Status.ATIVO);
        empresaA.setCliente(clienteA);
        empresaA = empresaRepository.save(empresaA);
    }

    @Test
    @DisplayName("GET /api/v1/public/aprovacoes-totem deve responder 200 OK sem Authorization quando cliente e token forem válidos")
    void deveConsultarSolicitacaoPendenteSemAuthorization() throws Exception {
        long tokenValido = System.currentTimeMillis() + 3_600_000L;
        byte[] foto = new byte[]{11, 22, 33, 44};
        String fotoBase64 = Base64.getEncoder().encodeToString(foto);

        CadastroExternoEntity solicitacao = salvarCadastro(
                clienteA, empresaA,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                tokenValido,
                "12345678901", "Visitante Link Público", "Visita agendada", foto, false
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get("/api/v1/public/aprovacoes-totem")
                        .param("cliente", String.valueOf(clienteA.getId()))
                        .param("token", String.valueOf(tokenValido)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(solicitacao.getId()))
                .andExpect(jsonPath("$.nomeVisitante").value("Visitante Link Público"))
                .andExpect(jsonPath("$.cpfVisitante").value("12345678901"))
                .andExpect(jsonPath("$.nomeEmpresa").value("Empresa Visitada Alfa"))
                .andExpect(jsonPath("$.observacaoTotem").value("Visita agendada"))
                .andExpect(jsonPath("$.dataCriacao").exists())
                .andExpect(jsonPath("$.fotoBase64").value(fotoBase64))
                .andExpect(jsonPath("$.possuiFoto").value(true))
                .andExpect(jsonPath("$.token").doesNotExist());
    }

    @Test
    @DisplayName("GET /api/v1/public/aprovacoes-totem deve retornar 400 BUSINESS_ERROR quando token estiver expirado")
    void deveRetornar400QuandoTokenExpirado() throws Exception {
        long tokenExpirado = System.currentTimeMillis() - 60_000L;

        salvarCadastro(
                clienteA, empresaA,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                tokenExpirado,
                "12345678901", "Visitante Token Expirado", null, null, false
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get("/api/v1/public/aprovacoes-totem")
                        .param("cliente", String.valueOf(clienteA.getId()))
                        .param("token", String.valueOf(tokenExpirado)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Link expirado ou solicitação já decidida."));
    }

    @Test
    @DisplayName("GET /api/v1/public/aprovacoes-totem deve retornar 400 BUSINESS_ERROR quando cliente for incorreto")
    void deveRetornar400QuandoClienteIncorreto() throws Exception {
        long tokenValido = System.currentTimeMillis() + 3_600_000L;

        salvarCadastro(
                clienteA, empresaA,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                tokenValido,
                "12345678901", "Visitante Cliente A", null, null, false
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get("/api/v1/public/aprovacoes-totem")
                        .param("cliente", String.valueOf(clienteB.getId()))
                        .param("token", String.valueOf(tokenValido)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Link expirado ou solicitação já decidida."));
    }

    @Test
    @DisplayName("GET /api/v1/public/aprovacoes-totem deve retornar 400 BUSINESS_ERROR quando solicitação já foi aprovada ou recusada")
    void deveRetornar400QuandoSolicitacaoJaDecidida() throws Exception {
        long tokenAprovada = System.currentTimeMillis() + 3_600_001L;
        long tokenRecusada = System.currentTimeMillis() + 3_600_002L;

        salvarCadastro(
                clienteA, empresaA,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.APROVADO,
                tokenAprovada,
                "11122233344", "Visitante Já Aprovado", null, null, false
        );
        salvarCadastro(
                clienteA, empresaA,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.RECUSADO,
                tokenRecusada,
                "22233344455", "Visitante Já Recusado", null, null, false
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(get("/api/v1/public/aprovacoes-totem")
                        .param("cliente", String.valueOf(clienteA.getId()))
                        .param("token", String.valueOf(tokenAprovada)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Link expirado ou solicitação já decidida."));

        mockMvc.perform(get("/api/v1/public/aprovacoes-totem")
                        .param("cliente", String.valueOf(clienteA.getId()))
                        .param("token", String.valueOf(tokenRecusada)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Link expirado ou solicitação já decidida."));
    }

    @Test
    @DisplayName("POST /api/v1/public/aprovacoes-totem/aprovar deve aprovar E2E sem Authorization, criar visitante, limpar token e rejeitar segunda tentativa")
    void deveAprovarSolicitacaoPublicaE2ESemAuthorizationERejeitarReusoDoLink() throws Exception {
        long tokenValido = System.currentTimeMillis() + 3_600_000L;
        byte[] foto = new byte[]{10, 20, 30, 40};

        CadastroExternoEntity solicitacao = salvarCadastro(
                clienteA, empresaA,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                tokenValido,
                "32165498701", "Visitante Aprovado Público", "Reunião comercial", foto, false
        );

        entityManager.flush();
        entityManager.clear();

        String payload = """
                {
                    "cliente": %d,
                    "token": %d
                }
                """.formatted(clienteA.getId(), tokenValido);

        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/aprovar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO"))
                .andExpect(jsonPath("$.mensagem").value("Visitante aprovado e liberado com sucesso."))
                .andExpect(jsonPath("$.idSolicitacao").value(solicitacao.getId()))
                .andExpect(jsonPath("$.idPedestre").isNumber())
                .andExpect(jsonPath("$.nomeVisitante").value("Visitante Aprovado Público"))
                .andExpect(jsonPath("$.cpfVisitante").value("32165498701"))
                .andExpect(jsonPath("$.idEmpresa").value(empresaA.getId()))
                .andExpect(jsonPath("$.nomeEmpresa").value("Empresa Visitada Alfa"));

        entityManager.flush();
        entityManager.clear();

        CadastroExternoEntity atualizada = cadastroExternoRepository.findByIdComplete(solicitacao.getId()).orElseThrow();
        assertEquals(StatusCadastroExterno.APROVADO, atualizada.getStatusCadastroExterno());
        assertNull(atualizada.getToken());
        assertNotNull(atualizada.getDataDecisao());
        assertNotNull(atualizada.getDataCadastroDaFace());
        assertNotNull(atualizada.getPedestre());

        List<PedestreEntity> pedestres = pedestreRepository.findByCpfAndClienteComplete("32165498701", clienteA.getId());
        assertEquals(1, pedestres.size());
        PedestreEntity visitante = pedestres.get(0);
        assertEquals(TipoPedestre.VISITANTE, visitante.getTipo());
        assertEquals(Status.ATIVO, visitante.getStatus());
        assertEquals("32165498701", visitante.getCodigoCartaoAcesso());
        assertEquals("Empresa Visitada Alfa", visitante.getEmpresaVisitada());
        assertEquals(empresaA.getId(), visitante.getEmpresaVisitadaRef().getId());
        assertNull(visitante.getUsuario());
        assertArrayEquals(foto, visitante.getFoto());
        assertFalse(visitante.getRegras().isEmpty());
        assertEquals(1L, visitante.getRegras().get(0).getQtdeDeCreditos());
        assertEquals(1L, visitante.getRegras().get(0).getQtdeTotalDeCreditos());

        // Segunda tentativa com o mesmo link deve falhar com 400 BUSINESS_ERROR
        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/aprovar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Link expirado ou solicitação já decidida."));
    }

    @Test
    @DisplayName("POST /api/v1/public/aprovacoes-totem/aprovar deve manter solicitação pendente com [Facial pendente] quando ENVIO_FACIAL=true e desktop offline")
    void deveManterPendenteNaAprovacaoPublicaQuandoEnvioFacialFalhar() throws Exception {
        long tokenValido = System.currentTimeMillis() + 3_600_000L;

        ParametroEntity paramFacial = new ParametroEntity();
        paramFacial.setCliente(clienteA);
        paramFacial.setNome(ParametroCatalogo.ENVIO_FACIAL.getNomePersistido());
        paramFacial.setValor("true");
        paramFacial.setRemovido(false);
        parametroRepository.save(paramFacial);

        CadastroExternoEntity solicitacao = salvarCadastro(
                clienteA, empresaA,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                tokenValido,
                "65498732100", "Visitante Facial Público", "Acesso auditório", new byte[]{5, 6, 7}, false
        );

        entityManager.flush();
        entityManager.clear();

        String payload = """
                {
                    "cliente": %d,
                    "token": %d
                }
                """.formatted(clienteA.getId(), tokenValido);

        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/aprovar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDENTE_FACIAL"))
                .andExpect(jsonPath("$.mensagem").value("Visitante gravado, mas o envio facial falhou. A solicitação permanece pendente."))
                .andExpect(jsonPath("$.idSolicitacao").value(solicitacao.getId()))
                .andExpect(jsonPath("$.idPedestre").isNumber())
                .andExpect(jsonPath("$.cpfVisitante").value("65498732100"));

        entityManager.flush();
        entityManager.clear();

        CadastroExternoEntity atualizada = cadastroExternoRepository.findByIdComplete(solicitacao.getId()).orElseThrow();
        assertEquals(StatusCadastroExterno.AGUARDANDO_APROVACAO, atualizada.getStatusCadastroExterno());
        assertNotNull(atualizada.getPedestre());
        assertEquals(tokenValido, atualizada.getToken());
        assertTrue(atualizada.getObservacaoTotem().contains("[Facial pendente] Falha ao enviar aos equipamentos faciais — tente aprovar novamente."));
    }

    @Test
    @DisplayName("POST /api/v1/public/aprovacoes-totem/recusar deve recusar E2E sem Authorization, gravar motivo/dataDecisao, limpar token, não criar Pedestre e rejeitar segunda tentativa")
    void deveRecusarSolicitacaoPublicaE2ESemAuthorizationERejeitarReusoDoLink() throws Exception {
        long tokenValido = System.currentTimeMillis() + 3_600_000L;

        CadastroExternoEntity solicitacao = salvarCadastro(
                clienteA, empresaA,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                tokenValido,
                "74185296300", "Visitante Recusado Público", "Entrega sem aviso", new byte[]{1, 2, 3}, false
        );

        entityManager.flush();
        entityManager.clear();

        String payload = """
                {
                    "cliente": %d,
                    "token": %d,
                    "motivoRecusa": "  Visita não autorizada pela recepção.  "
                }
                """.formatted(clienteA.getId(), tokenValido);

        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/recusar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECUSADO"))
                .andExpect(jsonPath("$.mensagem").value("Solicitação recusada."))
                .andExpect(jsonPath("$.idSolicitacao").value(solicitacao.getId()))
                .andExpect(jsonPath("$.idPedestre").doesNotExist())
                .andExpect(jsonPath("$.nomeVisitante").value("Visitante Recusado Público"))
                .andExpect(jsonPath("$.cpfVisitante").value("74185296300"))
                .andExpect(jsonPath("$.idEmpresa").value(empresaA.getId()))
                .andExpect(jsonPath("$.nomeEmpresa").value("Empresa Visitada Alfa"));

        entityManager.flush();
        entityManager.clear();

        CadastroExternoEntity atualizada = cadastroExternoRepository.findByIdComplete(solicitacao.getId()).orElseThrow();
        assertEquals(StatusCadastroExterno.RECUSADO, atualizada.getStatusCadastroExterno());
        assertEquals("Visita não autorizada pela recepção.", atualizada.getMotivoRecusa());
        assertNotNull(atualizada.getDataDecisao());
        assertNull(atualizada.getToken());
        assertNull(atualizada.getPedestre());

        List<PedestreEntity> pedestres = pedestreRepository.findByCpfAndClienteComplete("74185296300", clienteA.getId());
        assertTrue(pedestres.isEmpty());

        // Segunda tentativa com o mesmo link deve falhar com 400 BUSINESS_ERROR
        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/recusar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Link expirado ou solicitação já decidida."));
    }

    private CadastroExternoEntity salvarCadastro(
            ClienteEntity cliente,
            EmpresaEntity empresa,
            TipoCadastroExterno tipo,
            StatusCadastroExterno status,
            Long token,
            String cpf,
            String nome,
            String observacao,
            byte[] foto,
            boolean removido
    ) {
        CadastroExternoEntity entity = new CadastroExternoEntity();
        entity.setCliente(cliente);
        entity.setEmpresa(empresa);
        entity.setTipo(tipo);
        entity.setStatusCadastroExterno(status);
        entity.setToken(token);
        entity.setCpfVisitante(cpf);
        entity.setNomeVisitante(nome);
        entity.setObservacaoTotem(observacao);
        entity.setPrimeiraFoto(foto);
        entity.setRemovido(removido);
        return cadastroExternoRepository.save(entity);
    }
}

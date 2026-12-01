package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.repository.CadastroExternoRepository;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.EmpresaRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Base64;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

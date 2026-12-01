package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.dataprovider.repository.CadastroExternoRepository;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.EmpresaRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import br.com.startjob.acesso.dataprovider.repository.UsuarioRepository;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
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

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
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
class TotemVisitanteIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private PedestreRepository pedestreRepository;

    @Autowired
    private CadastroExternoRepository cadastroExternoRepository;

    @Autowired
    private JwtService jwtService;

    private ClienteEntity cliente;
    private EmpresaEntity empresaAutomatica;
    private EmpresaEntity empresaAprovacao;
    private String jwtToken;
    private String fotoBase64Valida;

    @BeforeEach
    void setUp() throws Exception {
        cliente = new ClienteEntity();
        cliente.setNome("Condomínio Totem");
        cliente.setNomeUnidadeOrganizacional("totem-test");
        cliente.setStatus(Status.ATIVO);
        cliente = clienteRepository.save(cliente);

        UsuarioEntity usuario = new UsuarioEntity();
        usuario.setNome("Operador Totem");
        usuario.setLogin("operador.totem");
        usuario.setSenha("hash-teste");
        usuario.setStatus(Status.ATIVO);
        usuario.setPerfil(PerfilAcesso.ADMINISTRADOR);
        usuario.setCliente(cliente);
        usuario = usuarioRepository.save(usuario);

        jwtToken = jwtService.generate(usuario.getId(), cliente.getNomeUnidadeOrganizacional(), usuario.getPerfil().name());

        empresaAutomatica = new EmpresaEntity();
        empresaAutomatica.setNome("Alfa Auto");
        empresaAutomatica.setStatus(Status.ATIVO);
        empresaAutomatica.setAutoAtendimentoLiberado(true);
        empresaAutomatica.setCliente(cliente);
        empresaAutomatica = empresaRepository.save(empresaAutomatica);

        empresaAprovacao = new EmpresaEntity();
        empresaAprovacao.setNome("Beta Aprovacao");
        empresaAprovacao.setCelular("11988887777");
        empresaAprovacao.setStatus(Status.ATIVO);
        empresaAprovacao.setAutoAtendimentoLiberado(false);
        empresaAprovacao.setCliente(cliente);
        empresaAprovacao = empresaRepository.save(empresaAprovacao);

        BufferedImage img = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", bos);
        fotoBase64Valida = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bos.toByteArray());
    }

    @Test
    @DisplayName("Fluxo completo: listar empresas, cadastrar visitante automático e verificar CPF recorrente")
    void fluxoCompletoVisitanteAutomatico() throws Exception {
        mockMvc.perform(get("/api/v1/totem-visitantes/empresas")
                        .header("Authorization", "Bearer " + jwtToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].nome").value("Alfa Auto"))
                .andExpect(jsonPath("$[0].autoAtendimentoLiberado").value(true))
                .andExpect(jsonPath("$[1].nome").value("Beta Aprovacao"))
                .andExpect(jsonPath("$[1].autoAtendimentoLiberado").value(false));

        mockMvc.perform(get("/api/v1/totem-visitantes/verificar-cpf")
                        .header("Authorization", "Bearer " + jwtToken)
                        .param("cpf", "123.456.789-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.existe").value(false))
                .andExpect(jsonPath("$.visitante").value(false));

        String payload = """
                {
                    "cpf": "123.456.789-01",
                    "nome": "Visitante Totem",
                    "idEmpresa": %d,
                    "observacoes": "Visita técnica",
                    "fotoBase64": "%s"
                }
                """.formatted(empresaAutomatica.getId(), fotoBase64Valida);

        mockMvc.perform(post("/api/v1/totem-visitantes")
                        .header("Authorization", "Bearer " + jwtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO_AUTOMATICAMENTE"))
                .andExpect(jsonPath("$.mensagem").value("Cadastro concluído com sucesso!"))
                .andExpect(jsonPath("$.idPedestre").isNumber())
                .andExpect(jsonPath("$.idSolicitacao").doesNotExist())
                .andExpect(jsonPath("$.cpf").value("12345678901"))
                .andExpect(jsonPath("$.nome").value("Visitante Totem"));

        List<PedestreEntity> encontrados = pedestreRepository.findByCpfAndClienteComplete("12345678901", cliente.getId());
        assertEquals(1, encontrados.size());
        PedestreEntity salvo = encontrados.get(0);
        assertEquals(TipoPedestre.VISITANTE, salvo.getTipo());
        assertEquals("Alfa Auto", salvo.getEmpresaVisitada());
        assertNotNull(salvo.getEmpresaVisitadaRef());
        assertEquals(empresaAutomatica.getId(), salvo.getEmpresaVisitadaRef().getId());
        assertNotNull(salvo.getFoto());
        assertEquals(1, salvo.getRegras().size());
        assertEquals(1L, salvo.getRegras().get(0).getQtdeDeCreditos());

        mockMvc.perform(get("/api/v1/totem-visitantes/verificar-cpf")
                        .header("Authorization", "Bearer " + jwtToken)
                        .param("cpf", "12345678901"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.existe").value(true))
                .andExpect(jsonPath("$.visitante").value(true))
                .andExpect(jsonPath("$.nome").value("Visitante Totem"))
                .andExpect(jsonPath("$.idEmpresa").value(empresaAutomatica.getId()))
                .andExpect(jsonPath("$.empresaVisitada").value("Alfa Auto"));
    }

    @Test
    @DisplayName("Fluxo completo: empresa sem autoatendimento grava solicitação pendente em TB_CADASTRO_EXTERNO")
    void fluxoCompletoVisitanteAguardandoAprovacao() throws Exception {
        String payload = """
                {
                    "cpf": "987.654.321-00",
                    "nome": "Visitante Pendente",
                    "idEmpresa": %d,
                    "observacoes": "Reunião diretoria",
                    "fotoBase64": "%s"
                }
                """.formatted(empresaAprovacao.getId(), fotoBase64Valida);

        mockMvc.perform(post("/api/v1/totem-visitantes")
                        .header("Authorization", "Bearer " + jwtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AGUARDANDO_APROVACAO"))
                .andExpect(jsonPath("$.mensagem").value("Cadastro enviado. Aguarde a aprovação da empresa visitada."))
                .andExpect(jsonPath("$.idSolicitacao").isNumber())
                .andExpect(jsonPath("$.idPedestre").doesNotExist());

        assertTrue(pedestreRepository.findByCpfAndClienteComplete("98765432100", cliente.getId()).isEmpty());
        assertEquals(1L, cadastroExternoRepository.countByClienteAndTipoAndStatus(
                cliente.getId(), TipoCadastroExterno.TOTEM_VISITANTE, StatusCadastroExterno.AGUARDANDO_APROVACAO
        ));

        List<CadastroExternoEntity> todas = cadastroExternoRepository.findAll();
        assertEquals(1, todas.size());
        CadastroExternoEntity solic = todas.get(0);
        assertEquals("98765432100", solic.getCpfVisitante());
        assertEquals("Visitante Pendente", solic.getNomeVisitante());
        assertEquals("Reunião diretoria", solic.getObservacaoTotem());
        assertNotNull(solic.getToken());
        assertNotNull(solic.getPrimeiraFoto());
    }

    @Test
    @DisplayName("Fluxo completo: colaborador cadastrado é bloqueado no totem")
    void fluxoCompletoColaboradorBloqueado() throws Exception {
        PedestreEntity colaborador = new PedestreEntity();
        colaborador.setNome("Carlos Colaborador");
        colaborador.setCpf("11122233344");
        colaborador.setTipo(TipoPedestre.PEDESTRE);
        colaborador.setStatus(Status.ATIVO);
        colaborador.setCliente(cliente);
        pedestreRepository.save(colaborador);

        mockMvc.perform(get("/api/v1/totem-visitantes/verificar-cpf")
                        .header("Authorization", "Bearer " + jwtToken)
                        .param("cpf", "111.222.333-44"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.existe").value(true))
                .andExpect(jsonPath("$.visitante").value(false));

        String payload = """
                {
                    "cpf": "11122233344",
                    "nome": "Carlos Colaborador",
                    "idEmpresa": %d,
                    "fotoBase64": "%s"
                }
                """.formatted(empresaAutomatica.getId(), fotoBase64Valida);

        mockMvc.perform(post("/api/v1/totem-visitantes")
                        .header("Authorization", "Bearer " + jwtToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Liberado apenas para visitantes."));
    }
}

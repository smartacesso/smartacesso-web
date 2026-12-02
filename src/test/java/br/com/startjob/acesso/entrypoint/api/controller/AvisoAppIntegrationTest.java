package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.notificacao.FirebaseStatus;
import br.com.startjob.acesso.core.domain.notificacao.PushSendResult;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.PerfilAcessoApp;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.gateway.PushNotificationClient;
import br.com.startjob.acesso.dataprovider.entity.AvisoAppEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.DeviceTokenEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.dataprovider.repository.AvisoAppRepository;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.DeviceTokenRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import br.com.startjob.acesso.dataprovider.repository.UsuarioRepository;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AvisoAppIntegrationTest {

    private static final byte[] PNG_BYTES = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] JPEG_BYTES = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PedestreRepository pedestreRepository;

    @Autowired
    private DeviceTokenRepository deviceTokenRepository;

    @Autowired
    private AvisoAppRepository avisoAppRepository;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private PushNotificationClient pushNotificationClient;

    private ClienteEntity clienteA;
    private ClienteEntity clienteB;
    private String jwtAdminA;
    private String jwtPorteiroA;
    private String jwtAdminB;

    @BeforeEach
    void setUp() {
        when(pushNotificationClient.status()).thenReturn(new FirebaseStatus(false, false, false));

        clienteA = new ClienteEntity();
        clienteA.setNome("Condomínio A");
        clienteA.setNomeUnidadeOrganizacional("aviso-app-a");
        clienteA.setStatus(Status.ATIVO);
        clienteA = clienteRepository.save(clienteA);

        clienteB = new ClienteEntity();
        clienteB.setNome("Condomínio B");
        clienteB.setNomeUnidadeOrganizacional("aviso-app-b");
        clienteB.setStatus(Status.ATIVO);
        clienteB = clienteRepository.save(clienteB);

        UsuarioEntity adminA = criarUsuario("Admin A", "admin.aviso.a", PerfilAcesso.ADMINISTRADOR, clienteA);
        UsuarioEntity porteiroA = criarUsuario("Porteiro A", "porteiro.aviso.a", PerfilAcesso.PORTEIRO, clienteA);
        UsuarioEntity adminB = criarUsuario("Admin B", "admin.aviso.b", PerfilAcesso.ADMINISTRADOR, clienteB);

        jwtAdminA = jwtService.generate(adminA.getId(), clienteA.getNomeUnidadeOrganizacional(), adminA.getPerfil().name());
        jwtPorteiroA = jwtService.generate(porteiroA.getId(), clienteA.getNomeUnidadeOrganizacional(), porteiroA.getPerfil().name());
        jwtAdminB = jwtService.generate(adminB.getId(), clienteB.getNomeUnidadeOrganizacional(), adminB.getPerfil().name());
    }

    @Test
    @DisplayName("Fluxo completo: criar aviso com PNG dispara push e invalida token expirado; editar preserva ou remove imagem sem novo push")
    void fluxoCompletoCadastroEdicaoEPush() throws Exception {
        PedestreEntity moradorAppA = criarPedestre("Morador A", clienteA, PerfilAcessoApp.COMUM);
        PedestreEntity moradorSemAppA = criarPedestre("Sem App A", clienteA, null);
        PedestreEntity moradorAppB = criarPedestre("Morador B", clienteB, PerfilAcessoApp.COMUM);

        salvarDeviceToken(moradorAppA, "fcm-token-valido-a", true);
        salvarDeviceToken(moradorAppA, "fcm-token-expirado-a", true);
        salvarDeviceToken(moradorSemAppA, "fcm-token-sem-perfil-a", true);
        salvarDeviceToken(moradorAppB, "fcm-token-cliente-b", true);

        when(pushNotificationClient.send(eq("fcm-token-valido-a"), anyString(), anyString(), anyMap()))
                .thenReturn(PushSendResult.ok("msg-123"));
        when(pushNotificationClient.send(eq("fcm-token-expirado-a"), anyString(), anyString(), anyMap()))
                .thenReturn(PushSendResult.failure("UNREGISTERED", true));

        String pngBase64 = Base64.getEncoder().encodeToString(PNG_BYTES);
        String createJson = """
                {
                    "titulo": "Limpeza da caixa d'água",
                    "descricao": "O abastecimento será interrompido das 8h às 12h.",
                    "dataPublicacao": "2026-12-05T08:00:00",
                    "imagemBase64": "data:image/png;base64,%s"
                }
                """.formatted(pngBase64);

        MvcResult createResult = mockMvc.perform(post("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.titulo").value("Limpeza da caixa d'água"))
                .andExpect(jsonPath("$.descricao").value("O abastecimento será interrompido das 8h às 12h."))
                .andExpect(jsonPath("$.possuiImagem").value(true))
                .andExpect(jsonPath("$.imagemBase64").value(pngBase64))
                .andExpect(jsonPath("$.imagemContentType").value("image/png"))
                .andReturn();

        JsonNode createdBody = objectMapper.readTree(createResult.getResponse().getContentAsString());
        long avisoId = createdBody.get("id").asLong();

        // Verifica envio de push apenas para tokens de pedestres com perfilApp do Cliente A
        verify(pushNotificationClient, times(1)).send(eq("fcm-token-valido-a"), eq("Limpeza da caixa d'água"), anyString(), anyMap());
        verify(pushNotificationClient, times(1)).send(eq("fcm-token-expirado-a"), eq("Limpeza da caixa d'água"), anyString(), anyMap());
        verify(pushNotificationClient, never()).send(eq("fcm-token-sem-perfil-a"), any(), any(), any());
        verify(pushNotificationClient, never()).send(eq("fcm-token-cliente-b"), any(), any(), any());

        // Token expirado deve ter sido marcado como ativo=false no banco
        List<DeviceTokenEntity> tokensAtivosA = deviceTokenRepository.findAtivosByPedestre(moradorAppA.getId());
        assertEquals(1, tokensAtivosA.size());
        assertEquals("fcm-token-valido-a", tokensAtivosA.get(0).getFcmToken());

        // GET /{id} retorna o aviso com imagem para edição
        mockMvc.perform(get("/api/v1/avisos-app/{id}", avisoId)
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(avisoId))
                .andExpect(jsonPath("$.possuiImagem").value(true))
                .andExpect(jsonPath("$.imagemBase64").value(pngBase64))
                .andExpect(jsonPath("$.imagemContentType").value("image/png"));

        // Edição SEM enviar imagemBase64 e removerImagem=false deve PRESERVAR a imagem e NÃO enviar novo push
        clearInvocations(pushNotificationClient);
        String editPreservandoJson = """
                {
                    "id": %d,
                    "titulo": "Limpeza da caixa d'água (atualizado)",
                    "descricao": "Novo horário: 9h às 13h."
                }
                """.formatted(avisoId);

        mockMvc.perform(post("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editPreservandoJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(avisoId))
                .andExpect(jsonPath("$.titulo").value("Limpeza da caixa d'água (atualizado)"))
                .andExpect(jsonPath("$.possuiImagem").value(true))
                .andExpect(jsonPath("$.imagemBase64").value(pngBase64));

        verify(pushNotificationClient, never()).send(any(), any(), any(), any());

        // Edição substituindo por JPEG
        String jpegBase64 = Base64.getEncoder().encodeToString(JPEG_BYTES);
        String editJpegJson = """
                {
                    "id": %d,
                    "titulo": "Limpeza com foto JPEG",
                    "imagemBase64": "%s"
                }
                """.formatted(avisoId, jpegBase64);

        mockMvc.perform(post("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editJpegJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.possuiImagem").value(true))
                .andExpect(jsonPath("$.imagemBase64").value(jpegBase64))
                .andExpect(jsonPath("$.imagemContentType").value("image/jpeg"));

        // Edição com removerImagem=true deve limpar a imagem no banco
        String editRemoverJson = """
                {
                    "id": %d,
                    "titulo": "Limpeza sem imagem",
                    "removerImagem": true
                }
                """.formatted(avisoId);

        mockMvc.perform(post("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editRemoverJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.possuiImagem").value(false))
                .andExpect(jsonPath("$.imagemBase64").doesNotExist());

        AvisoAppEntity persisted = avisoAppRepository.findByIdComplete(avisoId).orElseThrow();
        assertNull(persisted.getImagem());
    }

    @Test
    @DisplayName("Deve bloquear acesso cross-tenant e usuários sem permissão AVISO_APP_EDITAR/AVISO_APP_VER")
    void deveBloquearCrossTenantESemPermissao() throws Exception {
        AvisoAppEntity avisoA = new AvisoAppEntity();
        avisoA.setCliente(clienteA);
        avisoA.setTitulo("Aviso restrito ao Cliente A");
        avisoA.setDataPublicacao(LocalDateTime.of(2026, 12, 1, 10, 0));
        avisoA = avisoAppRepository.save(avisoA);

        // Porteiro do Cliente A não possui AVISO_APP_VER nem AVISO_APP_EDITAR por padrão
        mockMvc.perform(get("/api/v1/avisos-app/{id}", avisoA.getId())
                        .header("Authorization", "Bearer " + jwtPorteiroA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"));

        mockMvc.perform(post("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtPorteiroA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\": \"Tentativa porteiro\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"));

        // Admin do Cliente B não pode ler nem editar aviso do Cliente A
        mockMvc.perform(get("/api/v1/avisos-app/{id}", avisoA.getId())
                        .header("Authorization", "Bearer " + jwtAdminB))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("O aviso não pertence ao seu cliente."));

        String editCrossTenant = """
                {
                    "id": %d,
                    "titulo": "Alteração indevida"
                }
                """.formatted(avisoA.getId());

        mockMvc.perform(post("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtAdminB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editCrossTenant))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("O aviso não pertence ao seu cliente."));
    }

    @Test
    @DisplayName("GET /api/v1/avisos-app deve listar paginado, ordenar por dataPublicacao DESC, filtrar por título/descrição e isolar por cliente")
    void deveListarAvisosPaginadosComFiltroEOrdenacao() throws Exception {
        AvisoAppEntity maisAntigo = new AvisoAppEntity();
        maisAntigo.setCliente(clienteA);
        maisAntigo.setTitulo("Assembleia Geral");
        maisAntigo.setDescricao("Reunião anual do condomínio");
        maisAntigo.setDataPublicacao(LocalDateTime.of(2026, 12, 1, 10, 0));
        maisAntigo = avisoAppRepository.save(maisAntigo);

        AvisoAppEntity maisRecente = new AvisoAppEntity();
        maisRecente.setCliente(clienteA);
        maisRecente.setTitulo("Manutenção do Elevador");
        maisRecente.setDescricao("Interdição temporária pela manhã");
        maisRecente.setDataPublicacao(LocalDateTime.of(2026, 12, 3, 14, 0));
        maisRecente.setImagem(PNG_BYTES);
        maisRecente = avisoAppRepository.save(maisRecente);

        AvisoAppEntity removidoA = new AvisoAppEntity();
        removidoA.setCliente(clienteA);
        removidoA.setTitulo("Aviso Removido");
        removidoA.setDataPublicacao(LocalDateTime.of(2026, 12, 4, 10, 0));
        removidoA.setRemovido(true);
        avisoAppRepository.save(removidoA);

        AvisoAppEntity avisoClienteB = new AvisoAppEntity();
        avisoClienteB.setCliente(clienteB);
        avisoClienteB.setTitulo("Aviso Cliente B");
        avisoClienteB.setDataPublicacao(LocalDateTime.of(2026, 12, 5, 10, 0));
        avisoAppRepository.save(avisoClienteB);

        // Listagem completa do Cliente A (ordenado por dataPublicacao DESC, sem removidos e sem Cliente B)
        mockMvc.perform(get("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].id").value(maisRecente.getId()))
                .andExpect(jsonPath("$.content[0].titulo").value("Manutenção do Elevador"))
                .andExpect(jsonPath("$.content[0].possuiImagem").value(true))
                .andExpect(jsonPath("$.content[0].imagemBase64").doesNotExist())
                .andExpect(jsonPath("$.content[1].id").value(maisAntigo.getId()))
                .andExpect(jsonPath("$.content[1].titulo").value("Assembleia Geral"))
                .andExpect(jsonPath("$.content[1].possuiImagem").value(false));

        // Filtro por trecho da descrição (case-insensitive)
        mockMvc.perform(get("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .param("busca", "INTERDIÇÃO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(maisRecente.getId()));

        // Filtro por alias 'titulo'
        mockMvc.perform(get("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .param("titulo", "assembleia"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(maisAntigo.getId()));

        // Porteiro sem AVISO_APP_VER não pode listar
        mockMvc.perform(get("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtPorteiroA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"));
    }

    @Test
    @DisplayName("DELETE /api/v1/avisos-app/{id} deve excluir logicamente, ocultar da listagem e bloquear cross-tenant/sem permissão")
    void deveExcluirAvisoLogicamenteEValidarSeguranca() throws Exception {
        AvisoAppEntity avisoA = new AvisoAppEntity();
        avisoA.setCliente(clienteA);
        avisoA.setTitulo("Aviso para excluir");
        avisoA.setDataPublicacao(LocalDateTime.of(2026, 12, 2, 10, 0));
        avisoA = avisoAppRepository.save(avisoA);

        // Porteiro sem AVISO_APP_EDITAR não pode excluir
        mockMvc.perform(delete("/api/v1/avisos-app/{id}", avisoA.getId())
                        .header("Authorization", "Bearer " + jwtPorteiroA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"));

        // Admin do Cliente B não pode excluir aviso do Cliente A
        mockMvc.perform(delete("/api/v1/avisos-app/{id}", avisoA.getId())
                        .header("Authorization", "Bearer " + jwtAdminB))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("O aviso não pertence ao seu cliente."));

        // Admin do Cliente A exclui com sucesso (204 No Content)
        mockMvc.perform(delete("/api/v1/avisos-app/{id}", avisoA.getId())
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isNoContent());

        // Registro permanece no banco com removido=true e dataRemovido preenchida
        AvisoAppEntity persisted = avisoAppRepository.findById(avisoA.getId()).orElseThrow();
        assertEquals(true, persisted.getRemovido());
        assertNotNull(persisted.getDataRemovido());

        // Não aparece mais em GET /{id} nem na listagem
        mockMvc.perform(get("/api/v1/avisos-app/{id}", avisoA.getId())
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Aviso não encontrado."));

        mockMvc.perform(get("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtAdminA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("Deve rejeitar imagem com formato inválido via POST /api/v1/avisos-app")
    void deveRejeitarImagemInvalida() throws Exception {
        String invalidaBase64 = Base64.getEncoder().encodeToString("texto-nao-eh-imagem".getBytes());
        String json = """
                {
                    "titulo": "Aviso com arquivo inválido",
                    "imagemBase64": "%s"
                }
                """.formatted(invalidaBase64);

        mockMvc.perform(post("/api/v1/avisos-app")
                        .header("Authorization", "Bearer " + jwtAdminA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Formato de imagem inválido. Utilize apenas JPG ou PNG."));
    }

    private UsuarioEntity criarUsuario(String nome, String login, PerfilAcesso perfil, ClienteEntity cliente) {
        UsuarioEntity u = new UsuarioEntity();
        u.setNome(nome);
        u.setLogin(login);
        u.setSenha("hash-teste");
        u.setPerfil(perfil);
        u.setStatus(Status.ATIVO);
        u.setCliente(cliente);
        return usuarioRepository.save(u);
    }

    private PedestreEntity criarPedestre(String nome, ClienteEntity cliente, PerfilAcessoApp perfilApp) {
        PedestreEntity p = new PedestreEntity();
        p.setNome(nome);
        p.setTipo(TipoPedestre.PEDESTRE);
        p.setStatus(Status.ATIVO);
        p.setCliente(cliente);
        p.setPerfilApp(perfilApp);
        return pedestreRepository.save(p);
    }

    private DeviceTokenEntity salvarDeviceToken(PedestreEntity pedestre, String fcmToken, boolean ativo) {
        DeviceTokenEntity dt = new DeviceTokenEntity();
        dt.setPedestre(pedestre);
        dt.setFcmToken(fcmToken);
        dt.setPlatform("ANDROID");
        dt.setAtivo(ativo);
        dt.setAtualizadoEm(LocalDateTime.now());
        return deviceTokenRepository.save(dt);
    }
}

package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EquipamentoEntity;
import br.com.startjob.acesso.dataprovider.entity.EstacaoEntity;
import br.com.startjob.acesso.dataprovider.entity.UsuarioEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ConfigEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;

    @Test
    @DisplayName("Estação lê e altera a própria configuração; senha em branco mantém a gravada; outra estação é 403")
    void configuracao() throws Exception {
        ClienteEntity cliente = new ClienteEntity();
        cliente.setNome("cfg");
        cliente.setNomeUnidadeOrganizacional("cfg" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        EstacaoEntity estacao = new EstacaoEntity();
        estacao.setNome("Portaria");
        estacao.setLogin("portaria");
        estacao.setCliente(cliente);
        em.persist(estacao);
        em.flush();
        String token = jwtService.generateEstacaoToken(estacao.getId(), cliente.getId(), "Portaria", "portaria");
        String id = String.valueOf(estacao.getId());

        mockMvc.perform(get("/restful-services/access/requestStationConfig").param("idUser", id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.principalMode").doesNotExist());

        mockMvc.perform(post("/restful-services/access/updateStationConfig").param("idUser", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"principalMode\":\"\",\"topdataUrl\":\" http://localhost:8080 \","
                                + "\"hikivisionUsername\":\"admin\",\"hikivisionPassword\":\"segredo-teste\"}")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.principalMode").value("auto"))
                .andExpect(jsonPath("$.topdataUrl").value("http://localhost:8080"));

        mockMvc.perform(post("/restful-services/access/updateStationConfig").param("idUser", id)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"hikivisionPassword\":\"  \"}")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hikivisionPassword").value("segredo-teste"));

        mockMvc.perform(get("/restful-services/access/requestStationConfig").param("idUser", id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hikivisionUsername").value("admin"));

        mockMvc.perform(get("/restful-services/access/requestStationConfig").param("idUser", "999999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Backup do usuário grava o JSON e espelha os equipamentos; o que saiu da lista fica removido")
    void backupDoUsuario() throws Exception {
        ClienteEntity cliente = new ClienteEntity();
        cliente.setNome("bkp");
        cliente.setNomeUnidadeOrganizacional("bkp" + System.nanoTime());
        cliente.setStatus(Status.ATIVO);
        em.persist(cliente);
        UsuarioEntity usuario = new UsuarioEntity();
        usuario.setNome("Técnico");
        usuario.setLogin("tecnico");
        usuario.setSenha("HASH");
        usuario.setStatus(Status.ATIVO);
        usuario.setPerfil(PerfilAcesso.OPERADOR);
        usuario.setCliente(cliente);
        em.persist(usuario);
        em.flush();
        String token = jwtService.generateEstacaoToken(usuario.getId(), cliente.getId(), "Portaria", "tecnico");
        String id = String.valueOf(usuario.getId());

        String dois = "[{\\\"identifier\\\":\\\"INNER_1\\\",\\\"manufacturer\\\":\\\"TOP_DATA\\\",\\\"name\\\":\\\"Catraca 1\\\"},"
                + "{\\\"identifier\\\":\\\"INNER_2\\\",\\\"manufacturer\\\":\\\"TOP_DATA\\\",\\\"name\\\":\\\"Catraca 2\\\"}]";
        backup(token, id, "{\"backupPreferences\":\"{}\",\"backupDevices\":\"" + dois + "\"}");
        String um = "[{\\\"identifier\\\":\\\"INNER_1\\\",\\\"manufacturer\\\":\\\"TOP_DATA\\\",\\\"name\\\":\\\"Entrada\\\"}]";
        backup(token, id, "{\"backupPreferences\":\"\",\"backupDevices\":\"" + um + "\"}");
        em.flush();
        em.clear();

        List<EquipamentoEntity> eqs = em.createQuery("select e from EquipamentoEntity e where e.cliente.id = :c "
                        + "order by e.identificador", EquipamentoEntity.class)
                .setParameter("c", cliente.getId()).getResultList();
        assertThat(eqs).hasSize(2);
        assertThat(eqs.get(0).getNome()).isEqualTo("Entrada");
        assertThat(eqs.get(0).getRemovido()).isFalse();
        assertThat(eqs.get(1).getRemovido()).isTrue();
        UsuarioEntity salvo = em.find(UsuarioEntity.class, usuario.getId());
        assertThat(salvo.getConfiguracao().getBackupPreferences()).isEqualTo("{}");
    }

    private void backup(String token, String id, String corpo) throws Exception {
        mockMvc.perform(post("/restful-services/access/saveBackupByUser").param("idUser", id)
                        .contentType(MediaType.APPLICATION_JSON).content(corpo)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().string("See status code."));
    }
}

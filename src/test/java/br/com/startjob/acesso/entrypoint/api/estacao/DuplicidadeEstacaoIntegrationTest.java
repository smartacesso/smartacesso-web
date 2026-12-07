package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.PedestreEntity;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class DuplicidadeEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private EntityManager em;
    @Autowired
    private JwtService jwtService;

    @Test
    @DisplayName("CPF com ou sem máscara, cartão com zeros, exclusão do próprio cadastro e de outro cliente")
    void duplicidade() throws Exception {
        ClienteEntity cliente = cliente("dup");
        ClienteEntity outro = cliente("outro");
        PedestreEntity ana = pedestre(cliente, "123.456.789-01", "000123", "M1", null);
        pedestre(outro, "99988877766", "555", "M2", null);
        PedestreEntity inativo = pedestre(cliente, "11122233344", "777", "M3", null);
        inativo.setStatus(Status.INATIVO);
        em.flush();
        String token = jwtService.generateEstacaoToken(6L, cliente.getId(), "Portaria", "portaria");
        String c = String.valueOf(cliente.getId());

        mockMvc.perform(get("/restful-services/access/checkDuplicates").param("client", c)
                        .param("cpf", "12345678901").param("cardNumber", "123").param("matricula", "M1")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cpf").value(true))
                .andExpect(jsonPath("$.cardNumber").value(true))
                .andExpect(jsonPath("$.matricula").value(true))
                .andExpect(jsonPath("$.rg").value(false));
        mockMvc.perform(get("/restful-services/access/checkDuplicates").param("client", c)
                        .param("cpf", "12345678901").param("excludeId", String.valueOf(ana.getId()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.cpf").value(false));
        mockMvc.perform(get("/restful-services/access/checkDuplicates").param("client", c)
                        .param("cpf", "99988877766").param("cardNumber", "777")
                        .header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$.cpf").value(false))
                .andExpect(jsonPath("$.cardNumber").value(false));
    }

    private ClienteEntity cliente(String prefixo) {
        ClienteEntity c = new ClienteEntity();
        c.setNome(prefixo);
        c.setNomeUnidadeOrganizacional(prefixo + System.nanoTime());
        c.setStatus(Status.ATIVO);
        em.persist(c);
        return c;
    }

    private PedestreEntity pedestre(ClienteEntity c, String cpf, String cartao, String matricula, Long idTemp) {
        PedestreEntity p = new PedestreEntity();
        p.setNome("P");
        p.setStatus(Status.ATIVO);
        p.setCliente(c);
        p.setCpf(cpf);
        p.setCodigoCartaoAcesso(cartao);
        p.setMatricula(matricula);
        p.setIdTemp(idTemp);
        em.persist(p);
        return p;
    }
}

package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.rhid.ConfiguracaoRhidResumo;
import br.com.startjob.acesso.core.domain.rhid.SalvarConfiguracaoRhid;

import java.util.List;

public interface ConfiguracaoRhidGateway {

    List<ConfiguracaoRhidResumo> listar(Long idCliente);

    /** Cria ou altera; uma configuração de outro cliente não é encontrada (BusinessException). */
    ConfiguracaoRhidResumo salvar(Long idCliente, SalvarConfiguracaoRhid dados);

    /** Configuração completa (com domínios), de qualquer cliente: uso das rotinas. */
    java.util.Optional<br.com.startjob.acesso.core.domain.rhid.ConfigRhid> carregar(Long id);

    /** Todas as configurações ativas (rotinas automáticas). */
    List<br.com.startjob.acesso.core.domain.rhid.ConfigRhid> todas();

    List<br.com.startjob.acesso.core.domain.rhid.ConfigRhid> doCliente(Long idCliente);

    /** Grava a configuração completa da tela; senhas vazias mantêm as gravadas. Devolve o id. */
    Long salvarCompleta(br.com.startjob.acesso.core.domain.rhid.ConfigRhid config);

    /** Exclusão lógica da configuração do cliente (e dos domínios). */
    boolean excluir(Long idCliente, Long id);

    /** Mapa (domínio::idExterno → id RHID); vazio, migra o JSON antigo de MAPA_IDS_RHID. */
    java.util.Map<String, Integer> carregarMapa(Long configId);

    /** Troca o mapa inteiro e limpa a coluna antiga MAPA_IDS_RHID. */
    void salvarMapa(Long configId, java.util.Map<String, Integer> mapa);

    void atualizarUltimaExportacao(Long configId, java.time.LocalDate data);

    void atualizarUltimaExportacaoAfd(Long configId, java.time.LocalDate data);
}

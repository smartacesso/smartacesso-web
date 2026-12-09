package br.com.startjob.acesso.core.gateway;

import java.util.List;
import java.util.Map;

/**
 * API do RHID (rhid.com.br), como o RhidService do legado: uma sessão por domínio, com token renovado em 401,
 * espera entre chamadas e nova tentativa em 429. As linhas vêm como mapas (JSON do RHID, sem tipo fixo).
 */
public interface RhidApiGateway {

    Sessao abrir(String urlBase, String email, String senha, String dominio);

    interface Sessao {

        Login login();

        /** Listagem DataTables (company, department, personrole, shift, costcenter, device...). */
        Pagina listar(String endpoint, int start, int length, String busca);

        /** Pessoas com id, name, cpf, pis e registration, para o índice local. */
        Pagina listarPessoasIndice(int start, int length);

        /** Pessoa completa (api.svc/person/{id}), para preservar cartão e credenciais no PUT. */
        Map<String, Object> buscarPessoa(int idRhid);

        /** POST da pessoa; devolve o newID. */
        Integer cadastrarPessoa(Map<String, Object> payload);

        void atualizarPessoa(Map<String, Object> payload);

        /** POST da empresa; devolve o newID. */
        Integer cadastrarEmpresa(Map<String, Object> payload);

        void forcarRessincronizacao(int idEquipamento);

        List<Integer> listarIdsEquipamentos();

        /** Arquivo AFD (texto no 1510, ZIP no 671). */
        byte[] baixarAfd(String codigoTipo, String dataIni, String dataFim, String jsonIdsEmpresas, Integer idCompany,
                         Integer idDepartment, Integer idCostCenter, Integer idPerson);

        /** Contexto opcional (ex.: idExterno) no log de cada chamada. */
        void contexto(String contexto);
    }

    /** {@code requerSelecaoDominio}: as credenciais têm vários clientes e o domínio não bateu. */
    record Login(String accessToken, String error, boolean requerSelecaoDominio) {
    }

    record Pagina(List<Map<String, Object>> data, Integer total) {
    }
}

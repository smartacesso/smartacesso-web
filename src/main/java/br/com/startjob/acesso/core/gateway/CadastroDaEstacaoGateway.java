package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.pedestre.CadastroDaEstacao;

/**
 * Gravação do cadastro que a estação sobe (DesktopApiService.uploadVisitantes do legado), numa transação
 * por cadastro. Quem é a pessoa, nesta ordem:
 * <ol>
 *   <li>pelo unique id, dentro do cliente;</li>
 *   <li>pelo id numérico, se for do cliente e da mesma pessoa (unique ids iguais ou, na transição, CPF,
 *   matrícula, cartão ou nome iguais); se não for, recusa sem gravar nada;</li>
 *   <li>pelo id provisório da estação, quando os unique ids não se contradizem;</li>
 *   <li>senão, cadastro novo (visitante sem regra ganha ACESSO_UNICO_VISITANTE).</li>
 * </ol>
 * A edição da portaria vence: quando ela sobrescreve uma alteração da web que a estação não tinha baixado,
 * só fica registrado no log ([CONFLITO-EDICAO]).
 */
public interface CadastroDaEstacaoGateway {

    enum Situacao { GRAVADO, RECUSADO }

    record Resultado(Situacao situacao, Long idPedestre, String motivo) {
        public static Resultado gravado(Long id) {
            return new Resultado(Situacao.GRAVADO, id, null);
        }

        public static Resultado recusado(String motivo) {
            return new Resultado(Situacao.RECUSADO, null, motivo);
        }
    }

    Resultado gravar(Long idCliente, CadastroDaEstacao cadastro);
}

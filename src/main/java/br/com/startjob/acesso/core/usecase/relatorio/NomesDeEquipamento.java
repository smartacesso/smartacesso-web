package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.relatorio.Contagem;
import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.gateway.EstacaoCadastroGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BinaryOperator;

/**
 * O acesso grava o código do equipamento ("TopData Catraca 1 3570"); a portaria conhece o nome dado na estação
 * ("LINEA ENTRADA"). Os nomes vêm do backup de equipamentos que o Core envia a cada sincronismo. Código sem
 * nome conhecido (equipamento antigo, câmera, outra marca) aparece como está.
 */
@Component
@RequiredArgsConstructor
public class NomesDeEquipamento {

    static final long VALIDADE_MS = 60_000;

    private final EstacaoCadastroGateway estacoes;
    private final Map<Long, Copia> copias = new ConcurrentHashMap<>();

    private record Copia(Map<String, String> nomes, long em) {
    }

    /** Código gravado no acesso para o nome na estação, do cliente. Guardado por 1 minuto. */
    public Map<String, String> doCliente(Long idCliente) {
        long agora = System.currentTimeMillis();
        Copia c = copias.get(idCliente);
        if (c == null || agora - c.em() > VALIDADE_MS) {
            c = new Copia(Map.copyOf(estacoes.nomesDeEquipamento(idCliente)), agora);
            copias.put(idCliente, c);
        }
        return c.nomes();
    }

    public static String exibir(Map<String, String> nomes, String codigo) {
        if (codigo == null) {
            return null;
        }
        String nome = nomes.get(codigo.trim());
        return nome != null ? nome : codigo;
    }

    public static LinhaAcesso renomear(Map<String, String> nomes, LinhaAcesso l) {
        return l.comEquipamento(exibir(nomes, l.equipamento()));
    }

    /** Contagens por equipamento com o nome da estação; códigos que viram o mesmo nome são somados. */
    public static List<Contagem> renomearContagens(Map<String, String> nomes, List<Contagem> porCodigo) {
        Map<String, Contagem> r = new LinkedHashMap<>();
        for (Contagem c : porCodigo) {
            String nome = exibir(nomes, c.chave());
            r.merge(nome, new Contagem(nome, c.liberados(), c.negados(), c.naoGirou()),
                    (a, b) -> new Contagem(nome, a.liberados() + b.liberados(), a.negados() + b.negados(),
                            a.naoGirou() + b.naoGirou()));
        }
        return List.copyOf(r.values());
    }

    /** Mapa por código passado para o nome da estação, juntando os códigos que viram o mesmo nome. */
    public static <T> Map<String, T> renomearChaves(Map<String, String> nomes, Map<String, T> porCodigo,
                                                    BinaryOperator<T> juntar) {
        Map<String, T> r = new LinkedHashMap<>();
        porCodigo.forEach((codigo, valor) -> r.merge(exibir(nomes, codigo), valor, juntar));
        return r;
    }
}

package br.com.startjob.acesso.core.domain.local;

import java.util.List;

/**
 * Local da portaria.
 *
 * @param cameras nomes dos equipamentos Hikvision do local, como cadastrados no desktop
 * @param pessoas cadastros ativos que apontam para o local (TB_PEDESTRE.UUID_LOCAL)
 */
public record Local(Long id, String nome, String uuid, List<String> cameras, long pessoas) {
}

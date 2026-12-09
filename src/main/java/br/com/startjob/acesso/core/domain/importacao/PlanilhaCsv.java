package br.com.startjob.acesso.core.domain.importacao;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Lê CSV salvo pelo Excel ou por outro programa: UTF-8 (com ou sem BOM) ou Windows-1252, separador ";", "," ou
 * tabulação (o que aparecer no cabeçalho), aspas com "" dentro e quebra de linha dentro de aspas.
 */
public final class PlanilhaCsv {

    private PlanilhaCsv() {
    }

    public static List<List<String>> ler(byte[] bytes) {
        String texto = decodificar(bytes);
        if (!texto.isEmpty() && texto.charAt(0) == '﻿') {
            texto = texto.substring(1);
        }
        char sep = separador(texto);
        List<List<String>> linhas = new ArrayList<>();
        List<String> atual = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean aspas = false;
        for (int i = 0; i < texto.length(); i++) {
            char c = texto.charAt(i);
            if (aspas) {
                if (c == '"') {
                    if (i + 1 < texto.length() && texto.charAt(i + 1) == '"') {
                        campo.append('"');
                        i++;
                    } else {
                        aspas = false;
                    }
                } else {
                    campo.append(c);
                }
            } else if (c == '"' && campo.isEmpty()) {
                aspas = true;
            } else if (c == sep) {
                atual.add(campo.toString().trim());
                campo.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < texto.length() && texto.charAt(i + 1) == '\n') {
                    i++;
                }
                atual.add(campo.toString().trim());
                campo.setLength(0);
                linhas.add(atual);
                atual = new ArrayList<>();
            } else {
                campo.append(c);
            }
        }
        if (!campo.isEmpty() || !atual.isEmpty()) {
            atual.add(campo.toString().trim());
            linhas.add(atual);
        }
        return linhas;
    }

    static String decodificar(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, Charset.forName("windows-1252"));
        }
    }

    static char separador(String texto) {
        int fim = texto.indexOf('\n');
        String cabecalho = fim < 0 ? texto : texto.substring(0, fim);
        long pv = cabecalho.chars().filter(c -> c == ';').count();
        long tab = cabecalho.chars().filter(c -> c == '\t').count();
        long virgula = cabecalho.chars().filter(c -> c == ',').count();
        if (pv >= tab && pv >= virgula && pv > 0) {
            return ';';
        }
        return tab >= virgula && tab > 0 ? '\t' : ',';
    }
}

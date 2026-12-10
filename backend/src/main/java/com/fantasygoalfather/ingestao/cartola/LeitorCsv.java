package com.fantasygoalfather.ingestao.cartola;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Leitor de CSV (RFC 4180) do arquivo do Cartola: vírgula como separador, aspas duplas para campos com
 * vírgula, aspas ou quebra de linha. A primeira linha é o cabeçalho.
 */
final class LeitorCsv {

    private LeitorCsv() {
    }

    /** Uma linha do arquivo, acessada pelo nome da coluna. */
    record Linha(int numero, Map<String, String> valores) {

        String texto(String coluna) {
            String valor = valores.get(coluna);
            return valor == null ? "" : valor.trim();
        }
    }

    /** Resultado da leitura: colunas na ordem do cabeçalho e as linhas de dados. */
    record Tabela(String arquivo, List<String> colunas, List<Linha> linhas) {

        /** Falha se faltar alguma coluna obrigatória. */
        Tabela exigir(String... obrigatorias) {
            List<String> faltando = new ArrayList<>();
            for (String coluna : obrigatorias) {
                if (!colunas.contains(coluna)) {
                    faltando.add(coluna);
                }
            }
            if (!faltando.isEmpty()) {
                throw new ArquivoCartolaInvalidoException(arquivo + ": colunas ausentes " + faltando);
            }
            return this;
        }
    }

    static Tabela ler(String arquivo, Reader origem) {
        List<List<String>> registros;
        try (BufferedReader leitor = new BufferedReader(origem)) {
            registros = registros(leitor);
        } catch (IOException e) {
            throw new UncheckedIOException("Falha ao ler " + arquivo, e);
        }
        if (registros.isEmpty()) {
            throw new ArquivoCartolaInvalidoException(arquivo + ": arquivo vazio");
        }
        List<String> colunas = registros.getFirst().stream().map(String::trim).toList();
        List<Linha> linhas = new ArrayList<>();
        for (int i = 1; i < registros.size(); i++) {
            List<String> campos = registros.get(i);
            if (campos.size() == 1 && campos.getFirst().isBlank()) {
                continue;
            }
            if (campos.size() != colunas.size()) {
                throw new ArquivoCartolaInvalidoException(arquivo + ", linha " + (i + 1) + ": esperava "
                        + colunas.size() + " colunas e encontrou " + campos.size());
            }
            Map<String, String> valores = new HashMap<>();
            for (int c = 0; c < colunas.size(); c++) {
                valores.put(colunas.get(c), campos.get(c));
            }
            linhas.add(new Linha(i + 1, valores));
        }
        return new Tabela(arquivo, colunas, linhas);
    }

    private static List<List<String>> registros(BufferedReader leitor) throws IOException {
        List<List<String>> registros = new ArrayList<>();
        List<String> campos = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean entreAspas = false;
        boolean inicio = true;
        int c;
        while ((c = leitor.read()) != -1) {
            char ch = (char) c;
            if (inicio && ch == '﻿') {
                inicio = false;
                continue;
            }
            inicio = false;
            if (entreAspas) {
                if (ch == '"') {
                    leitor.mark(1);
                    int proximo = leitor.read();
                    if (proximo == '"') {
                        campo.append('"');
                    } else {
                        entreAspas = false;
                        if (proximo != -1) {
                            leitor.reset();
                        }
                    }
                } else {
                    campo.append(ch);
                }
            } else if (ch == '"') {
                entreAspas = true;
            } else if (ch == ',') {
                campos.add(campo.toString());
                campo.setLength(0);
            } else if (ch == '\n') {
                campos.add(campo.toString());
                campo.setLength(0);
                registros.add(campos);
                campos = new ArrayList<>();
            } else if (ch != '\r') {
                campo.append(ch);
            }
        }
        if (!campo.isEmpty() || !campos.isEmpty()) {
            campos.add(campo.toString());
            registros.add(campos);
        }
        return registros;
    }
}

package com.fantasygoalfather.regras;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.List;

/** Converte a lista de códigos de posição de/para texto separado por vírgula ("GOL,LAT,ZAG"). */
@Converter
class ListaPosicoesConverter implements AttributeConverter<List<String>, String> {

    private static final String SEPARADOR = ",";

    @Override
    public String convertToDatabaseColumn(List<String> posicoes) {
        return posicoes == null ? null : String.join(SEPARADOR, posicoes);
    }

    @Override
    public List<String> convertToEntityAttribute(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        return Arrays.stream(texto.split(SEPARADOR)).map(String::trim).filter(p -> !p.isEmpty()).toList();
    }
}

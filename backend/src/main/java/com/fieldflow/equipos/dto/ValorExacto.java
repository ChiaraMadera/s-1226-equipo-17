package com.fieldflow.equipos.dto;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ValueDeserializer;

/**
 * Lee el valor de un dato de {@link EquipoRequest#atributos()} tal cual llega. Un número con decimales se lee como
 * decimal exacto, no como double: así "hasta 3 decimales" se valida sobre lo que se envió (un double redondearía, por
 * ejemplo, 1.0000000000000001 a 1.0). El resto se lee como cualquier nodo JSON. Solo afecta a este campo.
 */
final class ValorExacto extends ValueDeserializer<JsonNode> {

    @Override
    public JsonNode deserialize(JsonParser p, DeserializationContext ctxt) {
        if (p.currentToken() == JsonToken.VALUE_NUMBER_FLOAT) {
            return ctxt.getNodeFactory().numberNode(p.getDecimalValue());
        }
        return ctxt.readTree(p);
    }
}

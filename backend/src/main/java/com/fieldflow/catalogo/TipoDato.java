package com.fieldflow.catalogo;

/** Tipo de un dato de equipo (CU-13). No se puede cambiar en un dato ya creado. */
public enum TipoDato {
    TEXTO, NUMERO, FECHA, LISTA;

    /** El tipo con ese nombre exacto, o null si no es ninguno de los cuatro. */
    public static TipoDato desde(String nombre) {
        for (TipoDato tipo : values()) {
            if (tipo.name().equals(nombre)) {
                return tipo;
            }
        }
        return null;
    }
}

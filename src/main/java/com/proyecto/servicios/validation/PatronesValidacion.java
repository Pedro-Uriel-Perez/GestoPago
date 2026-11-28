package com.proyecto.servicios.validation;

/**
 * Expresiones regulares compartidas entre los DTOs de request (body) y los
 * parametros de query (ej. ClienteController.buscar), para no duplicar el
 * mismo patron en dos lugares y que ambos queden siempre sincronizados.
 */
public final class PatronesValidacion {

    public static final String CURP =
            "^[A-Z][AEIOU][A-Z]{2}\\d{2}(0[1-9]|1[0-2])(0[1-9]|[12]\\d|3[01])[HM]" +
                    "(AS|BC|BS|CC|CL|CM|CS|CH|DF|DG|GT|GR|HG|JC|MC|MN|MS|NT|NL|OC|PL|QT|QO|QR|SP|SL|SR|TC|TL|TS|VZ|YN|ZS|NE)" +
                    "[B-DF-HJ-NP-TV-Z]{3}[A-Z\\d]\\d$";

    public static final String RFC = "^[A-ZÑ&]{3,4}\\d{6}[A-Z0-9]{3}$";

    public static final String NUMERO_CUENTA = "^\\d{10}$";

    /**
     * Correo con dominio completo: @Email por si solo acepta "ana@empresa"
     * (sin ".com"); aqui se exige al menos un punto y una terminacion de 2
     * o mas letras. Que el dominio exista lo revisa VerificadorCorreo.
     */
    public static final String CORREO = "^[A-Za-z0-9._%+-]+@(?:[A-Za-z0-9-]+\\.)+[A-Za-z]{2,}$";

    /** De 5 a 10 digitos (en Mexico son 5; hasta 10 para otros paises). */
    public static final String CODIGO_POSTAL = "^\\d{5,10}$";

    private PatronesValidacion() {
    }
}

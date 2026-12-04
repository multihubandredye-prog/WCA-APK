package com.wca.independente.tarefas;
import java.util.Set;

/** Permite somente correspondência explícita; nunca presume equivalência entre número e LID. */
public final class FiltroOrigens {
    private FiltroOrigens() {}
    public static String normalizar(String origem) {
        if (origem == null) throw new IllegalArgumentException("Origem ausente");
        String s=origem.trim();
        if (s.matches("[0-9]{5,20}")) return s+"@s.whatsapp.net";
        if (s.matches("[0-9]{5,20}@(s\\.whatsapp\\.net|lid)") ||
            s.matches("[0-9]{5,20}(-[0-9]{1,20})?@g\\.us")) return s;
        throw new IllegalArgumentException("Número ou JID inválido");
    }
    public static boolean permite(Set<String> origens, String chat) {
        return origens.isEmpty() || origens.contains(chat);
    }
}

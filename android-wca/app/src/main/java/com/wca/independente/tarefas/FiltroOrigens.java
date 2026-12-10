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

    /**
     * Chamada aceita pela lista de conversas do perfil.
     *
     * Aqui a lista nao e' so' a conversa: quem ligou tambem vale. O call.terminate traz o
     * grupo em ChatID (quando a chamada foi em grupo) e o autor em TerminatedBy, e o
     * call.offer devolve o autor ora como "@s.whatsapp.net", ora como "@lid", ora sem
     * sufixo nenhum -- o InterpretadorEvento completa o sufixo, mas a lista montada na
     * tela pode ter o outro. Por isso, para conta de usuario, os digitos comparam.
     * Grupo (@g.us) continua exigindo correspondencia exata: nada de chamar ninguem
     * porque o numero do grupo parece com um DDI.
     */
    public static boolean permiteChamada(Set<String> origens, String conversa, String autor) {
        if (origens.isEmpty()) return true;
        if (origens.contains(conversa) || origens.contains(autor)) return true;
        String digitos = soDigitos(autor != null && !autor.isEmpty() ? autor : conversa);
        if (digitos.isEmpty()) return false;
        for (String o : origens) {
            if (o == null) continue;
            if (o.endsWith("@g.us")) continue;                       // grupo: so' casamento exato
            if (!o.endsWith("@s.whatsapp.net") && !o.endsWith("@lid")) continue;
            if (digitos.equals(soDigitos(o))) return true;
        }
        return false;
    }

    /** Mesmo corte de MotorFluxo.soDigitos, duplicado de proposito: os testes deste
     *  arquivo compilam FiltroOrigens sozinho, sem puxar o motor inteiro. */
    private static String soDigitos(String valor) {
        return valor==null ? "" : valor.replaceAll("[^0-9]", "");
    }
}

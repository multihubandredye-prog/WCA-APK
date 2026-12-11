package android.net;

/** Casca do harness da JVM: basta para o codigo compilar (a leitura de midia nao e' medida aqui). */
public final class Uri {
    private final String texto;

    private Uri(String texto) { this.texto = texto; }

    public static Uri parse(String s) { return new Uri(s); }

    public String getScheme() { return "file"; }

    public String toString() { return texto; }
}

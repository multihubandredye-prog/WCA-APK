package android.content;

import java.io.File;

/** Stub de teste: o HistoricoReceiver so' usa filesDir. */
public class Context {
    private final File dir;

    public Context(File filesDir) {
        this.dir = filesDir;
    }

    public File getFilesDir() {
        return dir;
    }

    /** Casca: ArmazenamentoFluxos le midia por aqui; o harness nao mede esse caminho. */
    public ContentResolver getContentResolver() {
        return new ContentResolver();
    }
}

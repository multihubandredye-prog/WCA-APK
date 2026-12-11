package android.util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Stub de teste com a mesma semantica de gravacao (.new + rename). */
public final class AtomicFile {
    private final File base;

    public AtomicFile(File base) {
        this.base = base;
    }

    private File novo() {
        return new File(base.getAbsolutePath() + ".new");
    }

    public FileOutputStream startWrite() throws IOException {
        File n = novo();
        if (n.getParentFile() != null) n.getParentFile().mkdirs();
        return new FileOutputStream(n);
    }

    public void finishWrite(FileOutputStream o) throws IOException {
        o.flush();
        o.getFD().sync();
        o.close();
        if (!novo().renameTo(base)) throw new IOException("rename falhou");
    }

    public void failWrite(FileOutputStream o) {
        try {
            o.close();
        } catch (IOException e) {
            /* ignore */
        }
        novo().delete();
    }
}

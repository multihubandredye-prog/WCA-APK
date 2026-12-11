package android.content;

import android.net.Uri;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;

/** Casca do harness da JVM: abre o arquivo do caminho, nada mais. */
public class ContentResolver {
    /** Casca: o chamador so' quer saber se e' imagem. */
    public String getType(Uri uri) { return "image/jpeg"; }

    public InputStream openInputStream(Uri uri) throws FileNotFoundException {
        return new FileInputStream(uri.toString());
    }
}

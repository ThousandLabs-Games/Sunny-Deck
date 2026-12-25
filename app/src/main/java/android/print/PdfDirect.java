package android.print;

import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import java.io.File;

/** Écrit un document imprimable dans un fichier PDF, sans fenêtre d'impression. Dans ce paquet car Android y réserve la création des deux réponses. */
public final class PdfDirect {
    public interface Fin { void fini(boolean ok); }
    public static void ecrire(final PrintDocumentAdapter a, PrintAttributes at, final File f, final Fin fin) {
        try {
            a.onStart();
            a.onLayout(null, at, null, new PrintDocumentAdapter.LayoutResultCallback() {
                @Override public void onLayoutFinished(PrintDocumentInfo i, boolean c) {
                    android.util.Log.i("CONV","mise en page faite"); try {
                        final ParcelFileDescriptor p = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE);
                        a.onWrite(new PageRange[]{PageRange.ALL_PAGES}, p, new CancellationSignal(), new PrintDocumentAdapter.WriteResultCallback() {
                            private void clore(boolean ok) { try { p.close(); } catch (Exception e) { /* déjà fermé */ } a.onFinish(); fin.fini(ok); }
                            @Override public void onWriteFinished(PageRange[] r) { clore(true); }
                            @Override public void onWriteFailed(CharSequence e) { clore(false); }
                        });
                    } catch (Exception e) { fin.fini(false); }
                }
                @Override public void onLayoutFailed(CharSequence e) { fin.fini(false); }
            }, new Bundle());
        } catch (Throwable e) { fin.fini(false); }
    }
}

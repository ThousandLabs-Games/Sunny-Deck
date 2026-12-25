package com.thousandlabs.telecommande;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.print.PdfDirect;
import android.print.PrintAttributes;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;

/** PowerPoint et Word vers PDF, dans une page cachée et sans aucun accès au réseau (assets/conv, sources dans outils/convertisseur). */
final class Convertir {
    interface Fin { void fini(File pdf, String erreur); }
    private static final Handler H = new Handler(Looper.getMainLooper());

    static void lancer(final Context c, final File doc, final String type, final File sortie, final Fin fin) { H.post(new Runnable() { public void run() { try { new Convertir().ouvrir(c, doc, type, sortie, fin); } catch (Throwable e) { fin.fini(null, "Ce document n’a pas pu être préparé."); } } }); }

    private WebView w; private boolean clos;
    private void clore(Fin f, File pdf, String e) { if (clos) return; clos = true; H.removeCallbacksAndMessages(this); final WebView v = w; H.post(new Runnable() { public void run() { v.destroy(); } }); f.fini(pdf, e); }

    private void ouvrir(final Context c, final File doc, final String type, final File sortie, final Fin fin) {
        w = new WebView(c); w.setLayoutParams(new ViewGroup.LayoutParams(-1, -1)); w.getSettings().setJavaScriptEnabled(true); w.getSettings().setAllowFileAccess(false); w.getSettings().setAllowContentAccess(false); w.getSettings().setTextZoom(100);
        w.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY)); w.layout(0, 0, 1280, 720);
        w.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl(); String n = u.getPath() == null ? "" : u.getPath().substring(1);
                if ("sunnydeck.local".equals(u.getHost())) try {
                    if (n.equals("doc")) return new WebResourceResponse("application/octet-stream", null, new FileInputStream(doc));
                    if (n.matches("[a-z-]+\\.[a-z0-9]+")) return new WebResourceResponse(n.endsWith("html") ? "text/html" : n.endsWith("js") ? "text/javascript" : n.endsWith("css") ? "text/css" : "font/woff", n.endsWith("woff") ? null : "utf-8", c.getAssets().open("conv/" + n));
                } catch (Exception e) { /* absent */ }
                return new WebResourceResponse("text/plain", "utf-8", 404, "Absent", null, new ByteArrayInputStream(new byte[0]));
            }
            @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) { clore(fin, null, "Document trop lourd pour ce téléphone. Essayez sa version PDF."); return true; }
        });
        w.addJavascriptInterface(new Object() {
            @JavascriptInterface public void erreur(String m) { H.post(new Runnable() { public void run() { clore(fin, null, "Ce document est illisible ou protégé. Essayez sa version PDF."); } }); }
            @JavascriptInterface public void pret(final double l, final double h, final double g, final double t, final double d, final double b) { H.post(new Runnable() { public void run() {
                android.util.Log.i("CONV","pret "+l+" "+h+" "+g+" "+t); if (clos) return;
                PrintAttributes a = new PrintAttributes.Builder().setMediaSize(new PrintAttributes.MediaSize("PAGE", "Page", mil(l) + (g + t > 0 ? 0 : 1), mil(h) + (g + t > 0 ? 0 : 1))).setResolution(new PrintAttributes.Resolution("pdf", "pdf", 300, 300)).setMinMargins(new PrintAttributes.Margins(mil(g), mil(t), mil(d), mil(b))).build();
                PdfDirect.ecrire(w.createPrintDocumentAdapter("Document"), a, sortie, new PdfDirect.Fin() { public void fini(boolean ok) { android.util.Log.i("CONV","pdf "+ok+" "+sortie.length()); boolean bon = ok && sortie.length() > 0; clore(fin, bon ? sortie : null, bon ? null : "Ce document n’a pas pu être préparé. Essayez sa version PDF."); } });
            } }); }
        }, "Pont");
        w.loadUrl("https://sunnydeck.local/index.html?t=" + type);
        H.postAtTime(new Runnable() { public void run() { clore(fin, null, "Document trop long à préparer. Essayez sa version PDF."); } }, this, android.os.SystemClock.uptimeMillis() + 120000);
    }
    private static int mil(double px) { return (int) (px / 96 * 1000); }
}

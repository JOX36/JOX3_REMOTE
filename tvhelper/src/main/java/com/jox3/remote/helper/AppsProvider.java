package com.jox3.remote.helper;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Entrega al celular la lista de apps del TV box (nombre, paquete, actividad e ícono).
 * Se pide desde ADB con "content read", que llama a openFile().
 */
public class AppsProvider extends ContentProvider {

    private static final int ICON_PX = 112;

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File out = new File(getContext().getCacheDir(), "apps.json");
        try {
            String json = buildJson();
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(json.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            throw new FileNotFoundException("No se pudo armar la lista: " + e);
        }
        return ParcelFileDescriptor.open(out, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    private String buildJson() throws Exception {
        PackageManager pm = getContext().getPackageManager();
        // Primero las apps hechas para TV; luego las de celular que también tengan lanzador.
        Map<String, ResolveInfo> apps = new LinkedHashMap<>();
        addAll(pm, apps, Intent.CATEGORY_LEANBACK_LAUNCHER);
        addAll(pm, apps, Intent.CATEGORY_LAUNCHER);

        JSONArray arr = new JSONArray();
        for (Map.Entry<String, ResolveInfo> e : apps.entrySet()) {
            ResolveInfo ri = e.getValue();
            ActivityInfo ai = ri.activityInfo;
            if (ai == null || getContext().getPackageName().equals(ai.packageName)) continue;
            JSONObject o = new JSONObject();
            o.put("pkg", ai.packageName);
            o.put("activity", ai.name);
            CharSequence label = ri.loadLabel(pm);
            o.put("label", label != null ? label.toString() : ai.packageName);
            boolean system = (ai.applicationInfo.flags & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
            o.put("system", system);
            o.put("tv", e.getKey().startsWith("tv:"));
            try {
                Drawable d = ri.loadIcon(pm);
                o.put("icon", toBase64Png(d));
            } catch (Throwable ignore) {
                // Sin ícono: el celular muestra la inicial.
            }
            arr.put(o);
        }
        JSONObject root = new JSONObject();
        root.put("apps", arr);
        return root.toString();
    }

    private void addAll(PackageManager pm, Map<String, ResolveInfo> apps, String category) {
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(category);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        String prefix = Intent.CATEGORY_LEANBACK_LAUNCHER.equals(category) ? "tv:" : "m:";
        for (ResolveInfo ri : list) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (apps.containsKey("tv:" + pkg) || apps.containsKey("m:" + pkg)) continue;
            apps.put(prefix + pkg, ri);
        }
    }

    private static String toBase64Png(Drawable d) {
        Bitmap bmp = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        d.setBounds(0, 0, ICON_PX, ICON_PX);
        d.draw(c);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.PNG, 100, bos);
        bmp.recycle();
        return Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP);
    }

    // No se usan, pero ContentProvider los exige.
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri uri) { return "application/json"; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}

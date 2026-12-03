package m.f;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.*;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.util.SparseBooleanArray;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;

public class F extends Activity {
    static final String IMG = "|jpg|jpeg|png|webp|gif|bmp|";
    static final String VID = "|mp4|mkv|webm|3gp|mov|";
    static final String ALL = IMG + "mp4|mkv|webm|3gp|mov|pdf|zip|apk|";

    final ArrayList<File> list = new ArrayList<>();
    ArrayAdapter<File> ad;
    ListView lv;
    FrameLayout vf;
    VideoView vv;
    Z zv;
    ParcelFileDescriptor pfd;
    PdfRenderer pdf;
    int pi, ls;
    long lt;
    boolean sk;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);

        lv = new ListView(this);
        lv.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE_MODAL);
        ad = new ArrayAdapter<File>(this, android.R.layout.simple_list_item_activated_1, list) {
            @Override
            public View getView(int pos, View cv, ViewGroup p) {
                TextView tv = (TextView) super.getView(pos, cv, p);
                tv.setText(list.get(pos).getName());
                tv.setSingleLine(true);
                return tv;
            }
        };
        lv.setAdapter(ad);
        lv.setOnItemClickListener((p, v, pos, id) -> open(list.get(pos)));
        lv.setMultiChoiceModeListener(new AbsListView.MultiChoiceModeListener() {
            @Override
            public boolean onCreateActionMode(ActionMode m, Menu menu) {
                menu.add(0, 1, 0, "All").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                menu.add(0, 2, 0, "Del").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                return true;
            }
            @Override public boolean onPrepareActionMode(ActionMode m, Menu menu) { return false; }
            @Override
            public void onItemCheckedStateChanged(ActionMode m, int pos, long id, boolean ch) {
                m.setTitle(String.valueOf(lv.getCheckedItemCount()));
            }
            @Override
            public boolean onActionItemClicked(ActionMode m, MenuItem item) {
                if (item.getItemId() == 1) {
                    boolean all = lv.getCheckedItemCount() == list.size();
                    for (int i = 0; i < list.size(); i++) lv.setItemChecked(i, !all);
                    return true;
                }
                if (item.getItemId() == 2) {
                    SparseBooleanArray sp = lv.getCheckedItemPositions();
                    for (int i = 0; i < sp.size(); i++) {
                        if (sp.valueAt(i)) {
                            int k = sp.keyAt(i);
                            if (k >= 0 && k < list.size()) list.get(k).delete();
                        }
                    }
                    m.finish();
                    load();
                    return true;
                }
                return false;
            }
            @Override public void onDestroyActionMode(ActionMode m) {}
        });
        root.addView(lv);

        zv = new Z(this);
        zv.setVisibility(View.GONE);
        root.addView(zv);

        vf = new FrameLayout(this) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) seekTap(e.getX(), getWidth());
                return true;
            }
        };
        vf.setBackgroundColor(0xFF000000);
        vf.setVisibility(View.GONE);
        vv = new VideoView(this);
        vv.setOnErrorListener((mp, w, e) -> { close(); return true; });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER);
        vf.addView(vv, lp);
        root.addView(vf);

        setContentView(root);
        if (checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (vf.getVisibility() != View.VISIBLE && zv.getVisibility() != View.VISIBLE
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
            load();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (vf.getVisibility() == View.VISIBLE) close();
    }

    @Override
    protected void onDestroy() {
        close();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int rc, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) load();
    }

    @Override
    public void onBackPressed() {
        if (vf.getVisibility() == View.VISIBLE || zv.getVisibility() == View.VISIBLE) {
            close();
            return;
        }
        super.onBackPressed();
    }

    void load() {
        new Thread(() -> {
            ArrayList<File> tmp = new ArrayList<>();
            scan(Environment.getExternalStorageDirectory(), tmp, true);
            Collections.sort(tmp, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            runOnUiThread(() -> {
                list.clear();
                list.addAll(tmp);
                ad.notifyDataSetChanged();
            });
        }).start();
    }

    static String ext(String n) {
        int i = n.lastIndexOf('.');
        return i > 0 ? n.substring(i + 1).toLowerCase(Locale.ROOT) : "";
    }

    static void scan(File d, ArrayList<File> out, boolean root) {
        File[] fs = d.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) {
                if (root && "Android".equals(n)) continue;
                scan(f, out, false);
            } else {
                String e = ext(n);
                if (!e.isEmpty() && ALL.contains("|" + e + "|")) out.add(f);
            }
        }
    }

    void open(File f) {
        String e = ext(f.getName());
        if (IMG.contains("|" + e + "|")) openImg(f);
        else if (VID.contains("|" + e + "|")) openVid(f);
        else if ("pdf".equals(e)) openPdf(f);
        else if ("zip".equals(e)) unzip(f);
        else if ("apk".equals(e)) openApk(f);
    }

    void full(boolean on) {
        if (getActionBar() != null) { if (on) getActionBar().hide(); else getActionBar().show(); }
        getWindow().getDecorView().setSystemUiVisibility(on ?
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY : 0);
    }

    void close() {
        if (vv != null) vv.stopPlayback();
        if (vf != null) vf.setVisibility(View.GONE);
        if (zv != null) { zv.set(null); zv.setVisibility(View.GONE); }
        if (pdf != null) { try { pdf.close(); } catch (Exception ignored) {} pdf = null; }
        if (pfd != null) { try { pfd.close(); } catch (Exception ignored) {} pfd = null; }
        full(false);
    }

    void openVid(File f) {
        sk = false; ls = 0; lt = 0;
        full(true);
        vf.setVisibility(View.VISIBLE);
        vv.setVideoPath(f.getAbsolutePath());
        vv.start();
    }

    void seekTap(float x, int w) {
        long now = System.currentTimeMillis();
        int side = x < w / 2f ? -1 : 1;
        if ((sk && side == ls && now - lt < 800) || (side == ls && now - lt < 350)) {
            sk = true;
            lt = now;
            int pos = vv.getCurrentPosition() + side * 10000;
            int dur = vv.getDuration();
            if (pos < 0) pos = 0;
            if (dur > 0 && pos > dur) pos = dur;
            vv.seekTo(pos);
        } else {
            sk = false;
            ls = side;
            lt = now;
        }
    }

    void openImg(File f) {
        String p = f.getAbsolutePath();
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(p, o);
        int m = Math.max(o.outWidth, o.outHeight), s = 1;
        while (m / s > 2048) s <<= 1;
        o.inJustDecodeBounds = false;
        o.inSampleSize = s;
        Bitmap b = BitmapFactory.decodeFile(p, o);
        if (b == null) return;
        try {
            int ori = new ExifInterface(p).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            int deg = ori == 6 ? 90 : (ori == 3 ? 180 : (ori == 8 ? 270 : 0));
            if (deg != 0) {
                Matrix mx = new Matrix();
                mx.postRotate(deg);
                Bitmap nb = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), mx, true);
                if (nb != b) b.recycle();
                b = nb;
            }
        } catch (Exception ignored) {}
        full(true);
        zv.setVisibility(View.VISIBLE);
        zv.set(b);
    }

    void openPdf(File f) {
        try {
            pfd = ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            pdf = new PdfRenderer(pfd);
            if (pdf.getPageCount() > 0) {
                full(true);
                zv.setVisibility(View.VISIBLE);
                showPage(0);
            } else close();
        } catch (Exception e) { close(); }
    }

    void showPage(int idx) {
        pi = idx;
        PdfRenderer.Page pg = pdf.openPage(idx);
        int w = Math.min(2048, getResources().getDisplayMetrics().widthPixels * 2);
        int h = Math.max(1, (int) ((long) w * pg.getHeight() / pg.getWidth()));
        if (h > 2600) { h = 2600; w = Math.max(1, (int) ((long) h * pg.getWidth() / pg.getHeight())); }
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFFFFFFFF);
        pg.render(b, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        pg.close();
        zv.set(b);
    }

    void unzip(File f) {
        new Thread(() -> {
            boolean ok = false;
            try (ZipInputStream z = new ZipInputStream(new FileInputStream(f))) {
                String n = f.getName();
                File dir = new File(f.getParentFile(), n.substring(0, n.length() - 4));
                dir.mkdirs();
                String base = dir.getCanonicalPath() + File.separator;
                byte[] buf = new byte[8192];
                ZipEntry e;
                while ((e = z.getNextEntry()) != null) {
                    File out = new File(dir, e.getName());
                    if (!out.getCanonicalPath().startsWith(base)) continue;
                    if (e.isDirectory()) { out.mkdirs(); continue; }
                    if (out.getParentFile() != null) out.getParentFile().mkdirs();
                    try (FileOutputStream os = new FileOutputStream(out)) {
                        int r;
                        while ((r = z.read(buf)) > 0) os.write(buf, 0, r);
                    }
                }
                ok = true;
            } catch (Exception ignored) {}
            boolean res = ok;
            runOnUiThread(() -> {
                Toast.makeText(this, res ? "Extracted" : "Error", Toast.LENGTH_SHORT).show();
                load();
            });
        }).start();
    }

    void openApk(File f) {
        Uri u = new Uri.Builder().scheme("content").authority("m.f.p").path(f.getAbsolutePath()).build();
        try {
            startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(u, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {}
    }

    class Z extends View {
        final Matrix mx = new Matrix();
        final Paint pt = new Paint(Paint.FILTER_BITMAP_FLAG);
        final ScaleGestureDetector sgd;
        Bitmap bm;
        float sc = 1f, minSc = 1f, tx, ty, lx, ly, sx0;
        boolean mult;

        Z(Context c) {
            super(c);
            setBackgroundColor(0xFF000000);
            sgd = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector d) {
                    if (bm == null) return false;
                    float ns = Math.max(minSc, Math.min(minSc * 6f, sc * d.getScaleFactor()));
                    float r = ns / sc;
                    tx = d.getFocusX() - (d.getFocusX() - tx) * r;
                    ty = d.getFocusY() - (d.getFocusY() - ty) * r;
                    sc = ns;
                    upd();
                    return true;
                }
            });
        }

        void set(Bitmap b) {
            if (bm != null && bm != b) bm.recycle();
            bm = b;
            if (bm != null && getWidth() > 0) fit();
            else invalidate();
        }

        void fit() {
            minSc = Math.min((float) getWidth() / bm.getWidth(), (float) getHeight() / bm.getHeight());
            sc = minSc;
            tx = (getWidth() - bm.getWidth() * sc) / 2f;
            ty = (getHeight() - bm.getHeight() * sc) / 2f;
            upd();
        }

        void upd() {
            float bw = bm.getWidth() * sc, bh = bm.getHeight() * sc;
            tx = bw <= getWidth() ? (getWidth() - bw) / 2f : Math.min(0, Math.max(getWidth() - bw, tx));
            ty = bh <= getHeight() ? (getHeight() - bh) / 2f : Math.min(0, Math.max(getHeight() - bh, ty));
            mx.reset();
            mx.postScale(sc, sc);
            mx.postTranslate(tx, ty);
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (bm != null && w > 0 && h > 0) fit();
        }

        @Override
        protected void onDraw(Canvas cv) {
            if (bm != null && !bm.isRecycled()) cv.drawBitmap(bm, mx, pt);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (bm == null) return true;
            sgd.onTouchEvent(e);
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                lx = sx0 = e.getX();
                ly = e.getY();
                mult = false;
            } else if (a == MotionEvent.ACTION_POINTER_DOWN) {
                mult = true;
            } else if (a == MotionEvent.ACTION_MOVE && !mult && e.getPointerCount() == 1 && !sgd.isInProgress()) {
                if (sc > minSc * 1.02f) {
                    tx += e.getX() - lx;
                    ty += e.getY() - ly;
                    lx = e.getX();
                    ly = e.getY();
                    upd();
                }
            } else if (a == MotionEvent.ACTION_UP && !mult && pdf != null && sc <= minSc * 1.02f) {
                float dx = e.getX() - sx0;
                if (dx < -100 && pi + 1 < pdf.getPageCount()) showPage(pi + 1);
                else if (dx > 100 && pi > 0) showPage(pi - 1);
            }
            return true;
        }
    }

    public static class P extends ContentProvider {
        @Override public boolean onCreate() { return true; }
        @Override
        public Cursor query(Uri u, String[] p, String s, String[] sa, String so) {
            File f = new File(u.getPath());
            String[] c = p != null ? p : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
            MatrixCursor mc = new MatrixCursor(c, 1);
            Object[] r = new Object[c.length];
            for (int i = 0; i < c.length; i++) {
                if (OpenableColumns.DISPLAY_NAME.equals(c[i])) r[i] = f.getName();
                else if (OpenableColumns.SIZE.equals(c[i])) r[i] = f.length();
            }
            mc.addRow(r);
            return mc;
        }
        @Override public String getType(Uri u) { return "application/vnd.android.package-archive"; }
        @Override public Uri insert(Uri u, ContentValues v) { return null; }
        @Override public int delete(Uri u, String s, String[] sa) { return 0; }
        @Override public int update(Uri u, ContentValues v, String s, String[] sa) { return 0; }
        @Override
        public ParcelFileDescriptor openFile(Uri u, String m) throws FileNotFoundException {
            return ParcelFileDescriptor.open(new File(u.getPath()), ParcelFileDescriptor.MODE_READ_ONLY);
        }
    }
}

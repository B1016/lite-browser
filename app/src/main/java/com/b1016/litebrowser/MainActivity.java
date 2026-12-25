package com.b1016.litebrowser;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    static final String[] ENGINES = {"Google", "DuckDuckGo", "Bing"};
    static final String[] HOMES = {"https://www.google.com/", "https://duckduckgo.com/", "https://www.bing.com/"};
    final List<WebView> tabs = new ArrayList<>();
    final Map<WebView, Bitmap> shots = new HashMap<>();
    WebView web;
    FrameLayout root, holder;
    LinearLayout chrome, findRow;
    EditText bar, findBox;
    ProgressBar progress;
    View overview, full;
    SharedPreferences prefs;
    ValueCallback<Uri[]> fileCb;
    WebChromeClient.CustomViewCallback fullCb;
    boolean dark, atTop, floating;
    int accent, ink, bg;
    float downX;

    @Override
    protected void onCreate(Bundle b) {
        prefs = getSharedPreferences("data", 0);
        dark = prefs.getBoolean("dark", true);
        atTop = prefs.getBoolean("top", false);
        floating = prefs.getBoolean("float", true);
        setTheme(dark ? android.R.style.Theme_DeviceDefault_NoActionBar : android.R.style.Theme_DeviceDefault_Light_NoActionBar);
        super.onCreate(b);
        accent = dark ? 0xFF0A84FF : 0xFF007AFF;
        ink = dark ? Color.WHITE : Color.BLACK;
        bg = dark ? Color.BLACK : 0xFFF2F2F7;
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(Color.BLACK);
        bars();

        root = new FrameLayout(this);
        root.setBackgroundColor(bg);
        holder = new FrameLayout(this);
        root.addView(holder);
        chrome = column();
        chrome.setBackground(glass(28));
        chrome.setPadding(dp(8), dp(6), dp(8), dp(2));
        chrome.setElevation(dp(8));

        findRow = new LinearLayout(this);
        findBox = new EditText(this);
        findBox.setSingleLine();
        findBox.setHint("Find in page");
        findRow.addView(findBox, new LinearLayout.LayoutParams(0, -2, 1));
        button(findRow, "Find", 16, v -> web.findAllAsync(findBox.getText().toString()));
        button(findRow, "Next", 16, v -> web.findNext(true));
        button(findRow, "\u00D7", 22, v -> { web.clearMatches(); findRow.setVisibility(View.GONE); });
        findRow.setVisibility(View.GONE);
        chrome.addView(findRow);

        LinearLayout pill = new LinearLayout(this);
        pill.setBackground(round(dark ? 0x40FFFFFF : 0x18000000, 22));
        bar = new EditText(this);
        bar.setBackground(null);
        bar.setSingleLine();
        bar.setTextSize(16);
        bar.setGravity(Gravity.CENTER);
        bar.setSelectAllOnFocus(true);
        bar.setHint("Search or enter website name");
        bar.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        bar.setImeOptions(EditorInfo.IME_ACTION_GO);
        bar.setOnEditorActionListener((v, id, e) -> {
            if (id == EditorInfo.IME_ACTION_GO || (e != null && e.getAction() == KeyEvent.ACTION_DOWN)) {
                go(bar.getText().toString().trim());
                return true;
            }
            return false;
        });
        bar.setOnFocusChangeListener((v, f) -> address());
        bar.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) downX = e.getRawX();
            float dx = e.getRawX() - downX;
            if (e.getAction() != MotionEvent.ACTION_UP || Math.abs(dx) < dp(70) || bar.hasFocus()) return false;
            int i = tabs.indexOf(web) + (dx < 0 ? 1 : -1);
            if (i >= 0 && i < tabs.size()) show(tabs.get(i));
            else if (dx < 0) newTab(home());
            return true;
        });
        pill.addView(bar, new LinearLayout.LayoutParams(0, dp(44), 1));
        button(pill, "\u21BB", 20, v -> web.reload());
        chrome.addView(pill);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        chrome.addView(progress, new LinearLayout.LayoutParams(-1, dp(2)));

        LinearLayout tools = new LinearLayout(this);
        tool(tools, "\u2039", 32, v -> { if (web.canGoBack()) web.goBack(); });
        tool(tools, "\u203A", 32, v -> { if (web.canGoForward()) web.goForward(); });
        tool(tools, "\u21A5", 24, v -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                .setType("text/plain").putExtra(Intent.EXTRA_TEXT, web.getUrl()), "Share")));
        tool(tools, "\u2630", 22, this::menu);
        tool(tools, "\u2750", 24, v -> showTabs());
        chrome.addView(tools);

        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, atTop ? Gravity.TOP : Gravity.BOTTOM);
        p.setMargins(dp(8), dp(6), dp(8), dp(6));
        root.addView(chrome, p);
        if (!floating) chrome.addOnLayoutChangeListener((v, l, t, r, bt, a, c, d, e) -> {
            FrameLayout.LayoutParams h = (FrameLayout.LayoutParams) holder.getLayoutParams();
            int need = v.getHeight() + dp(12), top = atTop ? need : 0, bottom = atTop ? 0 : need;
            if (h.topMargin != top || h.bottomMargin != bottom) holder.post(() -> {
                h.topMargin = top;
                h.bottomMargin = bottom;
                holder.setLayoutParams(h);
            });
        });
        setContentView(root);

        for (String u : prefs.getString("tabs", "").split("\n")) if (u.startsWith("http")) newTab(u);
        int current = prefs.getInt("current", 0);
        if (current >= 0 && current < tabs.size()) show(tabs.get(current));
        String link = link(getIntent());
        if (b == null && link != null) newTab(link);
        else if (tabs.isEmpty()) newTab(home());
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    String home() { return HOMES[prefs.getInt("engine", 0)]; }

    void bars() {
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
    }

    LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    GradientDrawable glass(int radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                dark ? new int[]{0xE63A3A3C, 0xD91C1C1E} : new int[]{0xF2FFFFFF, 0xD9F2F2F7});
        g.setCornerRadius(dp(radius));
        g.setStroke(dp(1), dark ? 0x40FFFFFF : 0x30000000);
        return g;
    }

    Button button(LinearLayout row, String text, int size, View.OnClickListener click) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(text);
        b.setTextSize(size);
        b.setTextColor(accent);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(0, 0, 0, 0);
        b.setOnClickListener(click);
        row.addView(b, new LinearLayout.LayoutParams(dp(48), dp(44)));
        return b;
    }

    void tool(LinearLayout row, String text, int size, View.OnClickListener click) {
        button(row, text, size, click).setLayoutParams(new LinearLayout.LayoutParams(0, dp(46), 1));
    }

    void slide(boolean visible) {
        chrome.animate().translationY(visible ? 0 : (atTop ? -1 : 1) * (chrome.getHeight() + dp(12))).setDuration(180);
    }

    void address() {
        String url = web == null ? null : web.getUrl();
        if (url == null) bar.setText("");
        else if (bar.hasFocus()) { bar.setText(url); bar.selectAll(); }
        else {
            String host = Uri.parse(url).getHost();
            bar.setText(host == null ? url : host.replaceFirst("^www\\.", ""));
        }
    }

    String link(Intent i) {
        Uri d = i.getData();
        return d != null && d.getScheme() != null && d.getScheme().startsWith("http") ? d.toString() : null;
    }

    void go(String s) {
        if (s.isEmpty()) return;
        String url;
        if (s.startsWith("http://") || s.startsWith("https://")) url = s;
        else if (!s.contains(" ") && s.contains(".")) url = "https://" + s;
        else url = home() + (prefs.getInt("engine", 0) == 1 ? "?q=" : "search?q=") + Uri.encode(s);
        web.loadUrl(url);
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(bar.getWindowToken(), 0);
        bar.clearFocus();
    }

    void apply(WebView w) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(prefs.getBoolean("js", true));
        s.setBlockNetworkImage(prefs.getBoolean("noimg", false));
        s.setTextZoom(prefs.getInt("zoom", 100));
        s.setUserAgentString(prefs.getBoolean("desktop", false) ? WebSettings.getDefaultUserAgent(this)
                .replaceAll("\\(Linux.*?\\)", "(X11; Linux x86_64)").replace(" Mobile", "") : null);
    }

    WebView newTab(String url) {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportMultipleWindows(true);
        apply(w);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        w.setWebViewClient(client);
        w.setWebChromeClient(chromeClient);
        w.setDownloadListener(this::download);
        w.setOnScrollChangeListener((v, x, y, ox, oy) -> {
            if (v != web || !floating || bar.hasFocus()) return;
            if (y - oy > 12) slide(false);
            else if (oy - y > 12) slide(true);
        });
        tabs.add(w);
        show(w);
        if (url != null) w.loadUrl(url);
        return w;
    }

    void snapshot() {
        if (web == null || web.getWidth() == 0 || web.getHeight() == 0) return;
        Bitmap b = Bitmap.createBitmap(web.getWidth() / 3, web.getHeight() / 3, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(b);
        c.scale(1 / 3f, 1 / 3f);
        c.translate(-web.getScrollX(), -web.getScrollY());
        web.draw(c);
        shots.put(web, b);
    }

    void show(WebView w) {
        if (web != null && web != w) { snapshot(); web.onPause(); }
        web = w;
        w.onResume();
        holder.removeAllViews();
        holder.addView(w);
        progress.setVisibility(View.INVISIBLE);
        address();
        slide(true);
    }

    void close(WebView w) {
        int i = tabs.indexOf(w);
        if (i < 0) return;
        tabs.remove(i);
        shots.remove(w);
        holder.removeView(w);
        if (w == web) web = null;
        w.destroy();
        if (tabs.isEmpty()) newTab(home());
        else if (web == null) show(tabs.get(Math.max(0, i - 1)));
    }

    void hideTabs() {
        if (overview != null) root.removeView(overview);
        overview = null;
    }

    void showTabs() {
        hideTabs();
        snapshot();
        LinearLayout page = column();
        page.setBackgroundColor(bg);
        page.setClickable(true);
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        int width = root.getWidth() / 2 - dp(16);
        for (WebView w : tabs) {
            LinearLayout card = column();
            card.setBackground(glass(18));
            card.setPadding(dp(4), 0, dp(4), dp(4));
            LinearLayout head = new LinearLayout(this);
            TextView title = new TextView(this);
            title.setText(w.getTitle());
            title.setTextColor(w == web ? accent : ink);
            title.setSingleLine();
            title.setPadding(dp(8), dp(12), 0, 0);
            head.addView(title, new LinearLayout.LayoutParams(0, -1, 1));
            button(head, "\u00D7", 22, v -> { close(w); showTabs(); });
            card.addView(head);
            ImageView shot = new ImageView(this);
            shot.setScaleType(ImageView.ScaleType.CENTER_CROP);
            shot.setImageBitmap(shots.get(w));
            card.addView(shot, new LinearLayout.LayoutParams(-1, dp(190)));
            card.setOnClickListener(v -> { hideTabs(); show(w); });
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = width;
            p.setMargins(dp(8), dp(8), dp(8), dp(8));
            grid.addView(card, p);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(grid);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout foot = new LinearLayout(this);
        foot.setBackground(glass(24));
        tool(foot, "+", 28, v -> { hideTabs(); newTab(home()); });
        tool(foot, "Done", 18, v -> hideTabs());
        page.addView(foot);
        overview = page;
        root.addView(page);
        page.setElevation(dp(16));
    }

    void menu(View anchor) {
        PopupMenu p = new PopupMenu(this, anchor);
        for (String s : new String[]{"Add bookmark", "Bookmarks", "History", "Find in page", "Downloads", "Settings"})
            p.getMenu().add(s);
        p.setOnMenuItemClickListener(m -> {
            switch (m.getTitle().toString()) {
                case "Add bookmark":
                    if (web.getUrl() != null) { save("marks", web.getTitle(), web.getUrl()); toast("Saved"); }
                    break;
                case "Bookmarks": list("marks", "Bookmarks (hold to delete)"); break;
                case "History": list("history", "History"); break;
                case "Find in page": findRow.setVisibility(View.VISIBLE); findBox.requestFocus(); break;
                case "Downloads": startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); break;
                default: settings();
            }
            return true;
        });
        p.show();
    }

    String on(String key, boolean def) { return prefs.getBoolean(key, def) ? "On" : "Off"; }

    void flip(String key, boolean def) { prefs.edit().putBoolean(key, !prefs.getBoolean(key, def)).apply(); }

    void settings() {
        String[] rows = {"Search engine: " + ENGINES[prefs.getInt("engine", 0)],
                "Theme: " + (dark ? "Dark" : "Light"), "Address bar: " + (atTop ? "Top" : "Bottom"),
                "Floating glass bar: " + on("float", true), "Text size: " + prefs.getInt("zoom", 100) + "%",
                "JavaScript: " + on("js", true), "Block images: " + on("noimg", false),
                "Block pop-ups: " + on("nopop", false), "Desktop sites: " + on("desktop", false),
                "Clear browsing data"};
        new AlertDialog.Builder(this).setTitle("Settings").setItems(rows, (d, i) -> {
            if (i == 0) prefs.edit().putInt("engine", (prefs.getInt("engine", 0) + 1) % 3).apply();
            if (i == 1) flip("dark", true);
            if (i == 2) flip("top", false);
            if (i == 3) flip("float", true);
            if (i == 4) {
                int z = prefs.getInt("zoom", 100) + 25;
                prefs.edit().putInt("zoom", z > 150 ? 75 : z).apply();
            }
            if (i == 5) flip("js", true);
            if (i == 6) flip("noimg", false);
            if (i == 7) flip("nopop", false);
            if (i == 8) flip("desktop", false);
            if (i == 9) {
                prefs.edit().remove("history").apply();
                CookieManager.getInstance().removeAllCookies(null);
                WebStorage.getInstance().deleteAllData();
                web.clearCache(true);
                toast("Cleared");
                return;
            }
            if (i >= 1 && i <= 3) { recreate(); return; }
            for (WebView w : tabs) apply(w);
            if (i >= 5) web.reload();
            settings();
        }).setNegativeButton("Done", null).show();
    }

    void save(String key, String title, String url) {
        String t = title == null ? url : title.replace('\n', ' ').replace('\t', ' ');
        StringBuilder out = new StringBuilder(url + "\t" + t);
        int n = 1;
        for (String line : prefs.getString(key, "").split("\n"))
            if (!line.isEmpty() && !line.startsWith(url + "\t") && n++ < 200) out.append('\n').append(line);
        prefs.edit().putString(key, out.toString()).apply();
    }

    void list(String key, String title) {
        String data = prefs.getString(key, "");
        if (data.isEmpty()) { toast("Nothing here yet"); return; }
        String[] lines = data.split("\n");
        String[] names = new String[lines.length];
        for (int i = 0; i < lines.length; i++) names[i] = lines[i].substring(lines[i].indexOf('\t') + 1);
        AlertDialog d = new AlertDialog.Builder(this).setTitle(title)
                .setItems(names, (x, i) -> web.loadUrl(lines[i].split("\t")[0])).create();
        d.show();
        if (key.equals("marks")) d.getListView().setOnItemLongClickListener((a, v, i, id) -> {
            List<String> keep = new ArrayList<>(Arrays.asList(lines));
            keep.remove(i);
            prefs.edit().putString(key, String.join("\n", keep)).apply();
            d.dismiss();
            toast("Deleted");
            return true;
        });
    }

    void download(String url, String ua, String disposition, String mime, long length) {
        if (!url.startsWith("http")) { toast("This download type isn't supported"); return; }
        String perm = Manifest.permission.WRITE_EXTERNAL_STORAGE;
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{perm}, 1);
            toast("Allow storage, then tap download again");
            return;
        }
        String name = URLUtil.guessFileName(url, disposition, mime);
        DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
        r.addRequestHeader("User-Agent", ua);
        String cookie = CookieManager.getInstance().getCookie(url);
        if (cookie != null) r.addRequestHeader("Cookie", cookie);
        r.setMimeType(mime);
        r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
        ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
        toast("Downloading " + name);
    }

    final WebViewClient client = new WebViewClient() {
        @Override
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            String sc = String.valueOf(u.getScheme());
            if (sc.startsWith("http") || sc.equals("about") || sc.equals("data") || sc.equals("blob")) return false;
            try {
                Intent i = sc.equals("intent") ? Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME)
                        : new Intent(Intent.ACTION_VIEW, u);
                i.addCategory(Intent.CATEGORY_BROWSABLE);
                i.setComponent(null);
                i.setSelector(null);
                startActivity(i);
            } catch (Exception e) {
                toast("No app can open this link");
            }
            return true;
        }

        @Override
        public void onPageStarted(WebView v, String url, Bitmap icon) {
            if (v != web) return;
            if (!bar.hasFocus()) address();
            slide(true);
        }

        @Override
        public void onPageFinished(WebView v, String url) {
            if (url.startsWith("http")) save("history", v.getTitle(), url);
        }

        @Override
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail detail) {
            for (WebView w : new ArrayList<>(tabs)) close(w);
            toast("Page engine restarted");
            return true;
        }
    };

    final WebChromeClient chromeClient = new WebChromeClient() {
        @Override
        public void onProgressChanged(WebView v, int p) {
            if (v != web) return;
            progress.setProgress(p);
            progress.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE);
        }

        @Override
        public boolean onCreateWindow(WebView v, boolean dialog, boolean userGesture, Message msg) {
            if (!userGesture || prefs.getBoolean("nopop", false)) return false;
            ((WebView.WebViewTransport) msg.obj).setWebView(newTab(null));
            msg.sendToTarget();
            return true;
        }

        @Override
        public void onCloseWindow(WebView w) { holder.post(() -> close(w)); }

        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
            if (fileCb != null) fileCb.onReceiveValue(null);
            fileCb = cb;
            try {
                startActivityForResult(params.createIntent(), 2);
            } catch (ActivityNotFoundException e) {
                fileCb = null;
                return false;
            }
            return true;
        }

        @Override
        public void onShowCustomView(View view, CustomViewCallback cb) {
            full = view;
            fullCb = cb;
            chrome.setVisibility(View.GONE);
            view.setBackgroundColor(Color.BLACK);
            root.addView(view);
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }

        @Override
        public void onHideCustomView() {
            if (full == null) return;
            root.removeView(full);
            full = null;
            chrome.setVisibility(View.VISIBLE);
            bars();
            fullCb.onCustomViewHidden();
        }
    };

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request == 2 && fileCb != null) {
            fileCb.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            fileCb = null;
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String link = link(i);
        if (link != null) { hideTabs(); newTab(link); }
    }

    @Override
    protected void onPause() {
        super.onPause();
        StringBuilder urls = new StringBuilder();
        int current = 0, n = 0;
        for (WebView w : tabs) {
            if (w.getUrl() == null) continue;
            if (w == web) current = n;
            urls.append(w.getUrl()).append('\n');
            n++;
        }
        prefs.edit().putString("tabs", urls.toString()).putInt("current", current).apply();
    }

    @Override
    protected void onDestroy() {
        holder.removeAllViews();
        for (WebView w : tabs) w.destroy();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (full != null) chromeClient.onHideCustomView();
        else if (overview != null) hideTabs();
        else if (web.canGoBack()) web.goBack();
        else if (tabs.size() > 1) close(web);
        else super.onBackPressed();
    }
}

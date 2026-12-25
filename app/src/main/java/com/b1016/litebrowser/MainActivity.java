package com.b1016.litebrowser;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    static final String HOME = "https://duckduckgo.com/";
    final List<WebView> tabs = new ArrayList<>();
    WebView web;
    FrameLayout root, holder;
    LinearLayout main, findRow;
    EditText bar, findBox;
    ProgressBar progress;
    Button tabBtn;
    SharedPreferences prefs;
    ValueCallback<Uri[]> fileCb;
    View full;
    WebChromeClient.CustomViewCallback fullCb;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("data", 0);
        root = new FrameLayout(this);
        main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);

        LinearLayout top = new LinearLayout(this);
        button(top, "\u2039", v -> { if (web.canGoBack()) web.goBack(); });
        bar = new EditText(this);
        bar.setSingleLine();
        bar.setSelectAllOnFocus(true);
        bar.setHint("Search or type address");
        bar.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        bar.setImeOptions(EditorInfo.IME_ACTION_GO);
        bar.setOnEditorActionListener((v, id, e) -> {
            if (id == EditorInfo.IME_ACTION_GO || (e != null && e.getAction() == KeyEvent.ACTION_DOWN)) {
                go(bar.getText().toString().trim());
                return true;
            }
            return false;
        });
        top.addView(bar, new LinearLayout.LayoutParams(0, -2, 1));
        tabBtn = button(top, "1", v -> showTabs());
        button(top, "\u22EE", this::showMenu);
        main.addView(top);

        findRow = new LinearLayout(this);
        findBox = new EditText(this);
        findBox.setSingleLine();
        findBox.setHint("Find in page");
        findRow.addView(findBox, new LinearLayout.LayoutParams(0, -2, 1));
        button(findRow, "Find", v -> web.findAllAsync(findBox.getText().toString()));
        button(findRow, "Next", v -> web.findNext(true));
        button(findRow, "\u00D7", v -> { web.clearMatches(); findRow.setVisibility(View.GONE); });
        findRow.setVisibility(View.GONE);
        main.addView(findRow);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        main.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));
        holder = new FrameLayout(this);
        main.addView(holder, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(main);
        setContentView(root);

        String link = link(getIntent());
        newTab(link != null ? link : prefs.getString("last", HOME));
    }

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    Button button(LinearLayout row, String text, View.OnClickListener click) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(text);
        b.setTextSize(18);
        b.setAllCaps(false);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(0, 0, 0, 0);
        b.setOnClickListener(click);
        row.addView(b, new LinearLayout.LayoutParams(dp(46), -2));
        return b;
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
        else url = "https://duckduckgo.com/?q=" + Uri.encode(s);
        web.loadUrl(url);
        bar.clearFocus();
        ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(bar.getWindowToken(), 0);
    }

    WebView newTab(String url) {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportMultipleWindows(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        w.setWebViewClient(client);
        w.setWebChromeClient(chrome);
        w.setDownloadListener(this::download);
        tabs.add(w);
        show(w);
        if (url != null) w.loadUrl(url);
        return w;
    }

    void show(WebView w) {
        if (web != null && web != w) web.onPause();
        web = w;
        w.onResume();
        holder.removeAllViews();
        holder.addView(w);
        bar.setText(w.getUrl());
        progress.setVisibility(View.INVISIBLE);
        tabBtn.setText(String.valueOf(tabs.size()));
    }

    void close(WebView w) {
        int i = tabs.indexOf(w);
        if (i < 0) return;
        tabs.remove(i);
        holder.removeView(w);
        if (w == web) web = null;
        w.destroy();
        if (tabs.isEmpty()) newTab(HOME);
        else if (web == null) show(tabs.get(Math.max(0, i - 1)));
        else tabBtn.setText(String.valueOf(tabs.size()));
    }

    void showTabs() {
        String[] names = new String[tabs.size()];
        for (int i = 0; i < names.length; i++) {
            String t = tabs.get(i).getTitle();
            names[i] = (tabs.get(i) == web ? "\u25CF " : "") + (t == null || t.isEmpty() ? "New tab" : t);
        }
        new AlertDialog.Builder(this).setTitle("Tabs")
                .setItems(names, (d, i) -> show(tabs.get(i)))
                .setPositiveButton("New tab", (d, i) -> newTab(HOME))
                .setNegativeButton("Close current", (d, i) -> close(web))
                .show();
    }

    void showMenu(View anchor) {
        PopupMenu p = new PopupMenu(this, anchor);
        for (String s : new String[]{"Forward", "Reload", "New tab", "Add bookmark", "Bookmarks", "History",
                "Find in page", "Desktop site", "Share", "Downloads", "Clear browsing data"}) p.getMenu().add(s);
        p.setOnMenuItemClickListener(m -> {
            String url = web.getUrl();
            switch (m.getTitle().toString()) {
                case "Forward": if (web.canGoForward()) web.goForward(); break;
                case "Reload": web.reload(); break;
                case "New tab": newTab(HOME); break;
                case "Add bookmark": if (url != null) { save("marks", web.getTitle(), url); toast("Saved"); } break;
                case "Bookmarks": list("marks", "Bookmarks (hold to delete)"); break;
                case "History": list("history", "History"); break;
                case "Find in page": findRow.setVisibility(View.VISIBLE); findBox.requestFocus(); break;
                case "Desktop site": desktop(); break;
                case "Share":
                    startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, url), "Share"));
                    break;
                case "Downloads": startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); break;
                default:
                    prefs.edit().clear().apply();
                    CookieManager.getInstance().removeAllCookies(null);
                    WebStorage.getInstance().deleteAllData();
                    web.clearCache(true);
                    toast("Cleared");
            }
            return true;
        });
        p.show();
    }

    void desktop() {
        WebSettings s = web.getSettings();
        boolean on = s.getUserAgentString().contains("X11");
        s.setUserAgentString(on ? null : WebSettings.getDefaultUserAgent(this)
                .replaceAll("\\(Linux.*?\\)", "(X11; Linux x86_64)").replace(" Mobile", ""));
        web.reload();
        toast(on ? "Mobile site" : "Desktop site");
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
        public void onPageStarted(WebView v, String url, android.graphics.Bitmap icon) {
            if (v == web && !bar.hasFocus()) bar.setText(url);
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

    final WebChromeClient chrome = new WebChromeClient() {
        @Override
        public void onProgressChanged(WebView v, int p) {
            if (v != web) return;
            progress.setProgress(p);
            progress.setVisibility(p < 100 ? View.VISIBLE : View.INVISIBLE);
        }

        @Override
        public boolean onCreateWindow(WebView v, boolean dialog, boolean userGesture, Message msg) {
            if (!userGesture) return false;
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
            main.setVisibility(View.GONE);
            root.addView(view);
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }

        @Override
        public void onHideCustomView() {
            if (full == null) return;
            root.removeView(full);
            full = null;
            main.setVisibility(View.VISIBLE);
            getWindow().getDecorView().setSystemUiVisibility(0);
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
        if (link != null) newTab(link);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null && web.getUrl() != null) prefs.edit().putString("last", web.getUrl()).apply();
    }

    @Override
    public void onBackPressed() {
        if (full != null) chrome.onHideCustomView();
        else if (web.canGoBack()) web.goBack();
        else if (tabs.size() > 1) close(web);
        else super.onBackPressed();
    }
}

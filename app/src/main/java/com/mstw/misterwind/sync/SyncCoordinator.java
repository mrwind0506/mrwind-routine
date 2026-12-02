package com.mstw.misterwind.sync;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import com.mstw.misterwind.data.MstwdDatabase;
import com.mstw.misterwind.model.SyncMutation;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/** Free direct LAN sync. Pending changes remain in SQLite until a successful response. */
public final class SyncCoordinator {
    public interface Callback { void finished(boolean success, boolean changed, String message); }
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    private final Context context;
    private final SharedPreferences preferences;
    private final Handler main = new Handler(Looper.getMainLooper());
    public SyncCoordinator(Context context) {
        this.context = context.getApplicationContext();
        preferences = this.context.getSharedPreferences("desktop_sync", Context.MODE_PRIVATE);
    }
    public String address() { return preferences.getString("address", ""); }
    public String pairingKey() { return preferences.getString("key", ""); }
    public boolean configured() { return !address().isEmpty(); }
    public void configure(String address, String key) {
        String clean = address.trim().replaceAll("/+$", "");
        URI uri = URI.create(clean);
        if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme())) || uri.getHost() == null
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || (uri.getPath() != null && !uri.getPath().isEmpty())) {
            throw new IllegalArgumentException("请输入网页的 https:// 网址，或电脑的 http:// 局域网地址，不要包含额外路径");
        }
        preferences.edit().putString("address", clean).putString("key", key.trim()).apply();
    }
    public void disconnect() { preferences.edit().remove("address").remove("key").apply(); }
    public void sync(Callback callback) {
        if (!configured()) return;
        if (!RUNNING.compareAndSet(false, true)) {
            if (callback != null) main.post(() -> callback.finished(false,false,"同步正在进行，请稍后重试"));
            return;
        }
        final String endpoint = address(), key = pairingKey();
        WORKER.execute(() -> {
            MstwdDatabase db = new MstwdDatabase(context);
            List<SyncMutation> mutations = null;
            HttpURLConnection connection = null;
            boolean success = false, changed = false;
            String message;
            try {
                db.prepareSync();
                mutations = db.getPendingSyncMutations(300);
                JSONArray changes = new JSONArray();
                for (SyncMutation mutation : mutations) {
                    changes.put(new JSONObject().put("operation", mutation.operation).put("task", new JSONObject(mutation.payload)));
                }
                String device = preferences.getString("device", "");
                if (device.isEmpty()) { device = UUID.randomUUID().toString(); preferences.edit().putString("device", device).apply(); }
                byte[] bytes = new JSONObject().put("deviceId", device).put("changes", changes).toString().getBytes(StandardCharsets.UTF_8);
                connection = (HttpURLConnection) new URL(endpoint + "/api/sync").openConnection();
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(10000);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestMethod("POST");
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                if (!key.isEmpty()) connection.setRequestProperty("X-MW-Key", key);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (java.io.OutputStream output = connection.getOutputStream()) { output.write(bytes); }
                int status = connection.getResponseCode();
                if (status == 401) throw new IllegalStateException("配对密钥不正确，请重新连接网页或电脑");
                if (status != 200) throw new IllegalStateException("同步服务返回错误 " + status + "，改动仍保存在本机");
                ByteArrayOutputStream response = new ByteArrayOutputStream();
                try (InputStream input = connection.getInputStream()) {
                    byte[] buffer = new byte[8192]; int count;
                    while ((count = input.read(buffer)) != -1) {
                        response.write(buffer, 0, count);
                        if (response.size() > 8_000_000) throw new IllegalStateException("同步数据过大");
                    }
                }
                JSONArray tasks = new JSONObject(response.toString("UTF-8")).getJSONArray("tasks");
                changed = db.acceptSyncResponse(mutations, tasks);
                success = true;
                message = "同步完成 · " + tasks.length() + " 项 Todo / 日程";
            } catch (Exception error) {
                if (mutations != null) {
                    try { db.markSyncAttemptFailed(mutations); } catch (Exception ignored) { /* pending queue is retained */ }
                }
                message = error instanceof IllegalStateException ? error.getMessage() : "同步服务暂时不可达，改动已保存，将自动重试";
            } finally {
                if (connection != null) connection.disconnect();
                db.close(); RUNNING.set(false);
            }
            final boolean done = success, updated = changed; final String result = message;
            if (callback != null) main.post(() -> callback.finished(done, updated, result));
        });
    }
}

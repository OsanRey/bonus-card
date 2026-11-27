package ru.bonuscard.wallet;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

final class Http {
    static String request(String method, String url, String token, String body, String contentType) throws Exception {
        return request(method, url, token, body, contentType, 5);
    }
    private static String request(String method, String url, String token, String body, String contentType, int redirects) throws Exception {
        URL target = new URL(url);
        if (!"https".equals(target.getProtocol())) throw new IOException("Требуется HTTPS");
        HttpURLConnection connection = (HttpURLConnection) target.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(20000); connection.setReadTimeout(30000);
        connection.setRequestMethod(method);
        if (token != null) connection.setRequestProperty("Authorization", "OAuth " + token);
        try {
            if (body != null) {
                connection.setDoOutput(true); connection.setRequestProperty("Content-Type", contentType);
                try (OutputStream out = connection.getOutputStream()) { out.write(body.getBytes(StandardCharsets.UTF_8)); }
            }
            int status = connection.getResponseCode();
            if (status >= 300 && status < 400 && "GET".equals(method) && token == null && redirects > 0) {
                String location = connection.getHeaderField("Location");
                if (location != null) return request(method, new URL(target, location).toString(), null, null, null, redirects - 1);
            }
            if (status < 200 || status >= 300) throw new Failure(status);
            try (InputStream in = connection.getInputStream()) { return read(in); }
        } finally { connection.disconnect(); }
    }
    static String read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buffer = new byte[8192]; int count;
        while ((count = in.read(buffer)) != -1) {
            if (out.size() + count > 8 * 1024 * 1024) throw new IOException("Копия превышает 8 МБ");
            out.write(buffer, 0, count);
        }
        return out.toString("UTF-8");
    }
    static String encode(String value) { try { return URLEncoder.encode(value, "UTF-8"); } catch (Exception e) { throw new IllegalArgumentException(e); } }
    static final class Failure extends IOException {
        final int status;
        Failure(int status) { super(status == 401 ? "Войдите в Яндекс заново" : status == 403 ? "Яндекс не разрешил доступ к папке приложения" : "Ошибка сервиса: HTTP " + status); this.status = status; }
    }
}

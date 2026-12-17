package com.mycompany.email_guide.service;

import com.mycompany.email_guide.model.ContactRequest;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * SERVICE: Gửi email xác nhận qua Brevo HTTP API (cổng HTTPS 443).
 * Dùng HTTP API thay vì SMTP (587/465) để chạy ổn định trên Render Free.
 */
public class EmailService {

    private static final String BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";
    private static final String EMAIL_TEMPLATE_PATH = "/templates/confirmation-email.html";

    public boolean sendConfirmationEmail(ContactRequest contact) throws Exception {
        // Bước 1: Đọc API Key và email người gửi từ biến môi trường
        String apiKey = System.getenv("BREVO_API_KEY");
        String senderEmail = System.getenv("SENDER_EMAIL");

        if (apiKey == null || apiKey.isBlank() || senderEmail == null || senderEmail.isBlank()) {
            throw new IllegalStateException(
                    "Thiếu biến môi trường BREVO_API_KEY hoặc SENDER_EMAIL!"
            );
        }

        // Bước 2: Nạp template HTML từ resources và điền dữ liệu người dùng
        String htmlContent = loadEmailTemplate(contact);

        // Bước 3: Tạo JSON payload theo chuẩn Brevo API
        JSONObject payload = new JSONObject();
        payload.put("sender", new JSONObject()
                .put("name", "Java MVC Demo")
                .put("email", senderEmail));
        payload.put("to", new JSONArray()
                .put(new JSONObject()
                        .put("email", contact.getEmail())
                        .put("name", contact.getFullName())));
        payload.put("subject", "[Xác nhận] Đăng ký thành công từ Java MVC App");
        payload.put("htmlContent", htmlContent);

        // Bước 4: Gửi HTTPS POST Request qua cổng 443 bằng HttpClient (Java 17)
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BREVO_API_URL))
                .timeout(Duration.ofSeconds(15))
                .header("accept", "application/json")
                .header("content-type", "application/json")
                .header("api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        // Bước 5: Kiểm tra kết quả (Brevo trả 201 Created khi gửi thành công)
        if (response.statusCode() != 200 && response.statusCode() != 201) {
            throw new RuntimeException(
                    "Gửi email thất bại (" + response.statusCode() + "): " + response.body()
            );
        }

        return true;
    }

    private String loadEmailTemplate(ContactRequest contact) throws IOException {
        try (InputStream is = getClass().getResourceAsStream(EMAIL_TEMPLATE_PATH)) {
            if (is == null) {
                throw new IOException("Không tìm thấy file template: " + EMAIL_TEMPLATE_PATH);
            }
            String template = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            return template
                    .replace("{{fullName}}", escapeHtml(contact.getFullName()))
                    .replace("{{email}}", escapeHtml(contact.getEmail()));
        }
    }

    private String escapeHtml(String input) {
        if (input == null) {
            return "";
        }
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}

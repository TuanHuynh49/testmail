# Hướng Dẫn Tự Code Gửi Email & Deploy Lên Render (Java Web MVC)

Tài liệu này dùng làm kịch bản quay video hướng dẫn sinh viên tự code phần gửi email trong `EmailService.java` và deploy project Java Web (Servlet/JSP) lên **Render** mà vẫn gửi email thành công.

---

## 1. Tổng quan kiến trúc MVC của project

| Thành phần | File trong project | Vai trò |
| :--- | :--- | :--- |
| **Model** | `src/main/java/com/mycompany/email_guide/model/ContactRequest.java` | JavaBean lưu dữ liệu form (`fullName`, `email`). |
| **View** | `src/main/webapp/WEB-INF/views/contact.jsp` & `success.jsp` | Giao diện form nhập liệu và trang xác nhận. Đặt trong `WEB-INF` để ngăn truy cập trực tiếp bỏ qua Controller. |
| **Controller** | `src/main/java/com/mycompany/email_guide/controller/ContactServlet.java` | Xử lý `GET /contact` (mở form) và `POST /contact` (nhận form, validate, gọi `EmailService`, chuyển hướng View). |
| **Service** | `src/main/java/com/mycompany/email_guide/service/EmailService.java` | **Nơi bạn tự code tay phần gửi email trong video.** |

---

## 2. Tại sao gửi mail bằng Gmail SMTP bị lỗi khi lên Render Free?

> **Điểm cực kỳ quan trọng để nhấn mạnh cho sinh viên trong video!**

- Rất nhiều sinh viên dùng `Jakarta Mail` + `smtp.gmail.com` (cổng **587** hoặc **465**): chạy ở **Localhost thì gửi được**, nhưng deploy lên **Render Free** thì bị treo rồi báo lỗi **Connection Timeout**.
- **Nguyên nhân:** Render **chặn toàn bộ cổng SMTP outbound (25, 465, 587)** trên gói Free để chống spam.
- **Giải pháp chuẩn:** Gửi email thông qua **HTTP/HTTPS API (cổng 443)** của một dịch vụ Email miễn phí như **Brevo** (300 email/ngày miễn phí, cho phép dùng chính Gmail cá nhân làm người gửi, không cần mua tên miền riêng).
- Vì project dùng **Java 17**, ta dùng sẵn `java.net.http.HttpClient` tích hợp trong JDK — **không cần cài thêm thư viện Jakarta Mail**, gọn nhẹ và chạy mượt cả Localhost lẫn Render!

---

## 3. Chuẩn bị tài khoản Brevo (miễn phí, ~2 phút)

1. Truy cập [https://www.brevo.com](https://www.brevo.com) và đăng ký tài khoản miễn phí (dùng Gmail của bạn).
2. **Xác thực email gửi (Sender):**
   - Vào **Settings** (hoặc biểu tượng tên góc trên phải) → **Senders, Domains & Dedicated IPs** → **Senders**.
   - Kiểm tra Gmail đăng ký của bạn đã có trạng thái **Verified** (hoặc bấm **Add a sender** để thêm và xác nhận qua link gửi về Gmail).
3. **Lấy API Key:**
   - Vào **Settings** → **SMTP & API** → chọn tab **API Keys**.
   - Bấm **Generate a new API key** → đặt tên (ví dụ `email-guide-render`) → Copy lưu lại ngay chuỗi key (bắt đầu bằng `xkeysib-...`).
   - **Lưu ý bảo mật:** Không bao giờ hardcode API Key trực tiếp trong code rồi push lên GitHub (GitHub/Brevo sẽ tự động khóa key!). Luôn đọc qua **Biến môi trường (Environment Variables)**.

---

## 4. Hướng dẫn tự tay code phần gửi Email (`EmailService.java`)

Mở file `src/main/java/com/mycompany/email_guide/service/EmailService.java` và tự code theo 4 bước sau:

### Bước 1: Import các thư viện cần dùng
```java
package com.mycompany.email_guide.service;

import com.mycompany.email_guide.model.ContactRequest;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.json.JSONArray;
import org.json.JSONObject;
```

### Bước 2: Khai báo hằng số API và viết hàm `sendConfirmationEmail`
```java
public class EmailService {

    private static final String BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";

    public boolean sendConfirmationEmail(ContactRequest contact) throws Exception {
        // 1. Đọc biến môi trường (cài trên máy local hoặc trong Render Environment)
        String apiKey = System.getenv("BREVO_API_KEY");
        String senderEmail = System.getenv("SENDER_EMAIL");

        if (apiKey == null || apiKey.isBlank() || senderEmail == null || senderEmail.isBlank()) {
            throw new IllegalStateException(
                    "Thiếu biến môi trường BREVO_API_KEY hoặc SENDER_EMAIL!"
            );
        }

        // 2. Tạo nội dung HTML cho email (escape ký tự đặc biệt để tránh lỗi hiển thị)
        String htmlContent = """
                <div style="font-family: Arial, sans-serif; max-width: 600px; margin: 0 auto; padding: 20px; border: 1px solid #e2e8f0; border-radius: 12px;">
                    <h2 style="color: #4f46e5;">Xác nhận đăng ký thành công</h2>
                    <p>Xin chào <strong>%s</strong>,</p>
                    <p>Cảm ơn bạn đã điền biểu mẫu! Email xác nhận này chứng tỏ chức năng gửi email của ứng dụng Java Web MVC đã hoạt động thành công.</p>
                    <hr style="border: none; border-top: 1px solid #e2e8f0; margin: 20px 0;">
                    <p style="font-size: 12px; color: #64748b;">Email được gửi tự động từ ứng dụng Java Web MVC.</p>
                </div>
                """.formatted(
                escapeHtml(contact.getFullName())
        );

        // 3. Tạo JSON payload theo chuẩn Brevo API
        JSONObject payload = new JSONObject();
        payload.put("sender", new JSONObject()
                .put("name", "Java MVC Web App")
                .put("email", senderEmail));
        payload.put("to", new JSONArray()
                .put(new JSONObject()
                        .put("email", contact.getEmail())
                        .put("name", contact.getFullName())));
        payload.put("subject", "[Xác nhận] Đăng ký thành công từ Java MVC App");
        payload.put("htmlContent", htmlContent);

        // 4. Gửi HTTPS POST Request qua cổng 443 bằng HttpClient có sẵn của Java 17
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

        // 5. Kiểm tra kết quả trả về (Brevo trả 201 Created khi gửi thành công)
        if (response.statusCode() != 200 && response.statusCode() != 201) {
            throw new RuntimeException(
                    "Brevo API lỗi (" + response.statusCode() + "): " + response.body()
            );
        }

        return true;
    }

    private String escapeHtml(String input) {
        if (input == null) return "";
        return input
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("\n", "<br>");
    }
}
```

### Cách test ở Localhost (NetBeans / Windows)
- Trước khi chạy server Tomcat trên NetBeans, thêm 2 biến môi trường hệ thống (System Environment Variables) rồi khởi động lại NetBeans:
  - `BREVO_API_KEY` = `xkeysib-...`
  - `SENDER_EMAIL` = `email-gmail-da-verify-tren-brevo@gmail.com`
- Chạy project → mở `http://localhost:8080/email_guide` → điền form → kiểm tra hộp thư đến!

---

## 5. Hướng dẫn Deploy lên Render (Docker + Tomcat 10.1)

Project đã được cấu hình sẵn file `Dockerfile` (tự động build `.war` bằng Maven JDK 17 và chạy trên Tomcat 10.1 ở cổng `8080`).

### Các bước thực hiện trên video:
1. **Đưa code lên GitHub:**
   ```bash
   git init
   git add .
   git commit -m "Java MVC form with email service and Dockerfile"
   git branch -M main
   git remote add origin https://github.com/<username>/<repo-name>.git
   git push -u origin main
   ```
   *(Nhắc sinh viên: kiểm tra kỹ không có API Key trong code trước khi push!)*

2. **Tạo Web Service trên Render:**
   - Truy cập [https://dashboard.render.com](https://dashboard.render.com) → bấm **New +** → chọn **Web Service**.
   - Kết nối repository GitHub vừa tạo.
   - Cấu hình:
     - **Name:** `email-guide-mvc` (tùy chọn)
     - **Language / Runtime:** chọn **Docker** (Render tự nhận diện `Dockerfile` ở thư mục gốc).
     - **Instance Type:** chọn **Free**.

3. **Thêm Biến Môi Trường (Environment Variables) trên Render:**
   - Kéo xuống mục **Environment Variables** → bấm **Add Environment Variable**:
     - `BREVO_API_KEY` = `xkeysib-...` (API key từ Brevo)
     - `SENDER_EMAIL` = `email-da-xac-thuc@gmail.com`

4. **Deploy & Kiểm thử:**
   - Bấm **Create Web Service** và đợi Render build Docker image (~2-3 phút cho lần đầu).
   - Khi trạng thái chuyển sang **Live**, mở link `https://<ten-app>.onrender.com`.
   - Nhập form với một địa chỉ email thật → bấm **Gửi thông tin & Nhận Email** → mở hộp thư kiểm tra email xác nhận đã về!

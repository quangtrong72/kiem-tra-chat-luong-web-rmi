# Distributed Uptime & SEO Checker (Java RMI + Callback + Spring Boot + PostgreSQL)

Hệ thống kiểm tra trạng thái hoạt động (Uptime), tầng mạng (`InetAddress` DNS/Ping), chứng chỉ SSL/TLS và chấm điểm SEO phân tán theo mô hình Client–Server kết hợp Java RMI Callback, SSE Real-time và cảnh báo Discord.

## Kiến trúc Maven Multi-Module (Java 17)
- `shared-rmi`: Contract RMI (`ServerRemoteInterface`, `WorkerCallbackInterface`) và các DTO (`Serializable`).
- `server-web`: Spring Boot Web Dashboard + REST API + SSE (`/api/stream`) + Java RMI Registry (`1099`) & Remote Object (`1100`) + PostgreSQL + Discord Webhook Alert.
- `worker-client`: Ứng dụng Java Swing nhận việc qua RMI Callback (cổng cố định mặc định `1101`), quét song song 5 luồng, gửi telemetry CPU/RAM theo heartbeat 10s.
- `database/schema.sql`: Script khởi tạo bảng PostgreSQL và 3 tài khoản worker mẫu (`worker1`, `worker2`, `worker3` / `123456`).

## Build dự án
```powershell
mvn clean package
```

## Chạy trên 2 máy tính (giữ Windows Firewall BẬT)

### 1. Mở cổng Inbound trên Firewall (PowerShell Administrator)
- **Máy Server (Máy A)**:
  ```powershell
  netsh advfirewall firewall add rule name="Uptime-Server-Web-8080" dir=in action=allow protocol=TCP localport=8080
  netsh advfirewall firewall add rule name="Uptime-Server-RMI-Registry-1099" dir=in action=allow protocol=TCP localport=1099
  netsh advfirewall firewall add rule name="Uptime-Server-RMI-Object-1100" dir=in action=allow protocol=TCP localport=1100
  ```
- **Máy Worker (Máy B)**:
  ```powershell
  netsh advfirewall firewall add rule name="Uptime-Worker-Callback-1101-1105" dir=in action=allow protocol=TCP localport=1101-1105
  ```

### 2. Chạy Server trên Máy A (thay `192.168.1.10` bằng IP Wi-Fi Máy A)
1. Tạo database PostgreSQL `uptime_checker` và chạy file `database/schema.sql`.
2. Cập nhật username/password PostgreSQL trong `server-web/src/main/resources/application.properties` nếu cần.
3. Khởi chạy Server:
   ```powershell
   java -jar server-web/target/server-web-1.0.0-SNAPSHOT.jar --rmi.hostname=192.168.1.10
   ```
   *(Tùy chọn bật cảnh báo Discord: thêm `--discord.webhook.url="https://discord.com/api/webhooks/..."`)*
4. Mở Web Dashboard tại `http://192.168.1.10:8080`.

### 3. Chạy Worker trên Máy B (thay `192.168.1.20` bằng IP Wi-Fi Máy B)
```powershell
java -Djava.rmi.server.hostname=192.168.1.20 -jar worker-client/target/worker-client-1.0.0-SNAPSHOT.jar
```
Nhập **Server IP**: `192.168.1.10`, **RMI Port**: `1099`, **Callback Port**: `1101`, **Username**: `worker2`, **Password**: `123456` rồi bấm **Kết nối & Đăng ký Callback**.

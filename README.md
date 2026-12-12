# Distributed Uptime & SEO Checker

Hệ thống giám sát **Uptime, tầng mạng (`InetAddress` DNS/Ping), chứng chỉ SSL/TLS và chấm điểm SEO** phân tán theo mô hình **Client–Server kết hợp Java RMI Callback**, đẩy kết quả **Real-time (SSE)** lên Web Dashboard, lưu trữ **PostgreSQL** và cảnh báo tự động qua **Discord Webhook**.

## Kiến trúc Maven Multi-Module (Java 17)
- `shared-rmi`: Contract RMI (`ServerRemoteInterface`, `WorkerCallbackInterface`) và các DTO (`Serializable`).
- `server-web`: Spring Boot Web Dashboard (`8080`) + REST API + SSE (`/api/stream`) + RMI Registry (`1099`) & RMI Server Object (`1100`) + PostgreSQL + Discord Alert.
- `worker-client`: Ứng dụng Java Swing nhận việc qua RMI Callback (cổng cố định mặc định `1101`), quét song song 5 luồng, gửi telemetry CPU/RAM theo heartbeat 10 giây.
- `database/schema.sql`: Script tạo bảng PostgreSQL và 3 tài khoản test (`worker1`, `worker2`, `worker3` — mật khẩu `123456`).

---

## Yêu cầu chuẩn bị trên cả 2 máy
1. Cài **Java 17 trở lên** (`java -version`).
2. **Máy 1 (Server)**: cài thêm **PostgreSQL** và **Maven** (để build).
3. **Máy 2 (Worker)**: chỉ cần Java 17+ (có thể `git clone` + `mvn clean package`, hoặc copy trực tiếp file `worker-client-1.0.0-SNAPSHOT.jar` từ Máy 1).
4. Cho cả 2 máy kết nối **cùng một mạng Wi-Fi** (hoặc phát **Mobile Hotspot** từ điện thoại/laptop nếu Wi-Fi trường chặn 2 máy `ping` nhau).

---

## Chạy nhanh cả Server và Worker trên 1 máy (`localhost`)
Nếu chỉ cần chạy test trên **1 máy tính duy nhất** (không cần mở cổng Firewall hay truyền IP LAN):

1. Tạo database PostgreSQL `uptime_checker`, chạy file `database/schema.sql`, kiểm tra user/password trong `server-web/src/main/resources/application.properties`.
2. Build dự án:
   ```powershell
   mvn clean package
   ```
3. **Terminal 1 — Chạy Server**:
   ```powershell
   java -jar server-web/target/server-web-1.0.0-SNAPSHOT.jar
   ```
   *(Có bật Discord Alert: thêm `"--discord.webhook.url=https://discord.com/api/webhooks/..."` ở cuối lệnh)*
   Mở trình duyệt vào **`http://localhost:8080`**.
4. **Terminal 2, 3, 4 — Mở 1 đến 3 Worker Client**:
   ```powershell
   java -jar worker-client/target/worker-client-1.0.0-SNAPSHOT.jar
   ```
   Trên từng cửa sổ Swing giữ nguyên **Server IP** `127.0.0.1`, **RMI Port** `1099`, mật khẩu `123456`, chỉ đổi:
   - Cửa sổ 1: **Callback Port** `1101` — **Username** `worker1`
   - Cửa sổ 2: **Callback Port** `1102` — **Username** `worker2`
   - Cửa sổ 3: **Callback Port** `1103` — **Username** `worker3`

---

## Chạy trên 2 máy tính (giữ Windows Firewall BẬT)

### Bước 1: Lấy địa chỉ IP Wi-Fi của cả 2 máy
Mở PowerShell trên từng máy và gõ:
```powershell
ipconfig
```
Tìm mục **Wireless LAN adapter Wi-Fi** → lấy dòng **IPv4 Address** *(bỏ qua các IP ảo của VMware/VirtualBox như `192.168.56.1`, `192.168.58.1`, `192.168.146.1`...)*:
- Ví dụ **IP Máy 1 (Server)**: `192.168.2.159`
- Ví dụ **IP Máy 2 (Worker)**: `192.168.2.149`

*(Kiểm tra thông mạng: từ Máy 2 chạy `ping <IP_MAY_1>`, thấy `Reply from ...` là OK).*

---

## Bước 2: Mở cổng trên Windows Firewall (giữ tường lửa BẬT)
Mở **PowerShell bằng quyền Administrator** trên từng máy rồi chạy đúng lệnh tương ứng:

### Trên Máy 1 (Server) — mở cổng `8080`, `1099`, `1100` (và `1101-1105` nếu chạy thêm Worker trên Máy 1):
```powershell
netsh advfirewall firewall add rule name="Uptime-Server-Web-8080" dir=in action=allow protocol=TCP localport=8080
netsh advfirewall firewall add rule name="Uptime-Server-RMI-Registry-1099" dir=in action=allow protocol=TCP localport=1099
netsh advfirewall firewall add rule name="Uptime-Server-RMI-Object-1100" dir=in action=allow protocol=TCP localport=1100
netsh advfirewall firewall add rule name="Uptime-Worker-Callback-1101-1105" dir=in action=allow protocol=TCP localport=1101-1105
```

### Trên Máy 2 (Worker) — mở dải cổng Callback `1101-1105`:
```powershell
netsh advfirewall firewall add rule name="Uptime-Worker-Callback-1101-1105" dir=in action=allow protocol=TCP localport=1101-1105
```

---

## Bước 3: Chạy Server trên Máy 1 (`<IP_MAY_1>`)

### 3.1. Khởi tạo Database PostgreSQL
1. Tạo database tên `uptime_checker` trong pgAdmin/psql.
2. Chạy toàn bộ file `database/schema.sql` trong database `uptime_checker`.
3. Kiểm tra `spring.datasource.username` và `spring.datasource.password` trong `server-web/src/main/resources/application.properties` cho đúng với PostgreSQL trên Máy 1.

### 3.2. Build toàn bộ dự án
```powershell
mvn clean package
```

### 3.3. Khởi chạy Server
*(Thay `<IP_MAY_1>` bằng IP Wi-Fi thực tế của Máy 1, nhớ giữ dấu ngoặc kép `""` trong PowerShell)*:
```powershell
java -jar server-web/target/server-web-1.0.0-SNAPSHOT.jar "--rmi.hostname=<IP_MAY_1>"
```
Nếu muốn bật thêm cảnh báo **Discord Webhook** ngay khi chạy:
```powershell
java -jar server-web/target/server-web-1.0.0-SNAPSHOT.jar "--rmi.hostname=<IP_MAY_1>" "--discord.webhook.url=https://discord.com/api/webhooks/..."
```
- Khi thấy log:
  - `ServerRemoteImpl exported on fixed RMI port 1100 (hostname=<IP_MAY_1>)`
  - `RMI registry started on <IP_MAY_1>:1099, bound 'UptimeRmiServer'`
  là Server đã sẵn sàng.
- Mở Web Dashboard trên trình duyệt:
  - Máy 1: `http://localhost:8080`
  - Máy 2: `http://<IP_MAY_1>:8080`

### 3.4. (Tùy chọn) Mở thêm 1 Worker trên Máy 1
```powershell
java "-Djava.rmi.server.hostname=<IP_MAY_1>" -jar worker-client/target/worker-client-1.0.0-SNAPSHOT.jar
```
Nhập **Server IP**: `<IP_MAY_1>`, **RMI Port**: `1099`, **Callback Port**: `1101`, **Username**: `worker1`, **Password**: `123456` → bấm **Kết nối & Đăng ký Callback**.

---

## Bước 4: Tải code & Chạy Worker trên Máy 2 (`<IP_MAY_2>`)

### 4.1. Lấy code về và build
```powershell
git clone https://github.com/quangtrong72/kiem-tra-chat-luong-web-rmi.git
cd kiem-tra-chat-luong-web-rmi
mvn clean package
```

### 4.2. Khởi chạy Worker trên Máy 2
*(Thay `<IP_MAY_2>` bằng IP Wi-Fi thực tế của Máy 2, **bắt buộc bọc dấu ngoặc kép `""`** quanh `-D...` trong PowerShell)*:
```powershell
java "-Djava.rmi.server.hostname=<IP_MAY_2>" -jar worker-client/target/worker-client-1.0.0-SNAPSHOT.jar
```
Trên giao diện Swing nhập:
- **Server IP**: `<IP_MAY_1>` *(IP Wi-Fi của Máy 1)*
- **RMI Port**: `1099`
- **Callback Port**: `1101`
- **Username**: `worker2`
- **Password**: `123456`
- Bấm **Kết nối & Đăng ký Callback**.

### 4.3. Mở thêm Worker thứ 2 trên cùng Máy 2 (nếu cần)
Mở thêm 1 cửa sổ PowerShell mới, chạy lại đúng lệnh ở mục **4.2**, nhưng trên giao diện Swing đổi:
- **Callback Port**: `1102` *(mỗi cửa sổ trên cùng 1 máy dùng 1 cổng khác nhau trong `1101–1105`)*
- **Username**: `worker3` *(dùng tài khoản khác với các Worker đang online)*

---

## Xử lý nhanh các lỗi thường gặp
| Lỗi gặp phải | Nguyên nhân & Cách khắc phục |
| :--- | :--- |
| `Error: Could not find or load main class .rmi.server.hostname=...` | PowerShell tách dấu chấm trong `-D...` → bọc ngoặc kép `"-Djava.rmi.server.hostname=<IP>"`. |
| Worker đăng nhập hiện online trên Web nhưng không nhận việc khi bấm quét | Sai IP ở `-Djava.rmi.server.hostname` (lấy nhầm IP ảo VMware/VirtualBox) hoặc chưa mở cổng Firewall `1101-1105` trên Máy 2. |
| Worker báo `Connection refused` tới `127.0.0.1` | Máy 1 chưa truyền `"--rmi.hostname=<IP_MAY_1>"` khi chạy `server-web`. |
| 2 máy không `ping` được nhau dù cùng Wi-Fi | Wi-Fi bật *Client Isolation* → phát **Mobile Hotspot** từ điện thoại/laptop cho cả 2 máy cùng bắt. |

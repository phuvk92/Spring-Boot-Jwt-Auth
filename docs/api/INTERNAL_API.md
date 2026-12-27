# PCUT Internal & User Management API Documentation (`accountSupport`)

Tài liệu đặc tả hợp đồng API cho cờ phân loại **Tài khoản hỗ trợ (`accountSupport`)** trên hệ thống **PCUT Admin** (`Cutting-Admin`), áp dụng cho cả **Admin User Management APIs (`/api/users`)** và **Internal APIs (`/api/internal/auth/*`, `/api/v1/profile`)** phục vụ App Client máy cắt.

---

## 1. OpenAPI Schema Definition

```yaml
accountSupport:
  type: boolean
  default: false
  description: Indicates whether the authenticated account is designated as a support account by an administrator.
  example: true
```

### Field Specification

| Thuộc tính | Giá trị |
|---|---|
| **Field Name** | `accountSupport` (DB column: `users.account_support`) |
| **Data Type** | `boolean` (`NOT NULL DEFAULT FALSE` trong PostgreSQL) |
| **Default Value** | `false` |
| **Allowed Values** | JSON boolean `true` hoặc `false` (không chấp nhận `null`, `"true"`, `"false"`, `"yes"`, `"no"` hoặc số trong Request body) |
| **Applicable Roles** | Chỉ `USER` và `AGENT` được phép đặt `true` hoặc `false`. Tài khoản `ADMIN` **luôn luôn** có `accountSupport = false`. |
| **Permission Requirements** | Chỉ `ADMIN` được phép thiết lập, cập nhật hoặc lọc theo `accountSupport`. `AGENT` và `USER` không được thiết lập hoặc thay đổi cờ này (kể cả qua Internal API). |
| **Business Meaning** | Phân loại tài khoản hỗ trợ để App Client nhận diện và hiển thị/xử lý theo nghiệp vụ phía Client. **Không** tạo role `SUPPORT` trên Keycloak, **không** tự động cấp thêm quyền, **không** miễn phí lượt cắt, **không** bỏ qua thời hạn tài khoản hay giới hạn thiết bị. |

---

## 2. Admin User Management APIs (`/api/users`)

### 2.1. Create User — `POST /api/users` (ADMIN only cho `accountSupport`)

- **Request Schema rule**:
  - `accountSupport` không bắt buộc; mặc định `false` khi không truyền.
  - Phải là boolean `true` / `false` nếu được truyền.
  - Truyền `"accountSupport": null` hoặc sai kiểu (`"yes"`, `"true"`, `1`) -> `400 Bad Request`.
  - `role = "ADMIN"` kèm `accountSupport = true` -> `400 Bad Request` (`ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED`).
  - `AGENT` truyền `accountSupport` khi tạo thợ -> `403 Forbidden` (`FORBIDDEN`).

**Request Example:**
```json
{
  "username": "support01",
  "email": "support01@pcut.vn",
  "password": "user2026",
  "role": "USER",
  "dealerId": 4,
  "accountSupport": true
}
```

**Response Example (`201 Created`):**
```json
{
  "id": 101,
  "username": "support01",
  "email": "support01@pcut.vn",
  "role": "USER",
  "dealerId": 4,
  "enabled": true,
  "accountSupport": true
}
```

### 2.2. Update User — `PUT /api/users/{id}`

- **Request Schema rule**:
  - **Không truyền field `accountSupport`**: Giữ nguyên giá trị hiện tại trong PostgreSQL.
  - **`true`**: Đánh dấu là tài khoản hỗ trợ (chỉ `ADMIN`, và tài khoản đích không phải `ADMIN`).
  - **`false`**: Bỏ đánh dấu tài khoản hỗ trợ (chỉ `ADMIN`).
  - **`null`**: Không hợp lệ (`400 Bad Request`, `INVALID_ACCOUNT_SUPPORT`).
  - Khi đổi `role` từ `USER`/`AGENT` sang `ADMIN` (qua `PUT /api/users/{id}` hoặc `PATCH /api/users/{id}/role`), hệ thống tự động reset `accountSupport = false`.

### 2.3. Inline Toggle Support Account — `PATCH /api/v2/users/{userId}/account-support` (ADMIN only)

Cập nhật trực tiếp riêng thuộc tính `accountSupport` mà không cần gửi lại toàn bộ thông tin User và **không** làm thay đổi mật khẩu, vai trò, đại lý, thời hạn tài khoản hay trạng thái kích hoạt.

- **Authorization**: Bắt buộc role **`ADMIN`** (`AGENT` và `USER` -> `403 Forbidden`).
- **Validation**:
  - `accountSupport` bắt buộc, chỉ chấp nhận JSON boolean `true` hoặc `false` (`null`, `"yes"`, `"true"`, `1` -> `400 Bad Request`, code `INVALID_ACCOUNT_SUPPORT`).
  - Không cho phép đánh dấu `accountSupport = true` cho tài khoản `ADMIN` -> `400 Bad Request`, code `ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED`.
  - Tài khoản không tồn tại hoặc đã bị xóa mềm -> `404 Not Found`.
- **Audit & Sync**:
  - Khi giá trị thực sự thay đổi, hệ thống ghi Audit Log `ACCOUNT_SUPPORT_UPDATED`.
  - Giá trị được lưu trực tiếp vào `users.account_support` trên PostgreSQL; mọi lần gọi tiếp theo tới `GET /api/users`, `GET /api/users/{id}`, `GET /api/v1/profile`, `POST /api/internal/auth/login` và `/refresh` phản ánh ngay giá trị mới.

**Request Example:**
```json
{
  "accountSupport": true
}
```

**Response Example (`200 OK`):**
```json
{
  "id": 101,
  "accountSupport": true
}
```

### 2.4. List & Filter Users — `GET /api/users` & `GET /api/users/stats`

- Query param bổ sung (chỉ `ADMIN`): `accountSupport` (`Boolean`, optional)
  - `accountSupport=true`: Chỉ trả về tài khoản hỗ trợ (`account_support = true`).
  - `accountSupport=false`: Chỉ trả về tài khoản thông thường (`account_support = false`).
  - Không truyền `accountSupport`: Giữ nguyên toàn bộ danh sách theo phạm vi hiện tại.
  - Lọc thực thi tại PostgreSQL trước khi phân trang (`page`, `size`) và tính `totalElements`.
  - `AGENT` truyền `accountSupport` query param -> `403 Forbidden` (`FORBIDDEN`).

---

## 3. Internal APIs for App Client

Các endpoint Internal API trả về thông tin tài khoản cho App Client **luôn luôn** bao gồm trường `accountSupport` kiểu boolean (`true` hoặc `false`, không bao giờ `null` và không bị ẩn khi bằng `false`):

1. **`POST /api/internal/auth/login`** — trường `user.accountSupport` trong `InternalLoginResponse`
2. **`POST /api/internal/auth/refresh`** & **`POST /api/internal/auth/refresh-token`** — trường `user.accountSupport` trong `InternalLoginResponse`
3. **`GET /api/v1/profile`** — trường `user.accountSupport` trong `ProfileResponse.user`

> Các endpoint khác như `GET /api/internal/v2/branding` hay tải/cắt SVG không chứa object user nên không thay đổi schema. Không tồn tại Internal API nào cho phép App Client cập nhật `accountSupport`.

### 3.1. Response Example (`accountSupport = true` — Support Account)

#### `POST /api/internal/auth/login` & `/api/internal/auth/refresh`
```json
{
  "accessToken": "<jwt-access-token>",
  "refreshToken": "<jwt-refresh-token>",
  "tokenType": "Bearer",
  "expiresIn": 3600,
  "refreshExpiresIn": 0,
  "user": {
    "id": 101,
    "username": "support01",
    "displayName": "Support Technician",
    "dealerId": 4,
    "dealerName": "Film Da Nang Auto",
    "role": "USER",
    "expirationDate": "2027-10-06",
    "isExpired": false,
    "enabled": true,
    "allocatedDays": 360,
    "accountSupport": true
  },
  "dealer": null
}
```

#### `GET /api/v1/profile`
```json
{
  "user": {
    "id": 101,
    "username": "support01",
    "displayName": "Support Technician",
    "role": "USER",
    "email": "support01@pcut.vn",
    "phone": null,
    "expirationDate": "2027-10-06",
    "isExpired": false,
    "allocatedDays": 360,
    "accountSupport": true
  },
  "dealer": {
    "id": 4,
    "code": "DL-0133",
    "name": "Film Da Nang Auto"
  },
  "plan": null,
  "quota": null,
  "devices": []
}
```

### 3.2. Response Example (`accountSupport = false` — Regular Account)

```json
{
  "accessToken": "<jwt-access-token>",
  "refreshToken": "<jwt-refresh-token>",
  "tokenType": "Bearer",
  "expiresIn": 3600,
  "refreshExpiresIn": 0,
  "user": {
    "id": 102,
    "username": "user01",
    "displayName": "Regular Cutter",
    "dealerId": 4,
    "dealerName": "Film Da Nang Auto",
    "role": "USER",
    "expirationDate": "2027-10-06",
    "isExpired": false,
    "enabled": true,
    "allocatedDays": 360,
    "accountSupport": false
  },
  "dealer": null
}
```

---

## 4. Cache Behavior, Backward Compatibility & Error Responses

### Data Consistency & Cache Behavior
- **PostgreSQL là Single Source of Truth** (`users.account_support`). Thuộc tính này không phụ thuộc JWT claim nên không yêu cầu người dùng đăng xuất để đồng bộ.
- Ngay sau khi `ADMIN` bật/tắt `accountSupport` (qua checkbox inline `PATCH /api/v2/users/{userId}/account-support`, `POST /api/users` hoặc `PUT /api/users/{id}`), các lần gọi tiếp theo tới `GET /api/users`, `GET /api/users/{id}`, `GET /api/v1/profile`, `POST /api/internal/auth/refresh` và `POST /api/internal/auth/login` đều đọc trực tiếp từ PostgreSQL và trả ngay giá trị mới.

### Backward Compatibility & Client Integration Instructions
- **Server -> App Client cũ**: Field `accountSupport` được bổ sung theo hướng **additive**; toàn bộ field cũ, HTTP status code, cấu trúc token và luồng thiết bị giữ nguyên. Các JSON parser dung thứ field lạ (`System.Text.Json`, `Newtonsoft.Json` mặc định) tiếp tục hoạt động bình thường.
- **App Client mới -> Backend cũ**: Nếu response từ Backend chưa có trường `accountSupport`, App Client phải fallback giá trị mặc định **`false`**.
- Client nên làm mới thông tin qua `GET /api/v1/profile` hoặc `POST /api/internal/auth/refresh` để cập nhật trạng thái `user.accountSupport` mà không cần buộc đăng xuất.

### Error Responses

| HTTP Status | `code` | Nguyên nhân |
|---|---|---|
| `400 Bad Request` | `INVALID_ACCOUNT_SUPPORT` | Truyền `"accountSupport": null` hoặc sai kiểu dữ liệu trong request |
| `400 Bad Request` | `ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED` | Cố tình gán `accountSupport = true` cho tài khoản có role `ADMIN` |
| `403 Forbidden` | `FORBIDDEN` | `AGENT` hoặc `USER` gửi `accountSupport` khi tạo/cập nhật hoặc lọc danh sách tài khoản hỗ trợ |

---

## 5. API Changelog

- **2026-12-27 (v2)**: Added `PATCH /api/v2/users/{userId}/account-support` (ADMIN-only inline toggle) with strict boolean validation, Audit Log (`ACCOUNT_SUPPORT_UPDATED`), and immediate Internal API sync.
- **2026-12-27**: Added `accountSupport` boolean field to applicable Internal API account responses and Admin user management APIs.

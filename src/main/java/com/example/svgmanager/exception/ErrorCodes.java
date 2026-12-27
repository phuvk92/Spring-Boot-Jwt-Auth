package com.example.svgmanager.exception;

/**
 * Mã lỗi trong trường {@code code} của ErrorResponse.
 * Tên trùng với hợp đồng của Pcut-Client ({@code contracts/openapi.yaml}) — đổi tên là client hiểu sai.
 */
public final class ErrorCodes {

    /** Tài khoản đã đủ số máy đăng ký (F-57). */
    public static final String SESSION_LIMIT = "SESSION_LIMIT";
    /** Máy đã bị gỡ khỏi tài khoản, hoặc phiên không còn gắn với máy nào đang hoạt động. */
    public static final String SESSION_REVOKED = "SESSION_REVOKED";
    /** Request của app cắt thiếu định danh thiết bị. */
    public static final String DEVICE_REQUIRED = "DEVICE_REQUIRED";
    /** Tài khoản thợ (USER) đăng nhập trang quản trị web. */
    public static final String USER_WEB_LOGIN_FORBIDDEN = "USER_WEB_LOGIN_FORBIDDEN";
    /** Keycloak không phản hồi. */
    public static final String AUTH_SERVICE_UNAVAILABLE = "AUTH_SERVICE_UNAVAILABLE";
    /** Tài khoản người dùng đã hết hạn sử dụng. */
    public static final String USER_ACCOUNT_EXPIRED = "USER_ACCOUNT_EXPIRED";
    /** Tài khoản người dùng đã bị vô hiệu hóa hoặc ngừng kích hoạt. */
    public static final String ACCOUNT_DISABLED = "ACCOUNT_DISABLED";
    /** GET /api/v1/files/{id}/parts với id không tồn tại — khác với "file không có part nào" (mảng rỗng). */
    public static final String FILE_NOT_FOUND = "FILE_NOT_FOUND";
    /** Tạo/đổi tên node xe trùng tên node khác trong cùng cha (V15). */
    public static final String NODE_NAME_TAKEN = "NODE_NAME_TAKEN";
    /** Upload/sửa part file gửi nhiều hơn một mẫu xe — board 30/09: một file một mẫu xe. */
    public static final String ONE_VEHICLE_PER_FILE = "ONE_VEHICLE_PER_FILE";
    /** Upload kho part file với định dạng không phải SVG (SA-DanhMucXe-v2 Q7). */
    public static final String UNSUPPORTED_FORMAT = "UNSUPPORTED_FORMAT";
    /** SVG không khai đơn vị (width/height + viewBox) — server không hỏi lại được thợ (DS-108). */
    public static final String SVG_UNITS_MISSING = "SVG_UNITS_MISSING";
    /** GET /api/v1/designs/{id}/versions với id không tồn tại hoặc không phải bản của user — khác với mảng rỗng. */
    public static final String DESIGN_NOT_FOUND = "DESIGN_NOT_FOUND";
    /** Upload/sửa part file thiếu cả hai bản nested và raw (SA-DanhMucXe-v2 §8). */
    public static final String FILE_REQUIRED = "FILE_REQUIRED";
    /** Khai khổ cắt chỉ một trong hai trường (epic NGO-399). */
    public static final String CUT_AREA_INCOMPLETE = "CUT_AREA_INCOMPLETE";
    /** Khổ cắt ngoài giới hạn: chiều dài 100–50000 mm, khổ phim 100–2000 mm (epic NGO-399). */
    public static final String CUT_AREA_OUT_OF_RANGE = "CUT_AREA_OUT_OF_RANGE";
    /** Bản làm việc vượt quá dung lượng tối đa cho phép (20 MB) — F-36. */
    public static final String DESIGN_TOO_LARGE = "DESIGN_TOO_LARGE";
    /** Payload bản làm việc rỗng hoặc không hợp lệ — F-36. */
    public static final String DESIGN_INVALID = "DESIGN_INVALID";

    /** Không tìm thấy bản lưu file SVG của người dùng. */
    public static final String USER_FILE_NOT_FOUND = "USER_FILE_NOT_FOUND";
    /** Không tìm thấy quyền chia sẻ file SVG. */
    public static final String USER_FILE_SHARE_NOT_FOUND = "USER_FILE_SHARE_NOT_FOUND";
    /** Quyền chia sẻ file SVG cho người dùng đã tồn tại. */
    public static final String USER_FILE_SHARE_ALREADY_EXISTS = "USER_FILE_SHARE_ALREADY_EXISTS";
    /** Không có quyền thực hiện thao tác chia sẻ hoặc truy cập file chia sẻ. */
    public static final String USER_FILE_SHARE_FORBIDDEN = "USER_FILE_SHARE_FORBIDDEN";
    /** Người dùng nhận quyền chia sẻ không hợp lệ hoặc không tồn tại. */
    public static final String INVALID_SHARE_TARGET = "INVALID_SHARE_TARGET";
    /** Không thể chia sẻ file cho chính mình. */
    public static final String CANNOT_SHARE_TO_SELF = "CANNOT_SHARE_TO_SELF";

    /** File SVG vi phạm chính sách bảo mật (XSS, XXE, SSRF, Active Content, etc.). */
    public static final String SVG_SECURITY_VALIDATION_FAILED = "SVG_SECURITY_VALIDATION_FAILED";
    /** File SVG vượt quá giới hạn kích thước, độ sâu XML hoặc số phần tử cho phép. */
    public static final String SVG_SIZE_LIMIT_EXCEEDED = "SVG_SIZE_LIMIT_EXCEEDED";
    /** Phát hiện chữ ký malware hoặc cấu trúc nén độc hại trong file. */
    public static final String SVG_MALWARE_DETECTED = "SVG_MALWARE_DETECTED";
    /** Vượt quá tần suất gọi API cho phép (Rate Limit). */
    public static final String RATE_LIMIT_EXCEEDED = "RATE_LIMIT_EXCEEDED";

    /** Access token Bearer đã hết hạn (exp quá) — app cắt chỉ cần refresh, không phải đăng nhập lại. */
    public static final String TOKEN_EXPIRED = "TOKEN_EXPIRED";
    /** Refresh token hết hạn hoặc bị thu hồi khi gọi /api/internal/auth/refresh — phiên chết hẳn. */
    public static final String REFRESH_EXPIRED = "REFRESH_EXPIRED";

    // --- User / Authentication / Integration Error Codes ---
    /** Tên đăng nhập là bắt buộc. */
    public static final String USERNAME_REQUIRED = "USERNAME_REQUIRED";
    /** Tên đăng nhập chứa khoảng trắng. */
    public static final String USERNAME_CONTAINS_WHITESPACE = "USERNAME_CONTAINS_WHITESPACE";
    /** Độ dài tên đăng nhập không hợp lệ (phải từ 3 đến 50 ký tự). */
    public static final String USERNAME_LENGTH_INVALID = "USERNAME_LENGTH_INVALID";
    /** Tên đăng nhập không đúng định dạng (chỉ cho phép A-Z, a-z, 0-9, _, -). */
    public static final String USERNAME_INVALID_FORMAT = "USERNAME_INVALID_FORMAT";
    /** Tên đăng nhập đã tồn tại trong hệ thống hoặc Keycloak. */
    public static final String USERNAME_ALREADY_EXISTS = "USERNAME_ALREADY_EXISTS";

    /** Định dạng email không hợp lệ. */
    public static final String EMAIL_INVALID_FORMAT = "EMAIL_INVALID_FORMAT";
    /** Email đã được sử dụng bởi tài khoản khác. */
    public static final String EMAIL_ALREADY_EXISTS = "EMAIL_ALREADY_EXISTS";

    /** Mật khẩu không đáp ứng chính sách bảo mật (độ dài, ký tự đặc biệt, etc.). */
    public static final String PASSWORD_POLICY_VIOLATION = "PASSWORD_POLICY_VIOLATION";
    public static final String PASSWORD_REQUIRED = "PASSWORD_REQUIRED";
    public static final String PASSWORD_TOO_SHORT = "PASSWORD_TOO_SHORT";
    public static final String PASSWORD_COMMON_OR_WEAK = "PASSWORD_COMMON_OR_WEAK";
    public static final String PASSWORD_SAME_AS_USERNAME = "PASSWORD_SAME_AS_USERNAME";
    public static final String PASSWORD_ADMIN_POLICY_VIOLATION = "PASSWORD_ADMIN_POLICY_VIOLATION";
    public static final String PASSWORD_REQUIRED_ON_ADMIN_UPGRADE = "PASSWORD_REQUIRED_ON_ADMIN_UPGRADE";

    /** Không tìm thấy tài khoản người dùng. */
    public static final String USER_NOT_FOUND = "USER_NOT_FOUND";

    /** Lỗi kết nối hoặc thực thi với cơ sở dữ liệu. */
    public static final String DATABASE_ERROR = "DATABASE_ERROR";
    /** Lỗi tích hợp với dịch vụ xác thực Keycloak. */
    public static final String KEYCLOAK_ERROR = "KEYCLOAK_ERROR";

    // --- Client Share Error Codes (V2 Share ID & Password) ---
    /** Không tìm thấy lượt chia sẻ hoặc liên kết không hợp lệ. */
    public static final String CLIENT_SHARE_NOT_FOUND = "CLIENT_SHARE_NOT_FOUND";
    /** Lượt chia sẻ đã bị thu hồi bởi người tạo. */
    public static final String CLIENT_SHARE_REVOKED = "CLIENT_SHARE_REVOKED";
    /** Lượt chia sẻ đã hết hạn sử dụng. */
    public static final String CLIENT_SHARE_EXPIRED = "CLIENT_SHARE_EXPIRED";
    /** Không có quyền thực hiện thao tác trên lượt chia sẻ này. */
    public static final String CLIENT_SHARE_FORBIDDEN = "CLIENT_SHARE_FORBIDDEN";
    /** Mật khẩu truy cập lượt chia sẻ không chính xác. */
    public static final String CLIENT_SHARE_INVALID_PASSWORD = "CLIENT_SHARE_INVALID_PASSWORD";
    /** Mã xác thực chia sẻ (Share Token) không hợp lệ hoặc đã hết hạn. */
    public static final String CLIENT_SHARE_TOKEN_INVALID = "CLIENT_SHARE_TOKEN_INVALID";

    /** Không có quyền truy cập hoặc thực hiện thao tác. */
    public static final String FORBIDDEN = "FORBIDDEN";
    /** Tài khoản ADMIN không được phép gắn cờ tài khoản hỗ trợ. */
    public static final String ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED = "ADMIN_ACCOUNT_SUPPORT_NOT_ALLOWED";
    /** Giá trị accountSupport không hợp lệ (ví dụ truyền explicit null). */
    public static final String INVALID_ACCOUNT_SUPPORT = "INVALID_ACCOUNT_SUPPORT";
    /** Đại lý đã hết số lượt Cut được cấp. */
    public static final String QUOTA_EXCEEDED = "QUOTA_EXCEEDED";

    // --- Dealer Logo Error Codes ---
    /** Đại lý chưa cấu hình logo. */
    public static final String DEALER_LOGO_NOT_FOUND = "DEALER_LOGO_NOT_FOUND";
    /** Kích thước logo vượt quá giới hạn cho phép. */
    public static final String DEALER_LOGO_TOO_LARGE = "DEALER_LOGO_TOO_LARGE";
    /** File logo rỗng hoặc không hợp lệ. */
    public static final String DEALER_LOGO_INVALID = "DEALER_LOGO_INVALID";
    /** Tài khoản chưa được liên kết với đại lý hợp lệ. */
    public static final String DEALER_NOT_LINKED = "DEALER_NOT_LINKED";

    private ErrorCodes() {
    }
}
